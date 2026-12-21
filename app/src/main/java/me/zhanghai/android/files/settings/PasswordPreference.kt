/*
 * Copyright (c) 2019 Hai Zhang <dreaming.in.code.zh@gmail.com>
 * All Rights Reserved.
 */

package me.zhanghai.android.files.settings

import android.content.Context
import android.text.method.PasswordTransformationMethod
import android.util.AttributeSet
import androidx.annotation.AttrRes
import androidx.annotation.StyleRes
import me.zhanghai.android.files.security.MasterKey
import me.zhanghai.android.files.security.SecretBox
import androidx.preference.EditTextPreference

class PasswordPreference : EditTextPreference {
    constructor(context: Context) : super(context)

    constructor(context: Context, attrs: AttributeSet?) : super(context, attrs)

    constructor(context: Context, attrs: AttributeSet?, @AttrRes defStyleAttr: Int) : super(
        context, attrs, defStyleAttr
    )

    constructor(
        context: Context,
        attrs: AttributeSet?,
        @AttrRes defStyleAttr: Int,
        @StyleRes defStyleRes: Int
    ) : super(context, attrs, defStyleAttr, defStyleRes)

    // The password is kept encrypted with the Keystore key; the value shown and edited is plain.
    override fun persistString(value: String?): Boolean =
        if (MasterKey.isLocked) false else super.persistString(if (value.isNullOrEmpty()) value else SecretBox.encryptString(value))

    override fun getPersistedString(defaultReturnValue: String?): String? {
        val stored = super.getPersistedString(defaultReturnValue)
        if (stored == null || !SecretBox.isEncrypted(stored)) {
            return stored
        }
        return try {
            SecretBox.decryptString(stored)
        } catch (e: Exception) {
            e.printStackTrace()
            defaultReturnValue
        }
    }

    init {
        // What android:inputType="textVisiblePassword" asked for in the layout.
        setOnBindEditTextListener {
            it.inputType = android.text.InputType.TYPE_CLASS_TEXT or
                android.text.InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
        }
        if (summaryProvider is EditTextPreference.SimpleSummaryProvider) {
            summaryProvider = SimpleSummaryProvider
        }
    }

    object SimpleSummaryProvider : SummaryProvider<EditTextPreference> {
        override fun provideSummary(preference: EditTextPreference): CharSequence? {
            val text = preference.text
            return if (!text.isNullOrEmpty()) {
                PasswordTransformationMethod.getInstance().getTransformation(text, null)
            } else {
                EditTextPreference.SimpleSummaryProvider.getInstance().provideSummary(
                    preference
                )
            }
        }
    }
}
