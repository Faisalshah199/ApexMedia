package com.apexmedia.player.core.security

import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import com.apexmedia.player.core.diagnostics.AppDiagnosticsLog
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

data class VaultLockoutStatus(
    val failedAttempts: Int = 0,
    val lockedUntilMs: Long = 0L
) {
    fun remainingLockoutMs(nowMs: Long = System.currentTimeMillis()): Long =
        (lockedUntilMs - nowMs).coerceAtLeast(0L)

    fun isLockedOut(nowMs: Long = System.currentTimeMillis()): Boolean =
        remainingLockoutMs(nowMs) > 0L
}

/**
 * Zero-bloat native Android BiometricPrompt (API 28+) + hardened PBKDF2-HMAC-SHA256
 * (random 16-byte salt per user, 120,000 iterations) PIN authentication with exponential
 * wrong-attempt backoff and auto-lock timeout tracking.
 */
object VaultAuthHelper {

    private const val LEGACY_SALT = "apexmedia_vault_v2_offline_salt"
    private const val PBKDF2_PREFIX = "pbkdf2"
    private const val PBKDF2_ITERATIONS = 120_000
    private const val SALT_BYTES = 16
    private const val KEY_BITS = 256
    private val secureRandom = SecureRandom()

    /**
     * Generates a per-user salted PBKDF2-HMAC-SHA256 hash: `pbkdf2$120000$<saltHex>$<hashHex>`.
     */
    fun hashPin(pin: String, iterations: Int = PBKDF2_ITERATIONS): String {
        val normalized = pin.trim()
        val salt = ByteArray(SALT_BYTES).also { secureRandom.nextBytes(it) }
        val derived = derivePbkdf2(normalized.toCharArray(), salt, iterations)
        return "$PBKDF2_PREFIX\$$iterations\$${salt.toHex()}\$${derived.toHex()}"
    }

    /**
     * Constant-time verification supporting both hardened PBKDF2 hashes and legacy v2.0.0 hashes
     * (so existing users can smoothly unlock and trigger transparent re-hashing).
     */
    fun verifyPin(candidatePin: String, storedHash: String?): Boolean {
        if (storedHash.isNullOrBlank() || candidatePin.trim().length < 4) return false
        val trimmed = candidatePin.trim()

        if (storedHash.startsWith("$PBKDF2_PREFIX\$")) {
            val parts = storedHash.split('$')
            if (parts.size != 4) return false
            val iterations = parts[1].toIntOrNull()?.coerceIn(10_000, 1_000_000) ?: return false
            val salt = hexToBytes(parts[2]) ?: return false
            val expected = hexToBytes(parts[3]) ?: return false
            val actual = derivePbkdf2(trimmed.toCharArray(), salt, iterations)
            return MessageDigest.isEqual(actual, expected)
        }

        // Legacy v2.0.0 SHA-256 migration fallback
        val legacyDigest = MessageDigest.getInstance("SHA-256")
            .digest("$LEGACY_SALT:$trimmed".toByteArray(Charsets.UTF_8))
            .toHex()
        return MessageDigest.isEqual(
            legacyDigest.toByteArray(Charsets.UTF_8),
            storedHash.toByteArray(Charsets.UTF_8)
        )
    }

    fun needsHashUpgrade(storedHash: String?): Boolean =
        !storedHash.isNullOrBlank() && !storedHash.startsWith("$PBKDF2_PREFIX\$")

    /**
     * Computes progressive lockout penalty after consecutive failed PIN attempts:
     * 1-2 fails: 0s | 3-4 fails: 15s | 5-6 fails: 60s | 7+ fails: 300s.
     */
    fun nextLockoutStatus(current: VaultLockoutStatus, nowMs: Long = System.currentTimeMillis()): VaultLockoutStatus {
        val fails = current.failedAttempts + 1
        val delayMs = when {
            fails >= 7 -> 300_000L
            fails >= 5 -> 60_000L
            fails >= 3 -> 15_000L
            else -> 0L
        }
        return VaultLockoutStatus(
            failedAttempts = fails,
            lockedUntilMs = if (delayMs > 0L) nowMs + delayMs else 0L
        )
    }

