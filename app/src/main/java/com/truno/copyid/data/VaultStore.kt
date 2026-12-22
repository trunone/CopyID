package com.truno.copyid.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID

data class VaultMeta(
    val id: String,
    val recipient: String,
    val purpose: String,
    val date: String,
    val createdAt: Long,
    val redactionCount: Int,
    val width: Int,
    val height: Int,
)

class VaultItem(val meta: VaultMeta, val thumbnail: Bitmap?)

sealed interface UnlockResult {
    data class Success(val key: ByteArray) : UnlockResult
    data class WrongPin(val attemptsLeft: Int) : UnlockResult
    data class Locked(val remainingMs: Long) : UnlockResult
}

/**
 * Encrypted, PIN-protected vault on the device. Every saved copy is stored as a single
 * AES-256-GCM encrypted *.kpid file; the vault key is wrapped with a key derived from the PIN.
 */
class VaultStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val dir = File(context.applicationContext.filesDir, "vault").apply { mkdirs() }

    fun hasPin(): Boolean = prefs.contains(KEY_WRAPPED) && prefs.contains(KEY_SALT)

    /** Number of stored copies (file count only, no sensitive data). */
    fun savedCount(): Int = dir.listFiles { f -> f.isFile && f.name.endsWith(SUFFIX) }?.size ?: 0

    /** Creates a new random vault key, wraps it with the PIN and stores the wrapped key. */
    fun setupPin(pin: String): ByteArray {
        val vaultKey = VaultCrypto.newVaultKey()
        val salt = VaultCrypto.randomBytes(SALT_BYTES)
        val wrapped = VaultCrypto.wrapVaultKey(pin.toCharArray(), salt, vaultKey, VaultCrypto.ITERATIONS)
        prefs.edit()
            .putString(KEY_SALT, Base64.encodeToString(salt, Base64.NO_WRAP))
            .putString(KEY_WRAPPED, Base64.encodeToString(wrapped, Base64.NO_WRAP))
            .putInt(KEY_ITERATIONS, VaultCrypto.ITERATIONS)
            .putInt(KEY_FAILED, 0)
            .putLong(KEY_LOCK_UNTIL, 0L)
            .apply()
        return vaultKey
    }

    fun lockRemainingMs(): Long {
        val lockUntil = prefs.getLong(KEY_LOCK_UNTIL, 0L)
        return (lockUntil - System.currentTimeMillis()).coerceAtLeast(0L)
    }

    fun unlock(pin: String): UnlockResult {
        val now = System.currentTimeMillis()
        val lockUntil = prefs.getLong(KEY_LOCK_UNTIL, 0L)
        if (now < lockUntil) return UnlockResult.Locked(lockUntil - now)

        val salt = prefs.getString(KEY_SALT, null)?.let { runCatching { Base64.decode(it, Base64.NO_WRAP) }.getOrNull() }
        val wrapped = prefs.getString(KEY_WRAPPED, null)?.let { runCatching { Base64.decode(it, Base64.NO_WRAP) }.getOrNull() }
        val iterations = prefs.getInt(KEY_ITERATIONS, VaultCrypto.ITERATIONS)
        if (salt == null || wrapped == null) return UnlockResult.WrongPin(0)

        val key = VaultCrypto.unwrapVaultKey(pin.toCharArray(), salt, wrapped, iterations)
        if (key != null) {
            prefs.edit().putInt(KEY_FAILED, 0).putLong(KEY_LOCK_UNTIL, 0L).apply()
            return UnlockResult.Success(key)
        }

        val failed = prefs.getInt(KEY_FAILED, 0) + 1
        return if (failed >= MAX_ATTEMPTS) {
            prefs.edit().putInt(KEY_FAILED, 0).putLong(KEY_LOCK_UNTIL, now + LOCKOUT_MS).apply()
            UnlockResult.Locked(LOCKOUT_MS)
        } else {
            prefs.edit().putInt(KEY_FAILED, failed).apply()
            UnlockResult.WrongPin(MAX_ATTEMPTS - failed)
        }
    }

    /** Irreversibly wipes the vault key, all saved copies and lockout state. */
    fun resetVault() {
        dir.listFiles()?.forEach { it.delete() }
        prefs.edit().clear().apply()
    }

    fun saveCopy(
        vaultKey: ByteArray,
        recipient: String,
        purpose: String,
        date: String,
        redactionCount: Int,
        bitmap: Bitmap,
    ): VaultMeta? {
        return try {
            val id = UUID.randomUUID().toString()
            val createdAt = System.currentTimeMillis()
            val meta = VaultMeta(id, recipient, purpose, date, createdAt, redactionCount, bitmap.width, bitmap.height)
            val metaJson = JSONObject().apply {
                put("id", id)
                put("recipient", recipient)
                put("purpose", purpose)
                put("date", date)
                put("createdAt", createdAt)
                put("redactionCount", redactionCount)
                put("width", bitmap.width)
                put("height", bitmap.height)
            }.toString().toByteArray(Charsets.UTF_8)
            val bos = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, 92, bos)
            val payload = VaultPayload.pack(metaJson, bos.toByteArray())
            val sealed = VaultCrypto.sealFile(vaultKey, payload)
            val tmp = File(dir, "$id.tmp")
            val target = File(dir, "$id$SUFFIX")
            tmp.writeBytes(sealed)
            if (!tmp.renameTo(target)) {
                tmp.delete()
                null
            } else {
                meta
            }
        } catch (_: Exception) {
            null
        }
    }

    /** Decrypts all entries and builds list thumbnails. Returns an empty list if nothing is readable. */
    fun list(vaultKey: ByteArray): List<VaultItem> {
        val files = dir.listFiles { f -> f.isFile && f.name.endsWith(SUFFIX) } ?: return emptyList()
        val items = mutableListOf<VaultItem>()
        for (file in files) {
            val (meta, imageBytes) = readEntry(vaultKey, file) ?: continue
            items += VaultItem(meta, decodeThumbnail(imageBytes, THUMB_MAX_DIM))
        }
        return items.sortedByDescending { it.meta.createdAt }
    }

    fun loadImage(vaultKey: ByteArray, id: String): Bitmap? {
        val file = File(dir, "$id$SUFFIX")
        if (!file.exists()) return null
        val (_, imageBytes) = readEntry(vaultKey, file) ?: return null
        return BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size)
    }

    fun delete(id: String): Boolean {
        val file = File(dir, "$id$SUFFIX")
        return !file.exists() || file.delete()
    }

    private fun readEntry(vaultKey: ByteArray, file: File): Pair<VaultMeta, ByteArray>? {
        return try {
            val opened = VaultCrypto.openFile(vaultKey, file.readBytes()) ?: return null
            val (metaBytes, imageBytes) = VaultPayload.unpack(opened) ?: return null
            val jo = JSONObject(String(metaBytes, Charsets.UTF_8))
            val meta = VaultMeta(
                id = jo.getString("id"),
                recipient = jo.optString("recipient"),
                purpose = jo.optString("purpose"),
                date = jo.optString("date"),
                createdAt = jo.optLong("createdAt"),
                redactionCount = jo.optInt("redactionCount"),
                width = jo.optInt("width"),
                height = jo.optInt("height"),
            )
            meta to imageBytes
        } catch (_: Exception) {
            null
        }
    }

    private fun decodeThumbnail(bytes: ByteArray, maxDim: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val longSide = maxOf(bounds.outWidth, bounds.outHeight)
        if (longSide <= 0) return null
        var sample = 1
        while (longSide / (sample * 2) >= maxDim) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    }

    companion object {
        private const val PREFS = "vault_prefs"
        private const val KEY_SALT = "kdf_salt"
        private const val KEY_WRAPPED = "wrapped_key"
        private const val KEY_ITERATIONS = "kdf_iterations"
        private const val KEY_FAILED = "failed_attempts"
        private const val KEY_LOCK_UNTIL = "lock_until"
        private const val SALT_BYTES = 16
        private const val SUFFIX = ".kpid"
        const val MAX_ATTEMPTS = 5
        const val LOCKOUT_MS = 30_000L
        private const val THUMB_MAX_DIM = 480
    }
}
