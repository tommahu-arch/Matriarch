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

class ChecksumVerifyViewModel(private val checksumFile: Path) : ViewModel() {
    val algorithm: ChecksumInfo.Algorithm? =
        ChecksumFiles.algorithmOf(checksumFile.fileName.toString())

    private val _state = MutableLiveData<State>(State.Preparing)
    val state: LiveData<State>
        get() = _state

    private val future: Future<*> =
        (AsyncTask.THREAD_POOL_EXECUTOR as ExecutorService).submit { verify() }

    private fun verify() {
        try {
            val algorithm = algorithm!!
            val text = checksumFile.newInputStream().use { it.readBytes().toString(Charsets.UTF_8) }
            val parsed = ChecksumFiles.parse(text, algorithm)
            val baseDirectory = checksumFile.parent
            // Look every file up first so that progress can be measured in bytes.
            val items = parsed.entries.map { entry ->
                val path = try {
                    baseDirectory.resolve(entry.path)
                } catch (e: Exception) {
                    null
                }
                var size = 0L
                var problem: Throwable? = null
                var missing = false
                if (path == null) {
                    problem = IllegalArgumentException(entry.path)
                } else {
                    try {
                        val attributes = path.readAttributes(BasicFileAttributes::class.java)
                        if (attributes.isRegularFile) {
                            size = attributes.size()
                        } else {
                            problem = IllegalArgumentException("Not a regular file")
                        }
                    } catch (e: NoSuchFileException) {
                        missing = true
                    } catch (e: InterruptedIOException) {
                        throw e
                    } catch (e: Exception) {
                        problem = e
                    }
                }
                Item(entry, path, size, missing, problem)
            }
            val totalSize = items.sumOf { it.size }
            var doneSize = 0L
            var lastPostMillis = 0L
            val ok = mutableListOf<Pair<String, String>>()
            val failed = mutableListOf<String>()
            val missing = mutableListOf<String>()
            val errors = mutableListOf<String>()
            items.forEachIndexed { index, item ->
                val name = item.entry.path
                when {
                    item.missing -> missing += name
                    item.problem != null -> errors += "$name: ${item.problem}"
                    else -> {
                        try {
                            val actual = item.path!!.computeChecksums(listOf(algorithm)) {
                                doneSize += it
                                val now = SystemClock.elapsedRealtime()
                                if (now - lastPostMillis > 100) {
                                    lastPostMillis = now
                                    _state.postValue(
                                        State.Running(name, index + 1, items.size, doneSize, totalSize)
                                    )
                                }
                            }.getValue(algorithm)
                            if (actual.equals(item.entry.hash, true)) {
                                ok += name to actual
                            } else {
                                failed += name
                            }
                        } catch (e: InterruptedIOException) {
                            throw e
                        } catch (e: Exception) {
                            errors += "$name: $e"
                        }
                    }
                }
            }
            _state.postValue(
                State.Done(ok, failed, missing, errors, parsed.malformedLineCount)
            )
        } catch (e: InterruptedIOException) {
            // Cancelled.
        } catch (e: Exception) {
            _state.postValue(State.Failed(e))
        }
    }

    override fun onCleared() {
        future.cancel(true)
    }

    private class Item(
        val entry: ChecksumFiles.Entry,
        val path: Path?,
        val size: Long,
        val missing: Boolean,
        val problem: Throwable?
    )

    sealed class State {
        object Preparing : State()

        class Running(
            val currentName: String,
            val fileIndex: Int,
            val fileCount: Int,
            val doneSize: Long,
            val totalSize: Long
        ) : State()

        class Done(
            val ok: List<Pair<String, String>>,
            val failed: List<String>,
            val missing: List<String>,
            val errors: List<String>,
            val malformedLineCount: Int
        ) : State() {
            val okCount: Int
                get() = ok.size
            val totalCount: Int
                get() = ok.size + failed.size + missing.size + errors.size
        }

        class Failed(val throwable: Throwable) : State()
    }
}
