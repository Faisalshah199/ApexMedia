package com.apexmedia.player.core.security

import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import java.security.MessageDigest

/**
 * Zero-bloat native Android BiometricPrompt (API 28+) + salted SHA-256 PIN authentication
 * helper for the Private Media Vault. Avoids pulling in androidx.appcompat resources.
 */
object VaultAuthHelper {

    private const val SALT = "apexmedia_vault_v2_offline_salt"

    fun hashPin(pin: String): String {
        val normalized = pin.trim()
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("$SALT:$normalized".toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun verifyPin(candidatePin: String, storedHash: String?): Boolean {
        if (storedHash.isNullOrBlank() || candidatePin.trim().length < 4) return false
        return MessageDigest.isEqual(
            hashPin(candidatePin).toByteArray(Charsets.UTF_8),
            storedHash.toByteArray(Charsets.UTF_8)
        )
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

    /**
     * Launches native Android BiometricPrompt (API 28+).
     * Falls back immediately via [onFallbackToPin] on API 26-27 or devices without biometric enrollment.
     */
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

        runCatching {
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
        }.onFailure {
            onFallbackToPin()
        }
    }
}