    fun isAutoLockExpired(
        unlockedAtMs: Long,
        autoLockMinutes: Int,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        if (unlockedAtMs <= 0L) return true
        if (autoLockMinutes <= 0) return true
        return (nowMs - unlockedAtMs) >= autoLockMinutes * 60_000L
    }

    private fun derivePbkdf2(chars: CharArray, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(chars, salt, iterations, KEY_BITS)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

    private fun hexToBytes(hex: String): ByteArray? {
        if (hex.length % 2 != 0 || hex.isEmpty()) return null
        val out = ByteArray(hex.length / 2)
        for (i in out.indices) {
            val hi = hex[i * 2].digitToIntOrNull(16) ?: return null
            val lo = hex[i * 2 + 1].digitToIntOrNull(16) ?: return null
            out[i] = ((hi shl 4) or lo).toByte()
        }
        return out
    }

    fun isBiometricHardwareAvailable(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bm = context.getSystemService(BiometricManager::class.java) ?: return false
            val res = bm.canAuthenticate(
                BiometricManager.Authenticators.BIOMETRIC_WEAK or
                    BiometricManager.Authenticators.DEVICE_CREDENTIAL
            )
            res == BiometricManager.BIOMETRIC_SUCCESS
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val bm = context.getSystemService(BiometricManager::class.java) ?: return false
            @Suppress("DEPRECATION")
            bm.canAuthenticate() == BiometricManager.BIOMETRIC_SUCCESS
        } else {
            context.packageManager.hasSystemFeature("android.hardware.fingerprint")
        }
    }

    fun authenticateWithBiometric(
        context: Context,
        title: String = "Unlock Private Vault",
        subtitle: String = "Verify your identity to access hidden media",
        onSuccess: () -> Unit,
        onFallbackToPin: () -> Unit,
        onError: (String) -> Unit
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P || !isBiometricHardwareAvailable(context)) {
            onFallbackToPin()
            return
        }
        authenticateApi28(
            context = context,
            title = title,
            subtitle = subtitle,
            onSuccess = onSuccess,
            onFallbackToPin = onFallbackToPin,
            onError = onError
        )
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun authenticateApi28(
        context: Context,
        title: String,
        subtitle: String,
        onSuccess: () -> Unit,
        onFallbackToPin: () -> Unit,
        onError: (String) -> Unit
    ) {
        val executor = ContextCompat.getMainExecutor(context)
        val cancellationSignal = CancellationSignal()
        val builder = BiometricPrompt.Builder(context)
            .setTitle(title)
            .setSubtitle(subtitle)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            builder.setAllowedAuthenticators(
                BiometricManager.Authenticators.BIOMETRIC_WEAK or
                    BiometricManager.Authenticators.DEVICE_CREDENTIAL
            )
        } else {
            builder.setNegativeButton("Use PIN", executor) { _, _ ->
                onFallbackToPin()
            }
        }

        try {
            builder.build().authenticate(
                cancellationSignal,
                executor,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                        onSuccess()
                    }

                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                        if (errorCode == BiometricPrompt.BIOMETRIC_ERROR_NO_BIOMETRICS ||
                            errorCode == BiometricPrompt.BIOMETRIC_ERROR_HW_NOT_PRESENT ||
                            errorCode == BiometricPrompt.BIOMETRIC_ERROR_HW_UNAVAILABLE
                        ) {
                            onFallbackToPin()
                        } else if (errorCode != BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED &&
                            errorCode != BiometricPrompt.BIOMETRIC_ERROR_CANCELED
                        ) {
                            onError(errString?.toString() ?: "Authentication error")
                        }
                    }

                    override fun onAuthenticationFailed() {
                        onError("Biometric not recognized. Try again or use PIN.")
                    }
                }
            )
        } catch (err: Throwable) {
            AppDiagnosticsLog.record("VaultAuth", "BiometricPrompt failed; falling back to PIN", err)
            onFallbackToPin()
        }
    }
}
