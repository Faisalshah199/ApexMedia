package com.apexmedia.player.engine.network

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import com.apexmedia.player.core.common.DispatcherProvider
import com.apexmedia.player.core.common.FormatUtils
import com.apexmedia.player.core.diagnostics.AppDiagnosticsLog
import com.apexmedia.player.core.model.MediaItem
import com.apexmedia.player.core.model.MediaType
import com.apexmedia.player.core.model.NetworkShare
import com.apexmedia.player.core.model.StorageSource
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URI
import java.net.URL
import java.net.URLDecoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

data class RemoteBrowseEntry(
    val name: String,
    val url: String,
    val isDirectory: Boolean,
    val sizeBytes: Long = 0L,
    val mediaType: MediaType? = null
)

/**
 * Policy helpers inspecting user-entered URLs so cleartext `http://` usage is explicitly
 * surfaced with a warning while official HTTPS endpoints stay strictly encrypted.
 */
object CleartextHttpPolicy {
    fun isCleartextHttp(url: String): Boolean =
        url.trim().startsWith("http://", ignoreCase = true)

    fun isPrivateOrLocalHost(url: String): Boolean {
        val host = runCatching { URI(url.trim()).host.orEmpty().lowercase() }.getOrDefault("")
        if (host.isBlank()) return false
        return host == "localhost" ||
            host == "127.0.0.1" ||
            host.endsWith(".local") ||
            host.endsWith(".lan") ||
            host.startsWith("10.") ||
            host.startsWith("192.168.") ||
            Regex("""^172\.(1[6-9]|2[0-9]|3[0-1])\.""").containsMatchIn(host)
    }

    fun warningForUrl(url: String): String? {
        if (!isCleartextHttp(url)) return null
        return if (isPrivateOrLocalHost(url)) {
            "Unencrypted local HTTP connection on your LAN. Prefer HTTPS if your server supports it."
        } else {
            "Warning: unencrypted HTTP address over the internet. Traffic can be intercepted; prefer HTTPS."
        }
    }
}

/**
 * Lightweight zero-dependency LAN / NAS media client supporting WebDAV (`PROPFIND`)
 * and standard HTTP/Apache/Nginx directory index browsing. Strictly user-initiated and
 * disabled whenever `offlineOnlyMode` is enabled.
 */
object LanMediaClient {

    private val HREF_REGEX = Regex("""(?is)<(?:[a-z0-9_]+:)?href[^>]*>([^<]+)</(?:[a-z0-9_]+:)?href>""")
    private val RESPONSE_BLOCK_REGEX = Regex("""(?is)<(?:[a-z0-9_]+:)?response\b[^>]*>(.*?)</(?:[a-z0-9_]+:)?response>""")
    private val CONTENT_LEN_REGEX = Regex("""(?is)<(?:[a-z0-9_]+:)?getcontentlength[^>]*>(\d+)</(?:[a-z0-9_]+:)?getcontentlength>""")
    private val COLLECTION_REGEX = Regex("""(?is)<(?:[a-z0-9_]+:)?collection\b""")
    private val HTML_LINK_REGEX = Regex("""(?i)<a\s+[^>]*href\s*=\s*["']([^"'#?]+)["'][^>]*>([^<]*)</a>""")

    suspend fun browse(
        share: NetworkShare,
        targetUrl: String = share.baseUrl,
        password: String = "",
        offlineOnlyMode: Boolean = false
    ): Result<List<RemoteBrowseEntry>> = withContext(Dispatchers.IO) {
        if (offlineOnlyMode) {
            return@withContext Result.failure(IllegalStateException("Offline-only mode is enabled."))
        }
        val normalizedUrl = targetUrl.trim().let { if (it.endsWith("/")) it else "$it/" }
        runCatching {
            val baseUri = URI(normalizedUrl)
            if (share.protocol.equals("WEBDAV", ignoreCase = true)) {
                val webDavAttempt = runCatching { fetchWebDav(normalizedUrl, baseUri, share.username, password) }
                if (webDavAttempt.isSuccess) return@runCatching webDavAttempt.getOrThrow()
            }
            fetchHtmlDirectory(normalizedUrl, baseUri, share.username, password)
        }.onFailure { err ->
            AppDiagnosticsLog.record("LanMediaClient", "Browse failed for ${share.protocol}", err)
        }
    }

