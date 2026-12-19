/*
 * Copyright (c) 2024 Hai Zhang <dreaming.in.code.zh@gmail.com>
 * All Rights Reserved.
 */

package me.zhanghai.android.files.fileproperties.checksum

import android.os.AsyncTask
import java8.nio.file.Path
import me.zhanghai.android.files.fileproperties.PathObserverLiveData
import me.zhanghai.android.files.provider.common.readAttributes
import me.zhanghai.android.files.settings.Settings
import me.zhanghai.android.files.util.Failure
import me.zhanghai.android.files.util.Loading
import me.zhanghai.android.files.util.Stateful
import me.zhanghai.android.files.util.Success
import me.zhanghai.android.files.util.valueCompat
import java8.nio.file.attribute.BasicFileAttributes
import java.util.concurrent.ExecutorService
import java.util.concurrent.Future

class ChecksumInfoLiveData(path: Path) : PathObserverLiveData<Stateful<ChecksumInfo>>(path) {
    private var future: Future<Unit>? = null

    /** The algorithms to (re)compute, or null until the first, size-dependent decision. */
    @Volatile
    private var requested: Set<ChecksumInfo.Algorithm>? = null

    init {
        loadValue()
        observe()
    }

    override fun loadValue() {
        load(null)
    }

    /** Compute [algorithms] on demand, keeping the checksums that are already known. */
    fun calculate(algorithms: Collection<ChecksumInfo.Algorithm>) {
        val missing = algorithms.toSet() - valueCompat.value?.checksums?.keys.orEmpty()
        if (missing.isEmpty()) {
            return
        }
        requested = requested.orEmpty() + missing
        load(missing)
    }

    private fun load(only: Set<ChecksumInfo.Algorithm>?) {
        future?.cancel(true)
        val previous = value?.value
        value = Loading(previous)
        val maxAutoSize = Settings.CHECKSUM_AUTO_CALCULATE_MAX_SIZE.valueCompat.toLongOrNull()
            ?.let { if (it < 0) Long.MAX_VALUE else it * 1024 * 1024 } ?: Long.MAX_VALUE
        val known = if (only != null) previous?.checksums.orEmpty() else emptyMap()
        future = (AsyncTask.THREAD_POOL_EXECUTOR as ExecutorService).submit<Unit> {
            val value = try {
                val size = path.readAttributes(BasicFileAttributes::class.java).size()
                val algorithms = only ?: requested
                    ?: if (size <= maxAutoSize) ChecksumInfo.Algorithm.enabled().toSet() else emptySet()
                if (only == null) {
                    requested = algorithms
                }
                val computed = if (algorithms.isEmpty()) {
                    emptyMap()
                } else {
                    path.computeChecksums(algorithms)
                }
                Success(ChecksumInfo(known + computed, size))
            } catch (e: Exception) {
                Failure(valueCompat.value, e)
            }
            postValue(value)
        }
    }

    override fun close() {
        super.close()

        future?.cancel(true)
    }
}
