/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.provider.sftp.client

import android.util.Base64
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.security.PublicKey
import me.zhanghai.android.files.app.application
import me.zhanghai.android.files.security.PromptRequest
import me.zhanghai.android.files.security.UserPrompt
import net.schmizz.sshj.common.Buffer
import net.schmizz.sshj.common.KeyType
import net.schmizz.sshj.transport.verification.HostKeyVerifier
import org.json.JSONArray
import org.json.JSONObject

/**
 * Trust on first use: the first key a server presents is shown to the user (SHA-256 fingerprint,
 * as `ssh` does) and remembered; a different key later is refused unless the user trusts the new
 * one after a warning. Kept in `filesDir/ssh_known_hosts.json`.
 */
object HostKeyStore : HostKeyVerifier {
    private class Known(val algorithm: String, val key: String, val fingerprint: String)

    private val lock = Any()

    private fun file() = File(application.filesDir, "ssh_known_hosts.json")

    private fun load(): MutableMap<String, MutableList<Known>> {
        val result = mutableMapOf<String, MutableList<Known>>()
        try {
            val file = file()
            if (file.exists()) {
                val json = JSONObject(file.readText())
                for (host in json.keys()) {
                    val array = json.getJSONArray(host)
                    result[host] = (0 until array.length()).mapTo(mutableListOf()) {
                        val item = array.getJSONObject(it)
                        Known(
                            item.getString("algorithm"), item.getString("key"),
                            item.getString("fingerprint")
                        )
                    }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return result
    }

    private fun save(hosts: Map<String, List<Known>>) {
        val json = JSONObject()
        hosts.forEach { (host, keys) ->
            json.put(
                host,
                JSONArray(keys.map {
                    JSONObject().put("algorithm", it.algorithm).put("key", it.key)
                        .put("fingerprint", it.fingerprint)
                })
            )
        }
        val file = file()
        val temporary = File(file.parentFile, file.name + ".tmp")
        temporary.writeText(json.toString())
        if (!temporary.renameTo(file)) {
            throw IOException("Cannot save the known SSH hosts")
        }
    }

    private fun hostId(host: String, port: Int) = "${host.lowercase()}:$port"

    fun fingerprint(key: PublicKey): String {
        val blob = Buffer.PlainBuffer().putPublicKey(key).compactData
        val digest = MessageDigest.getInstance("SHA-256").digest(blob)
        return "SHA256:" + Base64.encodeToString(digest, Base64.NO_WRAP or Base64.NO_PADDING)
    }

    override fun verify(hostname: String, port: Int, key: PublicKey): Boolean {
        val id = hostId(hostname, port)
        val algorithm = KeyType.fromKey(key).toString()
        val encoded = Base64.encodeToString(key.encoded, Base64.NO_WRAP)
        val fingerprint = fingerprint(key)
        synchronized(UserPrompt.lock) {
            val hosts = synchronized(lock) { load() }
            val known = hosts[id].orEmpty()
            if (known.any { it.algorithm == algorithm && it.key == encoded }) {
                return true
            }
            val previous = known.firstOrNull { it.algorithm == algorithm }
            val request = if (previous != null) {
                PromptRequest.ChangedHostKey(
                    hostname, port, algorithm, previous.fingerprint, fingerprint
                )
            } else {
                PromptRequest.NewHostKey(hostname, port, algorithm, fingerprint)
            }
            if (UserPrompt.ask(request) != true) {
                return false
            }
            synchronized(lock) {
                val list = hosts.getOrPut(id) { mutableListOf() }
                list.removeAll { it.algorithm == algorithm }
                list += Known(algorithm, encoded, fingerprint)
                save(hosts)
            }
            return true
        }
    }

    override fun findExistingAlgorithms(hostname: String, port: Int): List<String> =
        synchronized(lock) { load()[hostId(hostname, port)].orEmpty().map { it.algorithm } }
}