    private fun fetchWebDav(
        urlStr: String,
        baseUri: URI,
        username: String,
        password: String
    ): List<RemoteBrowseEntry> {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "PROPFIND"
            setRequestProperty("Depth", "1")
            setRequestProperty("User-Agent", "ApexMedia/2.1")
            attachBasicAuth(this, username, password)
            connectTimeout = 8_000
            readTimeout = 10_000
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("WebDAV PROPFIND failed (HTTP $code)")
            }
            val xml = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            return parseWebDavXml(xml, baseUri)
        } finally {
            conn.disconnect()
        }
    }

    private fun fetchHtmlDirectory(
        urlStr: String,
        baseUri: URI,
        username: String,
        password: String
    ): List<RemoteBrowseEntry> {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            setRequestProperty("User-Agent", "ApexMedia/2.1")
            attachBasicAuth(this, username, password)
            connectTimeout = 8_000
            readTimeout = 10_000
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("LAN share request failed (HTTP $code)")
            }
            val html = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            return parseHtmlIndex(html, baseUri)
        } finally {
            conn.disconnect()
        }
    }

    private fun attachBasicAuth(conn: HttpURLConnection, username: String, password: String) {
        if (username.isNotBlank()) {
            val token = Base64.encodeToString("$username:$password".toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
            conn.setRequestProperty("Authorization", "Basic $token")
        }
    }

    fun parseWebDavXml(xml: String, baseUri: URI): List<RemoteBrowseEntry> {
        val basePath = baseUri.path.orEmpty().trimEnd('/')
        val results = ArrayList<RemoteBrowseEntry>()
        for (match in RESPONSE_BLOCK_REGEX.findAll(xml)) {
            val block = match.groupValues[1]
            val hrefRaw = HREF_REGEX.find(block)?.groupValues?.get(1)?.trim() ?: continue
            val resolved = runCatching { baseUri.resolve(hrefRaw) }.getOrNull() ?: continue
            val resolvedPath = resolved.path.orEmpty().trimEnd('/')
            if (resolvedPath == basePath || resolvedPath.isEmpty()) continue

            val isDir = COLLECTION_REGEX.containsMatchIn(block) || hrefRaw.endsWith("/")
            val decodedName = runCatching {
                URLDecoder.decode(resolvedPath.substringAfterLast('/'), "UTF-8")
            }.getOrDefault(resolvedPath.substringAfterLast('/'))
            if (decodedName.isBlank()) continue

            val mediaType = if (isDir) null else FormatUtils.detectMediaType(decodedName, null)
            if (!isDir && mediaType == null) continue

            val sizeBytes = CONTENT_LEN_REGEX.find(block)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
            results.add(
                RemoteBrowseEntry(
                    name = decodedName,
                    url = resolved.toString(),
                    isDirectory = isDir,
                    sizeBytes = sizeBytes,
                    mediaType = mediaType
                )
            )
        }
        return results.sortedWith(compareByDescending<RemoteBrowseEntry> { it.isDirectory }.thenBy { it.name.lowercase() })
    }

    fun parseHtmlIndex(html: String, baseUri: URI): List<RemoteBrowseEntry> {
        val results = ArrayList<RemoteBrowseEntry>()
        val seen = HashSet<String>()
        for (match in HTML_LINK_REGEX.findAll(html)) {
            val href = match.groupValues[1].trim()
            if (href.isEmpty() || href == "../" || href == "./" || href == "/" || href.startsWith("mailto:")) continue
            val resolved = runCatching { baseUri.resolve(href) }.getOrNull() ?: continue
            val resolvedStr = resolved.toString()
            if (!seen.add(resolvedStr)) continue

            val isDir = href.endsWith("/")
            val cleanSegment = href.trimEnd('/').substringAfterLast('/')
            val name = runCatching { URLDecoder.decode(cleanSegment, "UTF-8") }.getOrDefault(cleanSegment)
            if (name.isBlank() || name == "..") continue

            val mediaType = if (isDir) null else FormatUtils.detectMediaType(name, null)
            if (!isDir && mediaType == null) continue

            results.add(
                RemoteBrowseEntry(
                    name = name,
                    url = resolvedStr,
                    isDirectory = isDir,
                    mediaType = mediaType
                )
            )
        }
        return results.sortedWith(compareByDescending<RemoteBrowseEntry> { it.isDirectory }.thenBy { it.name.lowercase() })
    }

    fun toPlayableMediaItem(entry: RemoteBrowseEntry): MediaItem = MediaItem(
        id = "lan_${entry.url.hashCode().toUInt().toString(16)}",
        uri = entry.url,
        title = entry.name.substringBeforeLast('.').ifBlank { entry.name },
        displayName = entry.name,
        mediaType = entry.mediaType ?: MediaType.VIDEO,
        storageSource = StorageSource.NETWORK_STREAM,
        folderPath = "lan://share",
        folderName = "LAN Share",
        sizeBytes = entry.sizeBytes
    )
}

