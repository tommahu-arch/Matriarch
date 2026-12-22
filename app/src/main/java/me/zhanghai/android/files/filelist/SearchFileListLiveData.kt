/*
 * Copyright (c) 2019 Hai Zhang <dreaming.in.code.zh@gmail.com>
 * All Rights Reserved.
 */

package me.zhanghai.android.files.filelist

import android.os.AsyncTask
import java8.nio.file.Path
import me.zhanghai.android.files.file.FileItem
import me.zhanghai.android.files.file.loadFileItem
import me.zhanghai.android.files.provider.common.newDirectoryStream
import me.zhanghai.android.files.provider.common.search
import me.zhanghai.android.files.util.CloseableLiveData
import me.zhanghai.android.files.util.Failure
import me.zhanghai.android.files.util.Loading
import me.zhanghai.android.files.util.Stateful
import me.zhanghai.android.files.util.Success
import me.zhanghai.android.files.util.valueCompat
import java.io.IOException
import java.util.concurrent.ExecutorService
import java.util.concurrent.Future

class SearchFileListLiveData(
    private val path: Path,
    private val criteria: SearchCriteria
) : CloseableLiveData<Stateful<List<FileItem>>>() {
    private var future: Future<Unit>? = null

    init {
        loadValue()
    }

    fun loadValue() {
        future?.cancel(true)
        value = Loading(emptyList())
        future = (AsyncTask.THREAD_POOL_EXECUTOR as ExecutorService).submit<Unit> {
            val fileList = mutableListOf<FileItem>()
            val matcher = criteria.matcher()
            val root = path
            // Looks at one path found: the name, the excluded folders, then what kind it is.
            fun accept(found: Path, into: MutableList<FileItem>) {
                val name = found.fileName?.toString() ?: return
                if (!matcher.includes(name) || matcher.isExcluded(root, found)) {
                    return
                }
                val fileItem = try {
                    found.loadFileItem()
                } catch (e: IOException) {
                    e.printStackTrace()
                    // TODO: Support file without information.
                    return
                }
                if (matcher.acceptsObject(fileItem.attributes.isDirectory)) {
                    into.add(fileItem)
                }
            }
            try {
                if (criteria.recursive) {
                    path.search(matcher.providerQuery, INTERVAL_MILLIS) { paths: List<Path> ->
                        for (found in paths) {
                            accept(found, fileList)
                        }
                        postValue(Loading(fileList.toList()))
                    }
                } else {
                    path.newDirectoryStream().use { stream ->
                        for (found in stream) {
                            if (Thread.interrupted()) {
                                throw java.io.InterruptedIOException()
                            }
                            accept(found, fileList)
                        }
                    }
                }
                postValue(Success(fileList))
            } catch (e: Exception) {
                // TODO: Retrieval of previous value is racy.
                postValue(Failure(valueCompat.value, e))
            }
        }
    }

    override fun close() {
        future?.cancel(true)
    }

    companion object {
        private const val INTERVAL_MILLIS = 500L
    }
}
