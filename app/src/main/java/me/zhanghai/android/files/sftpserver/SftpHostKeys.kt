/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.sftpserver

import android.content.Context
import android.util.Base64
import java.io.File
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.spec.ECGenParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import me.zhanghai.android.files.security.SecretBox
import org.apache.sshd.common.config.keys.KeyUtils
import org.json.JSONArray
import org.json.JSONObject

/**
 * The SFTP server's host keys (ECDSA P-256 and RSA 3072, so that old and new clients both find
 * one they know), created on first use and kept in the app's private storage, each pair
 * encrypted with the Keystore key.
 */
object SftpHostKeys {
    private const val FILE_NAME = "sftp_server_host_keys.json"

    private val lock = Any()

    private fun file(context: Context) = File(context.filesDir, FILE_NAME)

    fun loadOrCreate(context: Context): List<KeyPair> = synchronized(lock) {
        read(context)?.let { return it }
        val keys = listOf(generate("EC"), generate("RSA"))
        write(context, keys)
        keys
    }

    /** The SHA-256 fingerprints, or null if the keys have not been created yet. */
    fun fingerprints(context: Context): List<String>? = synchronized(lock) {
        read(context)?.map { KeyUtils.getFingerPrint(it.public) }
    }

    fun delete(context: Context) {
        synchronized(lock) { file(context).delete() }
    }

    private fun generate(algorithm: String): KeyPair {
        val generator = KeyPairGenerator.getInstance(algorithm)
        if (algorithm == "EC") {
            generator.initialize(ECGenParameterSpec("secp256r1"))
        } else {
            generator.initialize(3072)
        }
        return generator.generateKeyPair()
    }

    private fun read(context: Context): List<KeyPair>? {
        val file = file(context)
        if (!file.isFile) {
            return null
        }
        return try {
            val array = JSONArray(file.readText())
            (0 until array.length()).map {
                val item = array.getJSONObject(it)
                val (private, public) = SecretBox.decryptString(item.getString("secret")).split(':')
                val factory = KeyFactory.getInstance(item.getString("type"))
                KeyPair(
                    factory.generatePublic(X509EncodedKeySpec(Base64.decode(public, Base64.NO_WRAP))),
                    factory.generatePrivate(PKCS8EncodedKeySpec(Base64.decode(private, Base64.NO_WRAP)))
                )
            }
        } catch (e: me.zhanghai.android.files.security.CredentialsLockedException) {
            // Locked is not damaged: never replace the keys because of it.
            throw e
        } catch (e: Exception) {
            // Unreadable (for example the Keystore key is gone): make new ones rather than refusing to start.
            e.printStackTrace()
            null
        }
    }

    private fun write(context: Context, keys: List<KeyPair>) {
        val array = JSONArray()
        for (key in keys) {
            val type = if (key.public.algorithm == "EC" || key.public.algorithm == "ECDSA") "EC" else "RSA"
            val secret = Base64.encodeToString(key.private.encoded, Base64.NO_WRAP) + ":" +
                Base64.encodeToString(key.public.encoded, Base64.NO_WRAP)
            array.put(JSONObject().put("type", type).put("secret", SecretBox.encryptString(secret)))
        }
        val file = file(context)
        val temp = File(file.parentFile, "$FILE_NAME.tmp")
        temp.writeText(array.toString())
        check(temp.renameTo(file)) { "Cannot save the host keys" }
    }
}