data class PendingWifiUpload(
    val id: String,
    val fileName: String,
    val sizeBytes: Long,
    val senderIp: String,
    val stagedFilePath: String,
    val receivedAtMs: Long = System.currentTimeMillis()
)

data class WifiDropState(
    val isRunning: Boolean = false,
    val url: String? = null,
    val pairingUrl: String? = null,
    val pairingCode: String? = null,
    val autoStopRemainingSec: Int = 0,
    val pendingUploads: List<PendingWifiUpload> = emptyList(),
    val receivedCount: Int = 0,
    val lastReceivedFile: String? = null,
    val error: String? = null
)

/**
 * Hardened, zero-dependency temporary local Wi-Fi File Drop HTTP server:
 * - Generates a random 6-digit pairing code (and QR payload URL) every session; rejects unauthorized uploads (HTTP 403).
 * - Stages every incoming file in app cache until the user explicitly taps Approve or Reject.
 * - Automatically shuts down after inactivity (`autoStopMinutes`, default 10 min) so 0% battery/network stays open.
 */
@Singleton
class WifiDropServer @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dispatchers: DispatcherProvider
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val random = SecureRandom()
    private var serverSocket: ServerSocket? = null
    private var acceptJob: Job? = null
    private var autoStopJob: Job? = null
    @Volatile
    private var lastActivityMs: Long = 0L
    @Volatile
    private var activePairingCode: String = ""

    private val stagingDir: File by lazy {
        File(context.cacheDir, "wifi_drop_staging").apply { mkdirs() }
    }

    private val _state = MutableStateFlow(WifiDropState())
    val state: StateFlow<WifiDropState> = _state.asStateFlow()

    @Synchronized
    fun start(port: Int = 8765, autoStopMinutes: Int = 10) {
        if (_state.value.isRunning) return
        val ip = detectLocalIpv4Address() ?: "127.0.0.1"
        val code = "%06d".format(random.nextInt(1_000_000))
        val timeoutSec = autoStopMinutes.coerceIn(1, 60) * 60
        try {
            val socket = ServerSocket(port)
            serverSocket = socket
            activePairingCode = code
            lastActivityMs = System.currentTimeMillis()
            val actualPort = socket.localPort
            val baseUrl = "http://$ip:$actualPort/"
            val pairUrl = "http://$ip:$actualPort/?code=$code"

            _state.value = WifiDropState(
                isRunning = true,
                url = baseUrl,
                pairingUrl = pairUrl,
                pairingCode = code,
                autoStopRemainingSec = timeoutSec,
                pendingUploads = _state.value.pendingUploads,
                receivedCount = _state.value.receivedCount,
                lastReceivedFile = _state.value.lastReceivedFile
            )
            acceptJob = scope.launch {
                while (isActive && !socket.isClosed) {
                    val client = runCatching { socket.accept() }.getOrNull() ?: break
                    launch { handleClient(client) }
                }
            }
            autoStopJob?.cancel()
            autoStopJob = scope.launch {
                val timeoutMs = timeoutSec * 1000L
                while (isActive && _state.value.isRunning) {
                    delay(1_000L)
                    val elapsed = System.currentTimeMillis() - lastActivityMs
                    val remaining = ((timeoutMs - elapsed) / 1000L).toInt().coerceAtLeast(0)
                    _state.value = _state.value.copy(autoStopRemainingSec = remaining)
                    if (remaining <= 0) {
                        stop()
                        break
                    }
                }
            }
        } catch (err: Throwable) {
            AppDiagnosticsLog.record("WifiDrop", "Failed to start server", err, "ERROR")
            _state.value = WifiDropState(
                isRunning = false,
                error = err.localizedMessage ?: "Unable to start Wi-Fi Drop server"
            )
        }
    }

    @Synchronized
    fun stop() {
        autoStopJob?.cancel()
        autoStopJob = null
        acceptJob?.cancel()
        acceptJob = null
        try {
            serverSocket?.close()
        } catch (err: Throwable) {
            AppDiagnosticsLog.record("WifiDrop", "Socket close warning", err)
        }
        serverSocket = null
        activePairingCode = ""
        // Clean up any unapproved staging files so temporary uploads never leak disk space
        _state.value.pendingUploads.forEach { pending ->
            runCatching { File(pending.stagedFilePath).delete() }
        }
        _state.value = _state.value.copy(
            isRunning = false,
            url = null,
            pairingUrl = null,
            pairingCode = null,
            autoStopRemainingSec = 0,
            pendingUploads = emptyList()
        )
    }

    suspend fun approveUpload(uploadId: String): Boolean = withContext(dispatchers.io) {
        val target = _state.value.pendingUploads.firstOrNull { it.id == uploadId } ?: return@withContext false
        val stagedFile = File(target.stagedFilePath)
        if (!stagedFile.exists()) {
            removePending(uploadId)
            return@withContext false
        }
        val saved = FileInputStream(stagedFile).use { input ->
            saveApprovedStream(target.fileName, input, stagedFile.length())
        }
        runCatching { stagedFile.delete() }
        removePending(uploadId)
        if (saved) {
            _state.value = _state.value.copy(
                receivedCount = _state.value.receivedCount + 1,
                lastReceivedFile = target.fileName
            )
        }
        saved
    }

    fun rejectUpload(uploadId: String) {
        val target = _state.value.pendingUploads.firstOrNull { it.id == uploadId } ?: return
        runCatching { File(target.stagedFilePath).delete() }
        removePending(uploadId)
    }

    @Synchronized
    private fun removePending(uploadId: String) {
        _state.value = _state.value.copy(
            pendingUploads = _state.value.pendingUploads.filterNot { it.id == uploadId }
        )
    }

    internal fun isPairingCodeValid(candidate: String?): Boolean {
        val expected = activePairingCode
        if (expected.isEmpty() || candidate.isNullOrBlank()) return false
        return MessageDigest.isEqual(
            expected.toByteArray(Charsets.UTF_8),
            candidate.trim().toByteArray(Charsets.UTF_8)
        )
    }

    private fun handleClient(socket: Socket) {
        socket.use { s ->
            s.soTimeout = 30_000
            val senderIp = s.inetAddress?.hostAddress ?: "LAN device"
            val input = BufferedInputStream(s.getInputStream())
            val output = BufferedOutputStream(s.getOutputStream())
            val requestLine = readLineAscii(input) ?: return
            val parts = requestLine.split(' ')
            if (parts.size < 2) return
            val method = parts[0].uppercase()
            val pathAndQuery = parts[1]

            var contentLength = 0L
            var headerCode: String? = null
            while (true) {
                val line = readLineAscii(input) ?: break
                if (line.isEmpty()) break
                if (line.startsWith("Content-Length:", ignoreCase = true)) {
                    contentLength = line.substringAfter(':').trim().toLongOrNull() ?: 0L
                } else if (line.startsWith("X-Apex-Code:", ignoreCase = true)) {
                    headerCode = line.substringAfter(':').trim()
                }
            }

            if (method == "GET") {
                lastActivityMs = System.currentTimeMillis()
                sendHtmlResponse(output, 200, UPLOAD_PAGE_HTML)
            } else if (method == "POST" && pathAndQuery.startsWith("/upload")) {
                val queryCode = extractQueryParam(pathAndQuery, "code")
                val suppliedCode = headerCode ?: queryCode
                if (!isPairingCodeValid(suppliedCode)) {
                    sendJsonResponse(output, 403, """{"ok":false,"error":"Invalid or missing 6-digit pairing code"}""")
                    return
                }
                lastActivityMs = System.currentTimeMillis()

                val rawName = extractQueryParam(pathAndQuery, "name")
                    ?.let { runCatching { URLDecoder.decode(it, "UTF-8") }.getOrDefault(it) }
                    ?.replace(Regex("[^a-zA-Z0-9._\\- ]"), "_")
                    ?.trim()
                    ?.takeIf { it.isNotBlank() }
                    ?: "drop_${System.currentTimeMillis()}.mp4"

                if (contentLength <= 0L || contentLength > 4L * 1024 * 1024 * 1024) {
                    sendJsonResponse(output, 400, """{"ok":false,"error":"Invalid file length"}""")
                    return
                }
                val id = UUID.randomUUID().toString()
                val stagedFile = File(stagingDir, "${id}_$rawName")
                val stagedOk = try {
                    FileOutputStream(stagedFile).use { out ->
                        copyExactBytes(input, out, contentLength)
                    }
                    true
                } catch (err: Throwable) {
                    AppDiagnosticsLog.record("WifiDrop", "Failed staging upload $rawName", err, "ERROR")
                    runCatching { stagedFile.delete() }
                    false
                }

                if (stagedOk) {
                    val pending = PendingWifiUpload(
                        id = id,
                        fileName = rawName,
                        sizeBytes = stagedFile.length(),
                        senderIp = senderIp,
                        stagedFilePath = stagedFile.absolutePath
                    )
                    synchronized(this) {
                        _state.value = _state.value.copy(
                            pendingUploads = _state.value.pendingUploads + pending
                        )
                    }
                    sendJsonResponse(
                        output,
                        202,
                        """{"ok":true,"status":"pending_approval","file":"$rawName"}"""
                    )
                } else {
                    sendJsonResponse(output, 500, """{"ok":false,"error":"Staging write failed"}""")
                }
            } else {
                sendJsonResponse(output, 404, """{"ok":false,"error":"Not found"}""")
            }
        }
    }

    private fun extractQueryParam(pathAndQuery: String, key: String): String? {
        val query = pathAndQuery.substringAfter('?', "")
        if (query.isEmpty()) return null
        return query.split('&')
            .firstOrNull { it.startsWith("$key=") }
            ?.substringAfter('=')
    }

    private fun saveApprovedStream(fileName: String, input: InputStream, contentLength: Long): Boolean {
        val mediaType = FormatUtils.detectMediaType(fileName, null) ?: MediaType.VIDEO
        val isAudio = mediaType == MediaType.AUDIO
        val mime = if (isAudio) "audio/*" else "video/*"
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val collection = if (isAudio) {
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
                } else {
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                }
                val relPath = if (isAudio) {
                    "${Environment.DIRECTORY_MUSIC}/ApexMedia"
                } else {
                    "${Environment.DIRECTORY_MOVIES}/ApexMedia"
                }
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                    put(MediaStore.MediaColumns.MIME_TYPE, mime)
                    put(MediaStore.MediaColumns.RELATIVE_PATH, relPath)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val destUri: Uri = context.contentResolver.insert(collection, values) ?: return false
                context.contentResolver.openOutputStream(destUri)?.use { out ->
                    copyExactBytes(input, out, contentLength)
                }
                values.clear()
                values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                context.contentResolver.update(destUri, values, null, null)
                true
            } else {
                val dir = File(
                    context.getExternalFilesDir(
                        if (isAudio) Environment.DIRECTORY_MUSIC else Environment.DIRECTORY_MOVIES
                    ),
                    "ApexMedia"
                ).apply { mkdirs() }
                FileOutputStream(File(dir, fileName)).use { out ->
                    copyExactBytes(input, out, contentLength)
                }
                true
            }
        } catch (err: Throwable) {
            AppDiagnosticsLog.record("WifiDrop", "Failed saving approved upload $fileName", err, "ERROR")
            false
        }
    }

    private fun copyExactBytes(input: InputStream, output: java.io.OutputStream, totalBytes: Long) {
        val buf = ByteArray(32 * 1024)
        var remaining = totalBytes
        while (remaining > 0L) {
            val toRead = minOf(buf.size.toLong(), remaining).toInt()
            val n = input.read(buf, 0, toRead)
            if (n <= 0) break
            output.write(buf, 0, n)
            remaining -= n
        }
        output.flush()
    }

    private fun readLineAscii(input: InputStream): String? {
        val sb = StringBuilder()
        while (true) {
            val b = input.read()
            if (b == -1) return if (sb.isEmpty()) null else sb.toString()
            if (b == '\n'.code) break
            if (b != '\r'.code) sb.append(b.toChar())
            if (sb.length > 8192) break
        }
        return sb.toString()
    }

    private fun sendHtmlResponse(out: BufferedOutputStream, status: Int, html: String) {
        val body = html.toByteArray(Charsets.UTF_8)
        val header = "HTTP/1.1 $status OK\r\nContent-Type: text/html; charset=utf-8\r\n" +
            "Content-Length: ${body.size}\r\nConnection: close\r\n\r\n"
        out.write(header.toByteArray(Charsets.US_ASCII))
        out.write(body)
        out.flush()
    }

    private fun sendJsonResponse(out: BufferedOutputStream, status: Int, json: String) {
        val statusText = when (status) {
            200 -> "OK"
            202 -> "Accepted"
            400 -> "Bad Request"
            403 -> "Forbidden"
            404 -> "Not Found"
            else -> "Error"
        }
        val body = json.toByteArray(Charsets.UTF_8)
        val header = "HTTP/1.1 $status $statusText\r\nContent-Type: application/json\r\n" +
            "Content-Length: ${body.size}\r\nConnection: close\r\n\r\n"
        out.write(header.toByteArray(Charsets.US_ASCII))
        out.write(body)
        out.flush()
    }

    companion object {
        fun detectLocalIpv4Address(): String? = runCatching {
            NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
                .filter { it.isUp && !it.isLoopback }
                .flatMap { it.inetAddresses.toList() }
                .firstOrNull { addr -> addr is Inet4Address && !addr.isLoopbackAddress }
                ?.hostAddress
        }.getOrNull()

        private const val UPLOAD_PAGE_HTML = """
<!doctype html>
<html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>ApexMedia Wi-Fi Drop</title>
<style>
body{background:#090B10;color:#EEF2FF;font-family:system-ui,sans-serif;max-width:520px;margin:40px auto;padding:20px}
.card{background:#121726;border:1px solid #2A3550;border-radius:16px;padding:24px;text-align:center}
h1{color:#00E5FF;margin-top:0;font-size:22px}
input[type=text],input[type=file]{margin:10px 0;width:100%;padding:10px;border-radius:8px;border:1px solid #334155;background:#0F172A;color:#F8FAFC;box-sizing:border-box}
button{background:#00E5FF;color:#081018;border:0;border-radius:10px;padding:12px 24px;font-weight:700;cursor:pointer;margin-top:8px}
#status{margin-top:14px;font-size:14px;color:#9FB4D9}
</style></head>
<body><div class="card"><h1>ApexMedia Wi-Fi File Drop</h1>
<p>Enter the 6-digit pairing code shown on your phone. Every file requires approval on the phone before saving.</p>
<input id="code" type="text" maxlength="6" placeholder="6-digit pairing code">
<input id="f" type="file" multiple><br><button onclick="send()">Send to Phone</button>
<div id="status">Ready</div></div>
<script>
const params=new URLSearchParams(location.search);
if(params.get('code')) document.getElementById('code').value=params.get('code');
async function send(){
  const code=document.getElementById('code').value.trim();
  const files=document.getElementById('f').files;
  const st=document.getElementById('status');
  if(!code){st.textContent='Enter the 6-digit pairing code first.';return;}
  for(const file of files){
    st.textContent='Sending '+file.name+'...';
    const r=await fetch('/upload?name='+encodeURIComponent(file.name)+'&code='+encodeURIComponent(code),{method:'POST',headers:{'X-Apex-Code':code},body:file});
    st.textContent=r.ok?'Sent '+file.name+' — approve it on your phone!':(r.status===403?'Wrong pairing code (403)':'Failed: '+file.name);
  }
}
</script></body></html>
"""
    }
}
