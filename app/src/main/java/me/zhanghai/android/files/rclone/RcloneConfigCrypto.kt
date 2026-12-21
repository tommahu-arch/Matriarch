/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.rclone

import org.bouncycastle.crypto.engines.XSalsa20Engine
import org.bouncycastle.crypto.generators.Poly1305KeyGenerator
import org.bouncycastle.crypto.macs.Poly1305
import org.bouncycastle.crypto.params.KeyParameter
import org.bouncycastle.crypto.params.ParametersWithIV
import org.bouncycastle.util.encoders.Base64
import java.io.IOException
import java.security.MessageDigest
import java.security.SecureRandom
import java.text.Normalizer

/**
 * rclone's encrypted config file format (`rclone config encryption`, fs/config/crypt.go): a header,
 * then the base64 of a 24 byte nonce and a NaCl secretbox (XSalsa20-Poly1305) of the config text,
 * whose key is SHA-256 of "[" + password + "][rclone-config]". The password is given to rclone in
 * `RCLONE_CONFIG_PASS`, so rclone then reads and writes the file encrypted by itself.
 */
object RcloneConfigCrypto {
    const val MARKER = "RCLONE_ENCRYPT_V0:"
    private const val HEADER = "# Encrypted rclone configuration File\n\n$MARKER\n"
    private const val NONCE_SIZE = 24
    private const val TAG_SIZE = 16

    /** Whether the first line that is not empty or a comment is the encryption marker. */
    fun isEncrypted(text: String): Boolean {
        for (line in text.lineSequence()) {
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#") || trimmed.startsWith(";")) {
                continue
            }
            return trimmed == MARKER
        }
        return false
    }

    fun encrypt(plain: ByteArray, password: String, nonce: ByteArray = randomNonce()): String {
        val key = keyOf(password)
        val engine = XSalsa20Engine().apply { init(true, ParametersWithIV(KeyParameter(key), nonce)) }
        // The first 32 bytes of the key stream are the Poly1305 key; the text uses the rest.
        val polyKey = ByteArray(32).also { engine.processBytes(ByteArray(32), 0, 32, it, 0) }
        val cipherText = ByteArray(plain.size).also { engine.processBytes(plain, 0, plain.size, it, 0) }
        val tag = poly1305(polyKey, cipherText)
        return HEADER + Base64.toBase64String(nonce + tag + cipherText) + "\n"
    }

    @Throws(IOException::class)
    fun decrypt(text: String, password: String): ByteArray {
        val markerIndex = text.indexOf(MARKER)
        if (markerIndex < 0) {
            throw IOException("Not an encrypted rclone configuration")
        }
        val box = try {
            Base64.decode(text.substring(markerIndex + MARKER.length).trim())
        } catch (e: Exception) {
            throw IOException("The encrypted rclone configuration is damaged", e)
        }
        if (box.size < NONCE_SIZE + TAG_SIZE) {
            throw IOException("The encrypted rclone configuration is too short")
        }
        val nonce = box.copyOfRange(0, NONCE_SIZE)
        val tag = box.copyOfRange(NONCE_SIZE, NONCE_SIZE + TAG_SIZE)
        val cipherText = box.copyOfRange(NONCE_SIZE + TAG_SIZE, box.size)
        val engine = XSalsa20Engine().apply {
            init(false, ParametersWithIV(KeyParameter(keyOf(password)), nonce))
        }
        val polyKey = ByteArray(32).also { engine.processBytes(ByteArray(32), 0, 32, it, 0) }
        if (!MessageDigest.isEqual(tag, poly1305(polyKey, cipherText))) {
            throw IOException("The rclone configuration cannot be decrypted (wrong key or damaged)")
        }
        return ByteArray(cipherText.size).also { engine.processBytes(cipherText, 0, cipherText.size, it, 0) }
    }

    private fun keyOf(password: String): ByteArray =
        MessageDigest.getInstance("SHA-256").digest(
            "[${Normalizer.normalize(password, Normalizer.Form.NFKC)}][rclone-config]"
                .toByteArray(Charsets.UTF_8)
        )

    private fun poly1305(key: ByteArray, data: ByteArray): ByteArray {
        val polyKey = key.copyOf()
        Poly1305KeyGenerator.clamp(polyKey)
        val mac = Poly1305().apply { init(KeyParameter(polyKey)) }
        mac.update(data, 0, data.size)
        return ByteArray(TAG_SIZE).also { mac.doFinal(it, 0) }
    }

    private fun randomNonce(): ByteArray = ByteArray(NONCE_SIZE).also { SecureRandom().nextBytes(it) }
}
