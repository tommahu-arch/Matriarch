/*
 * Copyright (c) 2026 Matriarch contributors
 * All Rights Reserved.
 */

package me.zhanghai.android.files.ui

import android.annotation.SuppressLint
import android.content.Context
import android.util.AttributeSet
import android.view.View
import android.widget.TextView
import androidx.appcompat.widget.AppCompatAutoCompleteTextView
import androidx.appcompat.widget.AppCompatButton
import androidx.appcompat.widget.AppCompatCheckBox
import androidx.appcompat.widget.AppCompatCheckedTextView
import androidx.appcompat.widget.AppCompatEditText
import androidx.appcompat.widget.AppCompatMultiAutoCompleteTextView
import androidx.appcompat.widget.AppCompatRadioButton
import androidx.appcompat.widget.AppCompatTextView
import com.google.android.material.theme.MaterialComponentsViewInflater

/**
 * Material's view inflater, which also applies the font chosen in the settings to every text view.
 * Material's text styles take their font from string resources, so a theme cannot change it.
 */
@SuppressLint("RestrictedApi")
class FontViewInflater : MaterialComponentsViewInflater() {
    override fun createTextView(context: Context, attrs: AttributeSet): AppCompatTextView =
        super.createTextView(context, attrs).also { FontHelper.apply(it) }

    override fun createButton(context: Context, attrs: AttributeSet): AppCompatButton =
        super.createButton(context, attrs).also { FontHelper.apply(it) }

    override fun createEditText(context: Context, attrs: AttributeSet): AppCompatEditText =
        super.createEditText(context, attrs).also { FontHelper.apply(it) }

    override fun createCheckBox(context: Context, attrs: AttributeSet): AppCompatCheckBox =
        super.createCheckBox(context, attrs).also { FontHelper.apply(it) }

    override fun createRadioButton(context: Context, attrs: AttributeSet): AppCompatRadioButton =
        super.createRadioButton(context, attrs).also { FontHelper.apply(it) }

    override fun createCheckedTextView(
        context: Context,
        attrs: AttributeSet
    ): AppCompatCheckedTextView =
        super.createCheckedTextView(context, attrs).also { FontHelper.apply(it) }

    override fun createAutoCompleteTextView(
        context: Context,
        attrs: AttributeSet?
    ): AppCompatAutoCompleteTextView =
        super.createAutoCompleteTextView(context, attrs).also { FontHelper.apply(it) }

    override fun createMultiAutoCompleteTextView(
        context: Context,
        attrs: AttributeSet
    ): AppCompatMultiAutoCompleteTextView =
        super.createMultiAutoCompleteTextView(context, attrs).also { FontHelper.apply(it) }

    // Custom and framework classes that have no createXxx method above.
    override fun createView(context: Context, name: String, attrs: AttributeSet): View? {
        val view = if (name == "androidx.appcompat.widget.Toolbar") {
            FontToolbar(context, attrs)
        } else {
            super.createView(context, name, attrs)
        }
        (view as? TextView)?.let { FontHelper.apply(it) }
        return view
    }
}
