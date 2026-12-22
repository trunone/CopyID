package com.truno.copyid

import com.truno.copyid.data.VaultCrypto
import com.truno.copyid.data.VaultPayload
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VaultCryptoTest {

    private val iterations = 1_000

    @Test
    fun wrappedKeyCanOnlyBeUnwrappedWithCorrectPin() {
        val vaultKey = VaultCrypto.newVaultKey()
        val salt = VaultCrypto.randomBytes(16)
        val wrapped = VaultCrypto.wrapVaultKey("123456".toCharArray(), salt, vaultKey, iterations)

        val good = VaultCrypto.unwrapVaultKey("123456".toCharArray(), salt, wrapped, iterations)
        assertNotNull(good)
        assertArrayEquals(vaultKey, good)

        assertNull(VaultCrypto.unwrapVaultKey("123457".toCharArray(), salt, wrapped, iterations))
        assertNull(VaultCrypto.unwrapVaultKey("654321".toCharArray(), salt, wrapped, iterations))
    }

    @Test
    fun everyWrappingUsesFreshIv() {
        val vaultKey = VaultCrypto.newVaultKey()
        val salt = VaultCrypto.randomBytes(16)
        val a = VaultCrypto.wrapVaultKey("123456".toCharArray(), salt, vaultKey, iterations)
        val b = VaultCrypto.wrapVaultKey("123456".toCharArray(), salt, vaultKey, iterations)
        assertFalse(a.contentEquals(b))
        assertArrayEquals(vaultKey, VaultCrypto.unwrapVaultKey("123456".toCharArray(), salt, a, iterations))
        assertArrayEquals(vaultKey, VaultCrypto.unwrapVaultKey("123456".toCharArray(), salt, b, iterations))
    }

    @Test
    fun sealedFileRoundTripsAndDetectsTampering() {
        val key = VaultCrypto.newVaultKey()
        val plaintext = "geheime kopie".toByteArray()
        val sealed = VaultCrypto.sealFile(key, plaintext)

        val opened = VaultCrypto.openFile(key, sealed)
        assertNotNull(opened)
        assertArrayEquals(plaintext, opened)

        // Wrong key fails authentication.
        assertNull(VaultCrypto.openFile(VaultCrypto.newVaultKey(), sealed))

        // Flipping one ciphertext byte fails authentication.
        val tampered = sealed.copyOf()
        tampered[tampered.size - 1] = (tampered[tampered.size - 1].toInt() xor 0x01).toByte()
        assertNull(VaultCrypto.openFile(key, tampered))

        // Flipping the version byte is rejected.
        val wrongVersion = sealed.copyOf()
        wrongVersion[0] = 2
        assertNull(VaultCrypto.openFile(key, wrongVersion))
    }

    @Test
    fun payloadPackAndUnpack() {
        val meta = """{"id":"abc","recipient":"Belastingdienst"}""".toByteArray()
        val image = ByteArray(2048) { (it % 251).toByte() }
        val packed = VaultPayload.pack(meta, image)
        val unpacked = VaultPayload.unpack(packed)
        assertNotNull(unpacked)
        assertArrayEquals(meta, unpacked!!.first)
        assertArrayEquals(image, unpacked.second)

        assertNull(VaultPayload.unpack(byteArrayOf(1, 2)))
        assertNull(VaultPayload.unpack(byteArrayOf(0, 0, 1, 0, 9, 9)))
    }

    @Test
    fun payloadSupportsEmptyImageAndLargeMeta() {
        val meta = ByteArray(70_000) { 0x41 }
        val packed = VaultPayload.pack(meta, ByteArray(0))
        val unpacked = VaultPayload.unpack(packed)
        assertTrue(unpacked != null && unpacked.first.size == 70_000 && unpacked.second.isEmpty())
    }

    @Test
    fun wipeClearsKeyMaterial() {
        val key = VaultCrypto.newVaultKey()
        VaultCrypto.wipe(key)
        assertTrue(key.all { it == 0.toByte() })
    }
}
