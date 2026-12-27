package com.apexmedia.player.core.security

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

@Serializable
data class EncryptedBackupEnvelope(
    val magic: String = MAGIC,
    val kdf: String = "PBKDF2WithHmacSHA256",
    val iterations: Int = DEFAULT_ITERATIONS,
    val saltB64: String,
    val ivB64: String,
    val ciphertextB64: String
) {
    companion object {
        const val MAGIC = "APEXENC1"
        const val DEFAULT_ITERATIONS = 120_000
    }
}

/**
 * Pure-JVM authenticated encryption (AES-256-GCM + PBKDF2WithHmacSHA256) for offline backups.
 * Zero extra dependencies, random 16-byte salt & 12-byte GCM nonce per export.
 */
object BackupCrypto {

    private const val GCM_TAG_BITS = 128
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val KEY_BITS = 256
    private val random = SecureRandom()
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true; encodeDefaults = true }

    fun isEncryptedBackup(rawText: String): Boolean =
        rawText.trimStart().startsWith("{") && rawText.contains("\"${EncryptedBackupEnvelope.MAGIC}\"")

    fun encryptJson(
        plaintextJson: String,
        passphrase: String,
        iterations: Int = EncryptedBackupEnvelope.DEFAULT_ITERATIONS
    ): String {
        require(passphrase.length >= 6) { "Backup passphrase must be at least 6 characters." }
        val salt = ByteArray(SALT_BYTES).also { random.nextBytes(it) }
        val iv = ByteArray(IV_BYTES).also { random.nextBytes(it) }
        val key = deriveAesKey(passphrase.toCharArray(), salt, iterations)

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        cipher.updateAAD(EncryptedBackupEnvelope.MAGIC.toByteArray(Charsets.UTF_8))
        val ciphertext = cipher.doFinal(plaintextJson.toByteArray(Charsets.UTF_8))

        val encoder = Base64.getEncoder()
        val envelope = EncryptedBackupEnvelope(
            iterations = iterations,
            saltB64 = encoder.encodeToString(salt),
            ivB64 = encoder.encodeToString(iv),
            ciphertextB64 = encoder.encodeToString(ciphertext)
        )
        return json.encodeToString(envelope)
    }

    fun decryptJson(encryptedEnvelopeJson: String, passphrase: String): Result<String> = runCatching {
        val envelope = json.decodeFromString<EncryptedBackupEnvelope>(encryptedEnvelopeJson)
        require(envelope.magic == EncryptedBackupEnvelope.MAGIC) { "Unsupported backup encryption format." }
        val decoder = Base64.getDecoder()
        val salt = decoder.decode(envelope.saltB64)
        val iv = decoder.decode(envelope.ivB64)
        val ciphertext = decoder.decode(envelope.ciphertextB64)
        val iterations = envelope.iterations.coerceIn(10_000, 1_000_000)
        val key = deriveAesKey(passphrase.toCharArray(), salt, iterations)

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        cipher.updateAAD(EncryptedBackupEnvelope.MAGIC.toByteArray(Charsets.UTF_8))
        val plain = cipher.doFinal(ciphertext)
        String(plain, Charsets.UTF_8)
    }

    private fun deriveAesKey(chars: CharArray, salt: ByteArray, iterations: Int): SecretKeySpec {
        val spec = PBEKeySpec(chars, salt, iterations, KEY_BITS)
        return try {
            val keyBytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                .generateSecret(spec).encoded
            SecretKeySpec(keyBytes, "AES")
        } finally {
            spec.clearPassword()
        }
    }
}
