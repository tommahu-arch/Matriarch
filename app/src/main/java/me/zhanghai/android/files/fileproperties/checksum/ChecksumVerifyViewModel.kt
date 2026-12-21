/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.fileproperties.checksum

import android.os.AsyncTask
import android.os.SystemClock
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import java.io.InterruptedIOException
import java.util.concurrent.ExecutorService
import java.util.concurrent.Future
import java8.nio.file.NoSuchFileException
import java8.nio.file.Path
import java8.nio.file.attribute.BasicFileAttributes
import me.zhanghai.android.files.provider.common.newInputStream
import me.zhanghai.android.files.provider.common.readAttributes

/**
 * Reads a checksum file and lists its entries without hashing anything; [verify] then checks the
 * entries the user chose, all of them or one, when the user asks for it.
 */
class ChecksumVerifyViewModel(private val checksumFile: Path) : ViewModel() {
    val algorithm: ChecksumInfo.Algorithm? =
        ChecksumFiles.algorithmOf(checksumFile.fileName.toString())

    class Row(val entry: ChecksumFiles.Entry, val path: Path?) {
        @Volatile
        var status: Status = Status.Pending

        @Volatile
        var checked: Boolean = true
    }

    sealed class Status {
        object Pending : Status()
        object Running : Status()
        class Ok(val actual: String) : Status()
        class Differs(val actual: String) : Status()
        object Missing : Status()
        class Error(val message: String) : Status()
    }

    sealed class LoadState {
        object Loading : LoadState()
        class Ready(val malformedLineCount: Int) : LoadState()
        class Failed(val throwable: Throwable) : LoadState()
    }

    class Progress(
        val currentName: String,
        val fileIndex: Int,
        val fileCount: Int,
        val doneSize: Long,
        val totalSize: Long
    )

    private val _loadState = MutableLiveData<LoadState>(LoadState.Loading)
    val loadState: LiveData<LoadState>
        get() = _loadState

    /** The same list is posted again whenever a status changes. */
    private val _rows = MutableLiveData<List<Row>>(emptyList())
    val rows: LiveData<List<Row>>
        get() = _rows

    private val _running = MutableLiveData(false)
    val running: LiveData<Boolean>
        get() = _running

    private val _progress = MutableLiveData<Progress?>(null)
    val progress: LiveData<Progress?>
        get() = _progress

    private val executor = AsyncTask.THREAD_POOL_EXECUTOR as ExecutorService

    private val loadFuture: Future<*> = executor.submit { load() }

    private var verifyFuture: Future<*>? = null

    private fun load() {
        try {
            val algorithm = algorithm!!
            val text = checksumFile.newInputStream().use { it.readBytes().toString(Charsets.UTF_8) }
            val parsed = ChecksumFiles.parse(text, algorithm)
            val baseDirectory = checksumFile.parent
            val list = parsed.entries.map { entry ->
                val path = try {
                    baseDirectory.resolve(entry.path)
                } catch (e: Exception) {
                    null
                }
                Row(entry, path)
            }
            _rows.postValue(list)
            _loadState.postValue(LoadState.Ready(parsed.malformedLineCount))
        } catch (e: InterruptedIOException) {
            // Cancelled.
        } catch (e: Exception) {
            _loadState.postValue(LoadState.Failed(e))
        }
    }

    /** Checks [indices] of the list, one after the other; call on the main thread. */
    fun verify(indices: List<Int>) {
        if (_running.value == true || indices.isEmpty()) {
            return
        }
        val list = _rows.value!!
        _running.value = true
        verifyFuture = executor.submit {
            try {
                doVerify(list, indices.filter { it in list.indices })
            } finally {
                _progress.postValue(null)
                _running.postValue(false)
            }
        }
    }

    fun stop() {
        verifyFuture?.cancel(true)
    }

    private fun doVerify(list: List<Row>, indices: List<Int>) {
        val algorithm = algorithm!!
        val selected = indices.map { list[it] }
        selected.forEach { it.status = Status.Pending }
        _rows.postValue(list)
        try {
            // Look every file up first so that progress can be measured in bytes.
            val sizes = selected.map { row ->
                val path = row.path
                if (path == null) {
                    row.status = Status.Error(row.entry.path)
                    return@map 0L
                }
                try {
                    val attributes = path.readAttributes(BasicFileAttributes::class.java)
                    if (attributes.isRegularFile) {
                        attributes.size()
                    } else {
                        row.status = Status.Error("Not a regular file")
                        0L
                    }
                } catch (e: NoSuchFileException) {
                    row.status = Status.Missing
                    0L
                } catch (e: InterruptedIOException) {
                    throw e
                } catch (e: Exception) {
                    row.status = Status.Error(e.toString())
                    0L
                }
            }
            _rows.postValue(list)
            val totalSize = sizes.sum()
            var doneSize = 0L
            var lastPostMillis = 0L
            selected.forEachIndexed { index, row ->
                if (row.status != Status.Pending) {
                    return@forEachIndexed
                }
                val name = row.entry.path
                row.status = Status.Running
                _rows.postValue(list)
                try {
                    val actual = row.path!!.computeChecksums(listOf(algorithm)) {
                        doneSize += it
                        val now = SystemClock.elapsedRealtime()
                        if (now - lastPostMillis > 100) {
                            lastPostMillis = now
                            _progress.postValue(
                                Progress(name, index + 1, selected.size, doneSize, totalSize)
                            )
                        }
                    }.getValue(algorithm)
                    row.status = if (actual.equals(row.entry.hash, true)) {
                        Status.Ok(actual)
                    } else {
                        Status.Differs(actual)
                    }
                } catch (e: InterruptedIOException) {
                    throw e
                } catch (e: Exception) {
                    if (Thread.currentThread().isInterrupted) {
                        throw InterruptedIOException()
                    }
                    row.status = Status.Error(e.toString())
                }
                _rows.postValue(list)
            }
        } catch (e: InterruptedIOException) {
            // Stopped: what was not checked yet goes back to waiting.
            selected.forEach {
                if (it.status == Status.Running) it.status = Status.Pending
            }
            _rows.postValue(list)
        }
    }

    override fun onCleared() {
        loadFuture.cancel(true)
        verifyFuture?.cancel(true)
    }
}
