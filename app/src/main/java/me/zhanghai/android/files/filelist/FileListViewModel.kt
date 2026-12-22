/*
 * Copyright (c) 2018 Hai Zhang <dreaming.in.code.zh@gmail.com>
 * All Rights Reserved.
 */

package me.zhanghai.android.files.filelist

import android.os.Parcelable
import androidx.lifecycle.LiveData
import androidx.lifecycle.MediatorLiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.map
import java8.nio.file.Path
import me.zhanghai.android.files.file.FileItem
import me.zhanghai.android.files.filelist.FileSortOptions.By
import me.zhanghai.android.files.filelist.FileSortOptions.Order
import me.zhanghai.android.files.provider.archive.archiveRefresh
import me.zhanghai.android.files.provider.archive.isArchivePath
import me.zhanghai.android.files.util.CloseableLiveData
import me.zhanghai.android.files.util.Stateful
import me.zhanghai.android.files.util.valueCompat
import java.io.Closeable

// TODO: Use SavedStateHandle to save state.
class FileListViewModel : ViewModel() {
    private val trailLiveData = TrailLiveData()
    val hasTrail: Boolean
        get() = trailLiveData.value != null
    val pendingState: Parcelable?
        get() = trailLiveData.valueCompat.pendingState

    fun navigateTo(lastState: Parcelable, path: Path) = trailLiveData.navigateTo(lastState, path)

    fun resetTo(path: Path) = trailLiveData.resetTo(path)

    fun navigateUp(): Boolean = trailLiveData.navigateUp()

    fun navigateBack(lastState: Parcelable): Boolean =
        trailLiveData.navigateInHistory(lastState, true)

    fun navigateForward(lastState: Parcelable): Boolean =
        trailLiveData.navigateInHistory(lastState, false)

    /** What the tab strip shows: the current path of every tab, and which tab is selected. */
    class TabsData(val paths: List<Path>, val selectedIndex: Int)

    // The trail of the selected tab is the live one; the entry for it here is kept up to date.
    private val tabTrails = mutableListOf<TrailData>()
    private var selectedTabIndex = 0

    private val _tabsLiveData = MediatorLiveData<TabsData>().apply {
        addSource(trailLiveData) { trailData ->
            if (tabTrails.isEmpty()) {
                tabTrails.add(trailData)
            } else {
                tabTrails[selectedTabIndex] = trailData
            }
            value = TabsData(tabTrails.map { it.currentPath }, selectedTabIndex)
        }
    }
    val tabsLiveData: LiveData<TabsData>
        get() = _tabsLiveData

    fun selectTab(index: Int, lastState: Parcelable?) {
        if (index == selectedTabIndex || index !in tabTrails.indices) {
            return
        }
        tabTrails[selectedTabIndex].saveState(lastState)
        selectedTabIndex = index
        trailLiveData.set(tabTrails[index])
    }

    fun addTab(path: Path, lastState: Parcelable?) {
        tabTrails[selectedTabIndex].saveState(lastState)
        tabTrails.add(TrailData.of(path))
        selectedTabIndex = tabTrails.lastIndex
        trailLiveData.set(tabTrails[selectedTabIndex])
    }

    fun closeCurrentTab() = closeTab(selectedTabIndex)

    fun closeTab(index: Int) {
        if (tabTrails.size <= 1 || index !in tabTrails.indices) {
            return
        }
        tabTrails.removeAt(index)
        when {
            index == selectedTabIndex -> {
                selectedTabIndex = index.coerceAtMost(tabTrails.lastIndex)
                trailLiveData.set(tabTrails[selectedTabIndex])
            }
            index < selectedTabIndex -> {
                selectedTabIndex--
                _tabsLiveData.value = TabsData(tabTrails.map { it.currentPath }, selectedTabIndex)
            }
            else -> _tabsLiveData.value =
                TabsData(tabTrails.map { it.currentPath }, selectedTabIndex)
        }
    }

    fun saveScrollState(lastState: Parcelable?) {
        tabTrails.getOrNull(selectedTabIndex)?.saveState(lastState)
    }

    /** Exchanges all tabs with the other pane's, so that the panes trade places. */
    fun swapTabsWith(other: FileListViewModel) {
        val trails = tabTrails.toList()
        val index = selectedTabIndex
        tabTrails.clear()
        tabTrails.addAll(other.tabTrails)
        selectedTabIndex = other.selectedTabIndex
        other.tabTrails.clear()
        other.tabTrails.addAll(trails)
        other.selectedTabIndex = index
        trailLiveData.set(tabTrails[selectedTabIndex])
        other.trailLiveData.set(other.tabTrails[other.selectedTabIndex])
    }

    fun closeOtherTabs(index: Int) {
        if (tabTrails.size <= 1 || index !in tabTrails.indices) {
            return
        }
        val keep = tabTrails[index]
        val changesSelection = index != selectedTabIndex
        tabTrails.clear()
        tabTrails.add(keep)
        selectedTabIndex = 0
        if (changesSelection) {
            trailLiveData.set(keep)
        } else {
            _tabsLiveData.value = TabsData(tabTrails.map { it.currentPath }, 0)
        }
    }

