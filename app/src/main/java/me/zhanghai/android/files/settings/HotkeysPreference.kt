/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.settings

import android.content.Context
import android.util.AttributeSet
import androidx.preference.Preference
import me.zhanghai.android.files.hotkeys.HotkeysActivity
import me.zhanghai.android.files.util.createIntent

/** Opens the screen where keyboard shortcuts are set. */
class HotkeysPreference : Preference {
    constructor(context: Context) : super(context)

    constructor(context: Context, attrs: AttributeSet?) : super(context, attrs)

    constructor(context: Context, attrs: AttributeSet?, defStyleAttr: Int) : super(
        context, attrs, defStyleAttr
    )

    init {
        isPersistent = false
    }

    override fun onClick() {
        context.startActivity(HotkeysActivity::class.createIntent())
    }
}
