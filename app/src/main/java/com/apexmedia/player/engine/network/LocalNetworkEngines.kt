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
import com.apexmedia.player.core.model.MediaItem
import com.apexmedia.player.core.model.MediaType
import com.apexmedia.player.core.model.NetworkShare
import com.apexmedia.player.core.model.StorageSource
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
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
            setRequestProperty("User-Agent", "ApexMedia/2.0")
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
            setRequestProperty("User-Agent", "ApexMedia/2.0")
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

data class WifiDropState(
    val isRunning: Boolean = false,
    val url: String? = null,
    val receivedCount: Int = 0,
    val lastReceivedFile: String? = null,
    val error: String? = null
)

/**
 * Ultra-lightweight pure-Kotlin temporary local Wi-Fi File Drop HTTP server.
 * Runs ONLY while explicitly toggled ON by the user; closes socket immediately when stopped
 * so it consumes 0% battery in normal playback.
 */
@Singleton
class WifiDropServer @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dispatchers: DispatcherProvider
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var serverSocket: ServerSocket? = null
    private var acceptJob: Job? = null

    private val _state = MutableStateFlow(WifiDropState())
    val state: StateFlow<WifiDropState> = _state.asStateFlow()

    @Synchronized
    fun start(port: Int = 8765) {
        if (_state.value.isRunning) return
        val ip = detectLocalIpv4Address() ?: "127.0.0.1"
        runCatching {
            val socket = ServerSocket(port)
            serverSocket = socket
            val actualPort = socket.localPort
            _state.value = WifiDropState(
                isRunning = true,
                url = "http://$ip:$actualPort/",
                receivedCount = _state.value.receivedCount,
                lastReceivedFile = _state.value.lastReceivedFile
            )
            acceptJob = scope.launch {
                while (isActive && !socket.isClosed) {
                    val client = runCatching { socket.accept() }.getOrNull() ?: break
                    launch { handleClient(client) }
                }
            }
        }.onFailure { err ->
            _state.value = WifiDropState(
                isRunning = false,
                error = err.localizedMessage ?: "Unable to start Wi-Fi Drop server"
            )
        }
    }

    @Synchronized
    fun stop() {
        acceptJob?.cancel()
        acceptJob = null
        runCatching { serverSocket?.close() }
        serverSocket = null
        _state.value = _state.value.copy(isRunning = false, url = null)
    }

    private fun handleClient(socket: Socket) {
        socket.use { s ->
            s.soTimeout = 30_000
            val input = BufferedInputStream(s.getInputStream())
            val output = BufferedOutputStream(s.getOutputStream())
            val requestLine = readLineAscii(input) ?: return
            val parts = requestLine.split(' ')
            if (parts.size < 2) return
            val method = parts[0].uppercase()
            val pathAndQuery = parts[1]

            var contentLength = 0L
            while (true) {
                val line = readLineAscii(input) ?: break
                if (line.isEmpty()) break
                if (line.startsWith("Content-Length:", ignoreCase = true)) {
                    contentLength = line.substringAfter(':').trim().toLongOrNull() ?: 0L
                }
            }

            if (method == "GET") {
                sendHtmlResponse(output, 200, UPLOAD_PAGE_HTML)
            } else if (method == "POST" && pathAndQuery.startsWith("/upload")) {
                val rawName = pathAndQuery.substringAfter("name=", "")
                    .substringBefore('&')
                    .let { runCatching { URLDecoder.decode(it, "UTF-8") }.getOrDefault(it) }
                    .replace(Regex("[^a-zA-Z0-9._\\- ]"), "_")
                    .ifBlank { "drop_${System.currentTimeMillis()}.mp4" }

                if (contentLength <= 0L || contentLength > 4L * 1024 * 1024 * 1024) {
                    sendJsonResponse(output, 400, """{"ok":false,"error":"Invalid file length"}""")
                    return
                }
                val saved = saveUploadedStream(rawName, input, contentLength)
                if (saved) {
                    _state.value = _state.value.copy(
                        receivedCount = _state.value.receivedCount + 1,
                        lastReceivedFile = rawName
                    )
                    sendJsonResponse(output, 200, """{"ok":true,"file":"$rawName"}""")
                } else {
                    sendJsonResponse(output, 500, """{"ok":false,"error":"Storage write failed"}""")
                }
            } else {
                sendJsonResponse(output, 404, """{"ok":false,"error":"Not found"}""")
            }
        }
    }

    private fun saveUploadedStream(fileName: String, input: InputStream, contentLength: Long): Boolean {
        val mediaType = FormatUtils.detectMediaType(fileName, null) ?: MediaType.VIDEO
        val isAudio = mediaType == MediaType.AUDIO
        val mime = if (isAudio) "audio/*" else "video/*"
        return runCatching {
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
        }.getOrDefault(false)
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
        val body = json.toByteArray(Charsets.UTF_8)
        val header = "HTTP/1.1 $status OK\r\nContent-Type: application/json\r\n" +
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
input[type=file]{margin:18px 0;width:100%}
button{background:#00E5FF;color:#081018;border:0;border-radius:10px;padding:12px 24px;font-weight:700;cursor:pointer}
#status{margin-top:14px;font-size:14px;color:#9FB4D9}
</style></head>
<body><div class="card"><h1>ApexMedia Wi-Fi File Drop</h1>
<p>Send movies, music, or subtitles directly over local Wi-Fi (zero cables, zero cloud).</p>
<input id="f" type="file" multiple><br><button onclick="send()">Upload to Phone</button>
<div id="status">Ready</div></div>
<script>
async function send(){
  const files=document.getElementById('f').files;
  const st=document.getElementById('status');
  for(const file of files){
    st.textContent='Uploading '+file.name+'...';
    const r=await fetch('/upload?name='+encodeURIComponent(file.name),{method:'POST',body:file});
    st.textContent=r.ok?'Uploaded '+file.name:'Failed: '+file.name;
  }
}
</script></body></html>
"""
    }
}
