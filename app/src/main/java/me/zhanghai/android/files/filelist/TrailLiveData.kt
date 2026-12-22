/*
 * Copyright (c) 2018 Hai Zhang <dreaming.in.code.zh@gmail.com>
 * All Rights Reserved.
 */

package me.zhanghai.android.files.filelist

import android.os.Parcelable
import androidx.lifecycle.LiveData
import java8.nio.file.Path

class TrailLiveData : LiveData<TrailData>() {
    fun navigateTo(lastState: Parcelable, path: Path) {
        val oldTrailData = value
        if (oldTrailData == null) {
            resetTo(path)
            return
        }
        value = oldTrailData.navigateTo(lastState, path)
    }

    /** Goes back or forward in the tab's history; [back] false means forward. */
    fun navigateInHistory(lastState: Parcelable, back: Boolean): Boolean {
        val oldTrailData = value ?: return false
        val history = oldTrailData.history
        val path = (if (back) history.back() else history.forward()) ?: return false
        history.replaying = true
        try {
            value = oldTrailData.navigateTo(lastState, path)
        } finally {
            history.replaying = false
        }
        return true
    }

    fun resetTo(path: Path) {
        value = TrailData.of(path)
    }

    fun navigateUp(): Boolean {
        val oldTrailData = value ?: return false
        val trailData = oldTrailData.navigateUp() ?: return false
        value = trailData
        return true
    }

    fun set(trailData: TrailData) {
        value = trailData
    }

    fun reload() {
        value = value
    }
}
