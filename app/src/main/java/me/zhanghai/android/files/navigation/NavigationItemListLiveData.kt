/*
 * Copyright (c) 2018 Hai Zhang <dreaming.in.code.zh@gmail.com>
 * All Rights Reserved.
 */

package me.zhanghai.android.files.navigation

import androidx.lifecycle.MediatorLiveData
import me.zhanghai.android.files.dependencies.DependencyCheck
import me.zhanghai.android.files.settings.Settings
import me.zhanghai.android.files.storage.StorageSpace
import me.zhanghai.android.files.storage.StorageVolumeListLiveData

object NavigationItemListLiveData : MediatorLiveData<List<NavigationItem?>>() {
    init {
        // Initialize value before we have any active observer.
        loadValue()
        addSource(Settings.STORAGES) { loadValue() }
        addSource(RootAvailableLiveData) { loadValue() }
        addSource(StorageVolumeListLiveData) { loadValue() }
        addSource(StorageSpace.updates) { loadValue() }
        addSource(Settings.BOOKMARK_DIRECTORIES) { loadValue() }
        addSource(Settings.BOOKMARK_ICONS) { loadValue() }
        addSource(Settings.STORAGE_NAMES) { loadValue() }
        addSource(Settings.VOLUME_POSITIONS) { loadValue() }
        addSource(DependencyCheck.hasWarningLiveData) { loadValue() }
    }

    private fun loadValue() {
        value = navigationItems
    }
}