    /** Only meaningful for the first pane: whether the drawer works on the second pane. */
    val secondaryPaneActiveLiveData = MutableLiveData(false)
    var isSecondaryPaneActive: Boolean
        get() = secondaryPaneActiveLiveData.valueCompat
        set(value) {
            // Setting it again lets the drawer refresh what it shows as checked.
            secondaryPaneActiveLiveData.value = value
        }

    val currentPathLiveData = trailLiveData.map { it.currentPath }
    val currentPath: Path
        get() = currentPathLiveData.valueCompat

    private val _searchStateLiveData = MutableLiveData(SearchState(false, null))
    val searchStateLiveData: LiveData<SearchState> = _searchStateLiveData
    val searchState: SearchState
        get() = _searchStateLiveData.valueCompat

    fun search(criteria: SearchCriteria) {
        isSearchViewExpanded = true
        _searchStateLiveData.value = SearchState(true, criteria)
    }

    fun stopSearching() {
        isSearchViewExpanded = false
        val searchState = _searchStateLiveData.valueCompat
        if (!searchState.isSearching) {
            return
        }
        _searchStateLiveData.value = SearchState(false, null)
    }

    private val _fileListLiveData =
        FileListSwitchMapLiveData(currentPathLiveData, _searchStateLiveData)
    val fileListLiveData: LiveData<Stateful<List<FileItem>>>
        get() = _fileListLiveData
    val fileListStateful: Stateful<List<FileItem>>
        get() = _fileListLiveData.valueCompat

    fun reload() {
        val path = currentPath
        if (path.isArchivePath) {
            path.archiveRefresh()
        }
        _fileListLiveData.reload()
    }

    val searchViewExpandedLiveData = MutableLiveData(false)
    var isSearchViewExpanded: Boolean
        get() = searchViewExpandedLiveData.valueCompat
        set(value) {
            if (searchViewExpandedLiveData.valueCompat == value) {
                return
            }
            searchViewExpandedLiveData.value = value
        }

    val breadcrumbLiveData: LiveData<BreadcrumbData> = BreadcrumbLiveData(trailLiveData)
    val canNavigateUpBreadcrumb: Boolean
        get() = breadcrumbLiveData.valueCompat.selectedIndex > 0

    private val _viewTypeLiveData = FileViewTypeLiveData(currentPathLiveData)
    val viewTypeLiveData: LiveData<FileViewType> = _viewTypeLiveData
    var viewType: FileViewType
        get() = _viewTypeLiveData.valueCompat
        set(value) {
            _viewTypeLiveData.putValue(value)
        }

    private val _sortOptionsLiveData = FileSortOptionsLiveData(currentPathLiveData, trailLiveData)
    val sortOptionsLiveData: LiveData<FileSortOptions> = _sortOptionsLiveData
    val sortOptions: FileSortOptions
        get() = _sortOptionsLiveData.valueCompat

    fun setSortBy(by: By) = _sortOptionsLiveData.putBy(by)

    fun setSortOrder(order: Order) = _sortOptionsLiveData.putOrder(order)

    fun setSortByAndOrder(by: By, order: Order) = _sortOptionsLiveData.putByAndOrder(by, order)

    fun setSortDirectoriesFirst(isDirectoriesFirst: Boolean) =
        _sortOptionsLiveData.putIsDirectoriesFirst(isDirectoriesFirst)

    private val _sortScopeLiveData = MutableLiveData(SortScope.TAB)
    val sortScopeLiveData: LiveData<SortScope> = _sortScopeLiveData
    val sortScope: SortScope
        get() = _sortScopeLiveData.valueCompat

    /**
     * Chooses where the next sort changes go. What is shown now is carried over: to every folder,
     * to this folder as an exception that is remembered, or to this tab until it is closed.
     */
    fun selectSortScope(scope: SortScope) {
        if (scope == sortScope) {
            return
        }
        when (scope) {
            SortScope.ALL -> {
                _sortOptionsLiveData.applyToAllFolders()
                _viewSortPathSpecificLiveData.putValue(false)
            }
            SortScope.FOLDER -> {
                _sortOptionsLiveData.startFolderException()
                _viewSortPathSpecificLiveData.putValue(true)
            }
            SortScope.TAB -> _sortOptionsLiveData.startTabOverride()
        }
        _sortOptionsLiveData.scope = scope
        _sortScopeLiveData.value = scope
    }

    private val _viewSortPathSpecificLiveData =
        FileViewSortPathSpecificLiveData(currentPathLiveData)
    val viewSortPathSpecificLiveData: LiveData<Boolean>
        get() = _viewSortPathSpecificLiveData
    var isViewSortPathSpecific: Boolean
        get() = _viewSortPathSpecificLiveData.valueCompat
        set(value) {
            _viewSortPathSpecificLiveData.putValue(value)
        }

