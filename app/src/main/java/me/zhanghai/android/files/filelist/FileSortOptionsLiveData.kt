/*
 * Copyright (c) 2018 Hai Zhang <dreaming.in.code.zh@gmail.com>
 * All Rights Reserved.
 */

package me.zhanghai.android.files.filelist

import androidx.lifecycle.LiveData
import androidx.lifecycle.MediatorLiveData
import java8.nio.file.Path
import me.zhanghai.android.files.filelist.FileSortOptions.By
import me.zhanghai.android.files.filelist.FileSortOptions.Order
import me.zhanghai.android.files.settings.PathSettings
import me.zhanghai.android.files.settings.SettingLiveData
import me.zhanghai.android.files.settings.Settings
import me.zhanghai.android.files.util.valueCompat

/** Where a change of the sort options goes: every folder, the current folder only, or this tab only. */
enum class SortScope { ALL, FOLDER, TAB }

class FileSortOptionsLiveData(
    pathLiveData: LiveData<Path>,
    trailLiveData: LiveData<TrailData>
) : MediatorLiveData<FileSortOptions>() {
    private lateinit var pathSortOptionsLiveData: SettingLiveData<FileSortOptions?>

    private var tabOverride: TrailData.SortOverride? = null

    /** Set by the view model; decides where the next change is stored. */
    var scope = SortScope.TAB

    private fun loadValue() {
        if (!this::pathSortOptionsLiveData.isInitialized) {
            // Not yet initialized.
            return
        }
        val value = tabOverride?.options
            ?: pathSortOptionsLiveData.value
            ?: Settings.FILE_LIST_SORT_OPTIONS.valueCompat
        if (this.value != value) {
            this.value = value
        }
    }

    fun putBy(by: By) {
        putValue(valueCompat.copy(by = by))
    }

    fun putOrder(order: Order) {
        putValue(valueCompat.copy(order = order))
    }

    fun putByAndOrder(by: By, order: Order) {
        putValue(valueCompat.copy(by = by, order = order))
    }

    fun putIsDirectoriesFirst(isDirectoriesFirst: Boolean) {
        putValue(valueCompat.copy(isDirectoriesFirst = isDirectoriesFirst))
    }

    private fun putValue(value: FileSortOptions) {
        when (scope) {
            SortScope.TAB -> {
                tabOverride?.options = value
                loadValue()
            }
            SortScope.FOLDER -> {
                tabOverride?.options = null
                pathSortOptionsLiveData.putValue(value)
                loadValue()
            }
            SortScope.ALL -> {
                tabOverride?.options = null
                // The folder's own exception would hide the change.
                if (pathSortOptionsLiveData.value != null) {
                    pathSortOptionsLiveData.putValue(null)
                }
                Settings.FILE_LIST_SORT_OPTIONS.putValue(value)
                loadValue()
            }
        }
    }

    /** What the current view shows, to carry over when the scope changes. */
    val effective: FileSortOptions
        get() = valueCompat

    /** Starts keeping this tab's sort options of its own, from what is shown now. */
    fun startTabOverride() {
        tabOverride?.options = effective
        loadValue()
    }

    /** Gives the current folder its own sort options, from what is shown now. */
    fun startFolderException() {
        val current = effective
        tabOverride?.options = null
        pathSortOptionsLiveData.putValue(current)
        loadValue()
    }

    /** Makes what is shown now the sort options of every folder. */
    fun applyToAllFolders() {
        val current = effective
        tabOverride?.options = null
        if (pathSortOptionsLiveData.value != null) {
            pathSortOptionsLiveData.putValue(null)
        }
        Settings.FILE_LIST_SORT_OPTIONS.putValue(current)
        loadValue()
    }

    init {
        addSource(Settings.FILE_LIST_SORT_OPTIONS) { loadValue() }
        addSource(trailLiveData) {
            tabOverride = it.sortOverride
            loadValue()
        }
        addSource(pathLiveData) { path: Path ->
            if (this::pathSortOptionsLiveData.isInitialized) {
                removeSource(pathSortOptionsLiveData)
            }
            pathSortOptionsLiveData = PathSettings.getFileListSortOptions(path)
            addSource(pathSortOptionsLiveData) { loadValue() }
        }
    }
}
