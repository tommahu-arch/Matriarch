package me.zhanghai.android.files.navigation

import androidx.lifecycle.MediatorLiveData
import me.zhanghai.android.files.provider.root.LibSuFileServiceLauncher
import me.zhanghai.android.files.provider.root.RootStrategy
import me.zhanghai.android.files.provider.root.ShizukuFileServiceLauncher
import me.zhanghai.android.files.settings.Settings
import me.zhanghai.android.files.util.valueCompat
import rikka.shizuku.Shizuku

/** Whether root or Shizuku can be used, which may change while Shizuku starts or stops. */
object RootAvailableLiveData : MediatorLiveData<Boolean>() {
    // Checking runs a process, and su doesn't come or go while the app is running.
    private val isSuAvailable by lazy { LibSuFileServiceLauncher.isSuAvailable() }

    init {
        loadValue()
        addSource(Settings.ROOT_STRATEGY) { loadValue() }
        // These are called on the main thread.
        Shizuku.addBinderReceivedListenerSticky { loadValue() }
        Shizuku.addBinderDeadListener { loadValue() }
    }

    private fun loadValue() {
        val isAvailable = Settings.ROOT_STRATEGY.valueCompat != RootStrategy.NEVER
            && (isSuAvailable || ShizukuFileServiceLauncher.isAvailable())
        if (value != isAvailable) {
            value = isAvailable
        }
    }
}