    private val _pickOptionsLiveData = MutableLiveData<PickOptions?>()
    val pickOptionsLiveData: LiveData<PickOptions?>
        get() = _pickOptionsLiveData
    var pickOptions: PickOptions?
        get() = _pickOptionsLiveData.value
        set(value) {
            _pickOptionsLiveData.value = value
        }

    var isCreateFileNameEditInitialized: Boolean = false

    private val _selectedFilesLiveData = MutableLiveData(fileItemSetOf())
    val selectedFilesLiveData: LiveData<FileItemSet>
        get() = _selectedFilesLiveData
    val selectedFiles: FileItemSet
        get() = _selectedFilesLiveData.valueCompat

    fun selectFile(file: FileItem, selected: Boolean) {
        selectFiles(fileItemSetOf(file), selected)
    }

    fun selectFiles(files: FileItemSet, selected: Boolean) {
        val selectedFiles = _selectedFilesLiveData.valueCompat
        if (selectedFiles === files) {
            if (!selected && selectedFiles.isNotEmpty()) {
                selectedFiles.clear()
                _selectedFilesLiveData.value = selectedFiles
            }
            return
        }
        var changed = false
        for (file in files) {
            changed = changed or if (selected) {
                selectedFiles.add(file)
            } else {
                selectedFiles.remove(file)
            }
        }
        if (changed) {
            _selectedFilesLiveData.value = selectedFiles
        }
    }

    fun replaceSelectedFiles(files: FileItemSet) {
        val selectedFiles = _selectedFilesLiveData.valueCompat
        if (selectedFiles == files) {
            return
        }
        selectedFiles.clear()
        selectedFiles.addAll(files)
        _selectedFilesLiveData.value = selectedFiles
    }

    fun clearSelectedFiles() {
        val selectedFiles = _selectedFilesLiveData.valueCompat
        if (selectedFiles.isEmpty()) {
            return
        }
        selectedFiles.clear()
        _selectedFilesLiveData.value = selectedFiles
    }

    val pasteStateLiveData: LiveData<PasteState> = _pasteStateLiveData
    val pasteState: PasteState
        get() = _pasteStateLiveData.valueCompat

    fun addToPasteState(copy: Boolean, files: FileItemSet) {
        val pasteState = _pasteStateLiveData.valueCompat
        var changed = false
        if (pasteState.copy != copy) {
            changed = pasteState.files.isNotEmpty()
            pasteState.files.clear()
            pasteState.copy = copy
        }
        changed = changed or pasteState.files.addAll(files)
        if (changed) {
            _pasteStateLiveData.value = pasteState
        }
    }

    fun clearPasteState() {
        val pasteState = _pasteStateLiveData.valueCompat
        if (pasteState.files.isEmpty()) {
            return
        }
        pasteState.files.clear()
        _pasteStateLiveData.value = pasteState
    }

    private val _isRequestingStorageAccessLiveData = MutableLiveData(false)
    var isStorageAccessRequested: Boolean
        get() = _isRequestingStorageAccessLiveData.valueCompat
        set(value) {
            _isRequestingStorageAccessLiveData.value = value
        }

    private val _isRequestingNotificationPermissionLiveData = MutableLiveData(false)
    var isNotificationPermissionRequested: Boolean
        get() = _isRequestingNotificationPermissionLiveData.valueCompat
        set(value) {
            _isRequestingNotificationPermissionLiveData.value = value
        }

    override fun onCleared() {
        _fileListLiveData.close()
    }

    companion object {
        private val _pasteStateLiveData = MutableLiveData(PasteState())
    }

    private class FileListSwitchMapLiveData(
        private val pathLiveData: LiveData<Path>,
        private val searchStateLiveData: LiveData<SearchState>
    ) : MediatorLiveData<Stateful<List<FileItem>>>(), Closeable {
        private var liveData: CloseableLiveData<Stateful<List<FileItem>>>? = null

        init {
            addSource(pathLiveData) { updateSource() }
            addSource(searchStateLiveData) { updateSource() }
        }

        private fun updateSource() {
            liveData?.let {
                removeSource(it)
                it.close()
            }
            val path = pathLiveData.valueCompat
            val searchState = searchStateLiveData.valueCompat
            val liveData = if (searchState.isSearching) {
                SearchFileListLiveData(path, searchState.criteria!!)
            } else {
                FileListLiveData(path)
            }
            this.liveData = liveData
            addSource(liveData) { value = it }
        }

        fun reload() {
            when (val liveData = liveData) {
                is FileListLiveData -> liveData.loadValue()
                is SearchFileListLiveData -> liveData.loadValue()
            }
        }

        override fun close() {
            liveData?.let {
                removeSource(it)
                it.close()
                this.liveData = null
            }
        }
    }
}
