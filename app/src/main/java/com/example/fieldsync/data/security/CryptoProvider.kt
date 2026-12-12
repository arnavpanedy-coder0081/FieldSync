package com.example.fieldsync.data.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

interface CryptoProvider {
    fun encrypt(plaintext: String): String
    fun decrypt(value: String): String
    fun sha256Hex(bytes: ByteArray): String
}

/**
 * AES-256-GCM encryption provider backed by the Android Keystore system.
 * Sensitive record answers, conflict payloads, and auth tokens are encrypted at rest
 * with hardware-backed or OS-isolated keys never stored in source code.
 */
class AndroidKeystoreCryptoProvider(
    private val keyAlias: String = DEFAULT_KEY_ALIAS
) : CryptoProvider {

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(keyAlias, null) as? SecretKey
        if (existing != null) return existing

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            keyAlias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    override fun encrypt(plaintext: String): String {
        if (plaintext.isEmpty()) return ""
        val key = getOrCreateKey()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(iv.size + ciphertext.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(ciphertext, 0, combined, iv.size, ciphertext.size)
        return PREFIX_V1 + Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    override fun decrypt(value: String): String {
        if (value.isEmpty()) return ""
        if (!value.startsWith(PREFIX_V1)) {
            // Backward-compatible read for unencrypted legacy values prior to encryption
            return value
        }
        val raw = Base64.decode(value.removePrefix(PREFIX_V1), Base64.NO_WRAP)
        require(raw.size > GCM_IV_LENGTH) { "Invalid encrypted payload" }
        val iv = raw.copyOfRange(0, GCM_IV_LENGTH)
        val ciphertext = raw.copyOfRange(GCM_IV_LENGTH, raw.size)
        val key = getOrCreateKey()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
        return String(cipher.doFinal(ciphertext), Charsets.UTF_8)
    }

    override fun sha256Hex(bytes: ByteArray): String = Sha256.hex(bytes)

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val DEFAULT_KEY_ALIAS = "fieldsync_master_key_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_IV_LENGTH = 12
        private const val GCM_TAG_LENGTH_BITS = 128
        const val PREFIX_V1 = "enc:v1:"
    }
}

/**
 * Pure JVM AES-256-GCM provider used in unit tests and Robolectric environments
 * where AndroidKeyStore hardware modules are unavailable.
 */
class JvmAesGcmCryptoProvider(
    private val secretKey: SecretKey = generateRandomKey()
) : CryptoProvider {

    private val random = SecureRandom()

    override fun encrypt(plaintext: String): String {
        if (plaintext.isEmpty()) return ""
        val iv = ByteArray(12).also { random.nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secretKey, GCMParameterSpec(128, iv))
        val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(iv.size + ciphertext.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(ciphertext, 0, combined, iv.size, ciphertext.size)
        return AndroidKeystoreCryptoProvider.PREFIX_V1 + Base64Compat.encode(combined)
    }

    override fun decrypt(value: String): String {
        if (value.isEmpty()) return ""
        if (!value.startsWith(AndroidKeystoreCryptoProvider.PREFIX_V1)) return value
        val raw = Base64Compat.decode(value.removePrefix(AndroidKeystoreCryptoProvider.PREFIX_V1))
        require(raw.size > 12) { "Invalid encrypted payload" }
        val iv = raw.copyOfRange(0, 12)
        val ciphertext = raw.copyOfRange(12, raw.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(128, iv))
        return String(cipher.doFinal(ciphertext), Charsets.UTF_8)
    }

    override fun sha256Hex(bytes: ByteArray): String = Sha256.hex(bytes)

    companion object {
        fun generateRandomKey(): SecretKey {
            val bytes = ByteArray(32).also { SecureRandom().nextBytes(it) }
            return SecretKeySpec(bytes, "AES")
        }
    }
}

object Sha256 {
    fun hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }
}

/**
 * Salted PBKDF2-HMAC-SHA256 PIN hashing for optional local supervisor/admin lock.
 * Never ships with a hardcoded default PIN.
 */
object PinHasher {
    private const val ITERATIONS = 100_000
    private const val KEY_LENGTH_BITS = 256
    private const val SALT_BYTES = 16

    fun hashPin(pin: String): String {
        require(pin.length in 4..12) { "PIN must be 4 to 12 characters" }
        val salt = ByteArray(SALT_BYTES).also { SecureRandom().nextBytes(it) }
        val hash = pbkdf2(pin.toCharArray(), salt)
        return "${Base64Compat.encode(salt)}:${Base64Compat.encode(hash)}"
    }

    fun verifyPin(pin: String, storedHash: String): Boolean {
        if (storedHash.isBlank() || !storedHash.contains(':')) return false
        val parts = storedHash.split(':', limit = 2)
        val salt = runCatching { Base64Compat.decode(parts[0]) }.getOrNull() ?: return false
        val expected = runCatching { Base64Compat.decode(parts[1]) }.getOrNull() ?: return false
        val actual = pbkdf2(pin.toCharArray(), salt)
        return MessageDigest.isEqual(expected, actual)
    }

    private fun pbkdf2(chars: CharArray, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(chars, salt, ITERATIONS, KEY_LENGTH_BITS)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }
}

/**
 * Pure Kotlin RFC-4648 Base64 codec compatible with API 24+ and non-Android JVM tests.
 */
private object Base64Compat {
    private const val ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"
    private val DECODE_TABLE = IntArray(256) { -1 }.apply {
        ALPHABET.forEachIndexed { idx, ch -> this[ch.code] = idx }
    }

    fun encode(input: ByteArray): String {
        if (input.isEmpty()) return ""
        val out = StringBuilder(((input.size + 2) / 3) * 4)
        var i = 0
        while (i < input.size) {
            val b0 = input[i].toInt() and 0xFF
            val hasB1 = i + 1 < input.size
            val hasB2 = i + 2 < input.size
            val b1 = if (hasB1) input[i + 1].toInt() and 0xFF else 0
            val b2 = if (hasB2) input[i + 2].toInt() and 0xFF else 0

            out.append(ALPHABET[b0 ushr 2])
            out.append(ALPHABET[((b0 and 0x03) shl 4) or (b1 ushr 4)])
            out.append(if (hasB1) ALPHABET[((b1 and 0x0F) shl 2) or (b2 ushr 6)] else '=')
            out.append(if (hasB2) ALPHABET[b2 and 0x3F] else '=')
            i += 3
        }
        return out.toString()
    }

    fun decode(encoded: String): ByteArray {
        val clean = encoded.trim()
        if (clean.isEmpty()) return ByteArray(0)
        require(clean.length % 4 == 0) { "Invalid Base64 length" }
        val padding = clean.takeLastWhile { it == '=' }.length
        val output = ByteArray((clean.length / 4) * 3 - padding)
        var outIdx = 0
        var i = 0
        while (i < clean.length) {
            val c0 = decodeChar(clean[i])
            val c1 = decodeChar(clean[i + 1])
            val c2 = if (clean[i + 2] == '=') 0 else decodeChar(clean[i + 2])
            val c3 = if (clean[i + 3] == '=') 0 else decodeChar(clean[i + 3])

            val triple = (c0 shl 18) or (c1 shl 12) or (c2 shl 6) or c3
            output[outIdx++] = ((triple ushr 16) and 0xFF).toByte()
            if (clean[i + 2] != '=') output[outIdx++] = ((triple ushr 8) and 0xFF).toByte()
            if (clean[i + 3] != '=') output[outIdx++] = (triple and 0xFF).toByte()
            i += 4
        }
        return output
    }

    private fun decodeChar(ch: Char): Int {
        val code = ch.code
        val mapped = if (code in DECODE_TABLE.indices) DECODE_TABLE[code] else -1
        require(mapped >= 0) { "Invalid Base64 character: $ch" }
        return mapped
    }
}
