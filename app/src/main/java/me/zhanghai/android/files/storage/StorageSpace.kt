/*
 * Copyright (c) 2026 tommahu and Claude
 *
 * This file is part of Matriarch and is licensed under the GPL-3.0.
 */

package me.zhanghai.android.files.storage

import androidx.lifecycle.MutableLiveData
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import me.zhanghai.android.files.provider.pcloud.PCloudClient
import me.zhanghai.android.files.provider.pcloud.PCloudPath
import me.zhanghai.android.files.provider.sftp.SftpPath
import me.zhanghai.android.files.provider.smb.SmbPath
import me.zhanghai.android.files.provider.webdav.WebDavPath

/**
 * Free and total space of network storages, for the drawer's subtitle (owner request 2026-12-21).
 * The drawer asks [peek], which never blocks: it returns what is known and starts a refresh in the
 * background, whose result makes the drawer rebuild through [updates]. Successful answers are kept
 * for ten minutes, failures (and servers that do not report space) for two.
 */
object StorageSpace {
    class Space(val free: Long, val total: Long)

    private class Entry(val space: Space?, val time: Long)

    private const val SUCCESS_MILLIS = 10 * 60 * 1000L
    private const val FAILURE_MILLIS = 2 * 60 * 1000L

    private val cache = ConcurrentHashMap<Long, Entry>()
    private val loading = ConcurrentHashMap.newKeySet<Long>()
    private val executor = Executors.newFixedThreadPool(2)

    /** Posts the id of a storage whose space changed. */
    val updates = MutableLiveData<Long>()

    fun isSupported(storage: Storage): Boolean =
        storage is WebDavServer || storage is RcloneRemote || storage is PCloudAccount ||
            storage is SftpServer || storage is SmbServer

    fun peek(storage: Storage): Space? {
        if (!isSupported(storage)) {
            return null
        }
        val entry = cache[storage.id]
        val now = System.currentTimeMillis()
        val maxAge = if (entry?.space != null) SUCCESS_MILLIS else FAILURE_MILLIS
        if ((entry == null || now - entry.time > maxAge) && loading.add(storage.id)) {
            executor.execute {
                try {
                    val space = query(storage)?.let { (free, total) -> Space(free, total) }
                    val old = cache.put(storage.id, Entry(space, System.currentTimeMillis()))?.space
                    if (old?.free != space?.free || old?.total != space?.total) {
                        updates.postValue(storage.id)
                    }
                } finally {
                    loading.remove(storage.id)
                }
            }
        }
        return entry?.space
    }

    private fun query(storage: Storage): Pair<Long, Long>? =
        try {
            if (storage is RcloneRemote) {
                // rclone's WebDAV server sends no quota, so ask rclone itself (`rclone about`).
                queryRclone(storage)
            } else when (val path = storage.path) {
                is WebDavPath -> me.zhanghai.android.files.provider.webdav.client.Client.getSpace(path)
                is PCloudPath -> PCloudClient.getSpace(path.authority)
                is SftpPath -> me.zhanghai.android.files.provider.sftp.client.Client.getSpace(path)
                is SmbPath -> me.zhanghai.android.files.provider.smb.client.Client.getSpace(path)
                else -> null
            }
        } catch (e: Exception) {
            null
        }

    private fun queryRclone(storage: RcloneRemote): Pair<Long, Long>? {
        val about = me.zhanghai.android.files.rclone.Rclone.call(
            "operations/about", org.json.JSONObject().put("fs", storage.fs)
        )
        val total = if (about.has("total")) about.optLong("total") else 0L
        val free = when {
            about.has("free") -> about.optLong("free")
            total > 0 && about.has("used") -> total - about.optLong("used")
            else -> return null
        }
        return free.coerceAtLeast(0) to total
    }
}
