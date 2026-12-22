package com.truno.copyid.data

import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Vault cryptography (JVM + Android compatible).
 *
 * - A random 256-bit vault key encrypts every stored copy with AES-256-GCM.
 * - The vault key is wrapped with a key derived from the 6-digit access code (PBKDF2-HMAC-SHA256).
 *   The access code itself is never stored.
 */
object VaultCrypto {
    const val ITERATIONS = 120_000
    const val KEY_BYTES = 32
    const val IV_BYTES = 12
    const val TAG_BITS = 128
    const val FILE_VERSION: Byte = 1
    private const val KEY_ALGO = "AES"
    private const val TRANSFORM = "AES/GCM/NoPadding"
    private const val KDF = "PBKDF2WithHmacSHA256"

    private val rng = SecureRandom()

    fun randomBytes(n: Int): ByteArray = ByteArray(n).also { rng.nextBytes(it) }

    fun newVaultKey(): ByteArray = randomBytes(KEY_BYTES)

    fun deriveKek(pin: CharArray, salt: ByteArray, iterations: Int = ITERATIONS): ByteArray {
        val spec = PBEKeySpec(pin, salt, iterations, KEY_BYTES * 8)
        try {
            return SecretKeyFactory.getInstance(KDF).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    /** Returns IV (12 bytes) || ciphertext || tag. */
    fun encrypt(key: ByteArray, plaintext: ByteArray, iv: ByteArray = randomBytes(IV_BYTES)): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORM)
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, KEY_ALGO), GCMParameterSpec(TAG_BITS, iv))
        return iv + cipher.doFinal(plaintext)
    }

    /** Input: IV (12 bytes) || ciphertext || tag. Returns null when authentication fails. */
    fun decrypt(key: ByteArray, blob: ByteArray): ByteArray? {
        if (blob.size < IV_BYTES + TAG_BITS / 8) return null
        return try {
            val cipher = Cipher.getInstance(TRANSFORM)
            cipher.init(
                Cipher.DECRYPT_MODE,
                SecretKeySpec(key, KEY_ALGO),
                GCMParameterSpec(TAG_BITS, blob, 0, IV_BYTES)
            )
            cipher.doFinal(blob, IV_BYTES, blob.size - IV_BYTES)
        } catch (_: Exception) {
            null
        }
    }

    fun wrapVaultKey(pin: CharArray, salt: ByteArray, vaultKey: ByteArray, iterations: Int = ITERATIONS): ByteArray =
        encrypt(deriveKek(pin, salt, iterations), vaultKey)

    fun unwrapVaultKey(pin: CharArray, salt: ByteArray, wrapped: ByteArray, iterations: Int = ITERATIONS): ByteArray? =
        decrypt(deriveKek(pin, salt, iterations), wrapped)

    /** Vault file: version byte || IV || ciphertext || tag. */
    fun sealFile(vaultKey: ByteArray, plaintext: ByteArray): ByteArray =
        byteArrayOf(FILE_VERSION) + encrypt(vaultKey, plaintext)

    fun openFile(vaultKey: ByteArray, file: ByteArray): ByteArray? {
        if (file.size < 1 + IV_BYTES + TAG_BITS / 8 || file[0] != FILE_VERSION) return null
        return decrypt(vaultKey, file.copyOfRange(1, file.size))
    }

    fun wipe(bytes: ByteArray?) {
        bytes?.fill(0)
    }
}

/** Plaintext payload of a vault file: 4-byte big-endian meta length, metadata bytes, JPEG bytes. */
object VaultPayload {
    fun pack(meta: ByteArray, image: ByteArray): ByteArray {
        val out = ByteArray(4 + meta.size + image.size)
        out[0] = ((meta.size ushr 24) and 0xFF).toByte()
        out[1] = ((meta.size ushr 16) and 0xFF).toByte()
        out[2] = ((meta.size ushr 8) and 0xFF).toByte()
        out[3] = (meta.size and 0xFF).toByte()
        System.arraycopy(meta, 0, out, 4, meta.size)
        System.arraycopy(image, 0, out, 4 + meta.size, image.size)
        return out
    }

    fun unpack(bytes: ByteArray): Pair<ByteArray, ByteArray>? {
        if (bytes.size < 4) return null
        val len = ((bytes[0].toInt() and 0xFF) shl 24) or
            ((bytes[1].toInt() and 0xFF) shl 16) or
            ((bytes[2].toInt() and 0xFF) shl 8) or
            (bytes[3].toInt() and 0xFF)
        if (len < 0 || len > bytes.size - 4) return null
        return bytes.copyOfRange(4, 4 + len) to bytes.copyOfRange(4 + len, bytes.size)
    }
}
