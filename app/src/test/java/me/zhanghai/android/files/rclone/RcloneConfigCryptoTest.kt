/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.rclone

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import java.io.IOException

/**
 * `sample.enc` was made by rclone itself (fs/config `Encrypt` with this password), so a pass here
 * means the format is really rclone's; the second test writes a file for rclone to read back.
 */
class RcloneConfigCryptoTest {
    private val password = "p4ss-W0rd_test"

    private fun resource(name: String): String =
        javaClass.getResourceAsStream("/rclone/$name")!!.readBytes().toString(Charsets.UTF_8)

    @Test
    fun decryptsWhatRcloneEncrypted() {
        val plain = RcloneConfigCrypto.decrypt(resource("sample.enc"), password)
        assertEquals(resource("sample.conf"), String(plain, Charsets.UTF_8))
    }

    @Test
    fun roundTripsAndWritesAFileForRclone() {
        val text = resource("sample.conf") + "\n[ünïcode]\ntype = local\n"
        val encrypted = RcloneConfigCrypto.encrypt(text.toByteArray(Charsets.UTF_8), password)
        assertTrue(RcloneConfigCrypto.isEncrypted(encrypted))
        assertEquals(text, String(RcloneConfigCrypto.decrypt(encrypted, password), Charsets.UTF_8))
        File(System.getProperty("java.io.tmpdir"), "kotlin-made.enc").writeText(encrypted)
    }

    @Test
    fun emptyConfigRoundTrips() {
        val encrypted = RcloneConfigCrypto.encrypt(ByteArray(0), password)
        assertEquals(0, RcloneConfigCrypto.decrypt(encrypted, password).size)
    }

    @Test
    fun wrongPasswordAndDamageAreRefused() {
        val encrypted = resource("sample.enc")
        try {
            RcloneConfigCrypto.decrypt(encrypted, "not the password")
            fail("wrong password accepted")
        } catch (e: IOException) {
        }
        val lines = encrypted.lines().toMutableList()
        val last = lines.indexOfLast { it.length > 20 }
        val chars = lines[last].toCharArray()
        chars[30] = if (chars[30] == 'A') 'B' else 'A'
        lines[last] = String(chars)
        try {
            RcloneConfigCrypto.decrypt(lines.joinToString("\n"), password)
            fail("damaged data accepted")
        } catch (e: IOException) {
        }
    }

    @Test
    fun recognisesEncryptedAndPlainText() {
        assertTrue(RcloneConfigCrypto.isEncrypted(resource("sample.enc")))
        assertFalse(RcloneConfigCrypto.isEncrypted(resource("sample.conf")))
        assertFalse(RcloneConfigCrypto.isEncrypted(""))
        // Comments and blank lines before the marker do not matter, as in rclone.
        assertTrue(RcloneConfigCrypto.isEncrypted("# x\n\n; y\nRCLONE_ENCRYPT_V0:\nAAAA"))
    }
}
