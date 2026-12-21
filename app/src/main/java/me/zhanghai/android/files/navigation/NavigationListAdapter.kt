/*
 * Copyright (c) 2018 Hai Zhang <dreaming.in.code.zh@gmail.com>
 * All Rights Reserved.
 */

package me.zhanghai.android.files.navigation

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.RippleDrawable
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import androidx.annotation.Px
import androidx.annotation.StyleRes
import androidx.core.content.res.ResourcesCompat
import androidx.core.view.updateLayoutParams
import androidx.core.view.updatePaddingRelative
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.shape.MaterialShapeDrawable
import com.google.android.material.shape.ShapeAppearanceModel
import kotlin.math.roundToInt
import me.zhanghai.android.files.R
import me.zhanghai.android.files.settings.Settings
import me.zhanghai.android.files.ui.FontHelper
import me.zhanghai.android.files.util.valueCompat
import me.zhanghai.android.files.compat.foregroundCompat
import me.zhanghai.android.files.compat.obtainStyledAttributesCompat
import me.zhanghai.android.files.compat.setTextAppearanceCompat
import me.zhanghai.android.files.compat.use
import me.zhanghai.android.files.databinding.NavigationDividerItemBinding
import me.zhanghai.android.files.databinding.NavigationItemBinding
import me.zhanghai.android.files.ui.AutoMirrorDrawable
import me.zhanghai.android.files.ui.SimpleAdapter
import me.zhanghai.android.files.util.getColorStateListByAttr
import me.zhanghai.android.files.util.layoutInflater

class NavigationListAdapter(
    private val listener: NavigationItem.Listener,
    context: Context
) : SimpleAdapter<NavigationItem?, RecyclerView.ViewHolder>() {
    @SuppressLint("PrivateResource", "RestrictedApi")
    private val viewAttributes = context.obtainStyledAttributesCompat(
        null, com.google.android.material.R.styleable.NavigationView,
        com.google.android.material.R.attr.navigationViewStyle,
        com.google.android.material.R.style.Widget_MaterialComponents_NavigationView
    ).use { a ->
        val itemShapeAppearance = a.getResourceId(
            com.google.android.material.R.styleable.NavigationView_itemShapeAppearance, 0
        )
        val itemShapeAppearanceOverlay = a.getResourceId(
            com.google.android.material.R.styleable.NavigationView_itemShapeAppearanceOverlay, 0
        )
        val itemShapeFillColor = a.getColorStateList(
            com.google.android.material.R.styleable.NavigationView_itemShapeFillColor
        )
        val itemShapeInsetStart = a.getDimensionPixelSize(
            com.google.android.material.R.styleable.NavigationView_itemShapeInsetStart, 0
        )
        val itemShapeInsetEnd = a.getDimensionPixelSize(
            com.google.android.material.R.styleable.NavigationView_itemShapeInsetEnd, 0
        )
        val itemShapeInsetTop = a.getDimensionPixelSize(
            com.google.android.material.R.styleable.NavigationView_itemShapeInsetTop, 0
        )
        val itemShapeInsetBottom = a.getDimensionPixelSize(
            com.google.android.material.R.styleable.NavigationView_itemShapeInsetBottom, 0
        )
        val itemBackground = createItemShapeDrawable(
            itemShapeAppearance, itemShapeAppearanceOverlay, itemShapeFillColor,
            itemShapeInsetStart, itemShapeInsetEnd, itemShapeInsetTop, itemShapeInsetBottom, context
        )
        val controlHighlightColor = context.getColorStateListByAttr(
            androidx.appcompat.R.attr.colorControlHighlight
        )
        val itemForegroundMaskFillColor = ColorStateList.valueOf(Color.WHITE)
        val itemForegroundMask = createItemShapeDrawable(
            itemShapeAppearance, itemShapeAppearanceOverlay, itemForegroundMaskFillColor,
            itemShapeInsetStart, itemShapeInsetEnd, itemShapeInsetTop, itemShapeInsetBottom, context
        )
        val itemForeground = RippleDrawable(controlHighlightColor, null, itemForegroundMask)
        context.obtainStyledAttributesCompat(
            null, R.styleable.NavigationViewExtra,
            com.google.android.material.R.attr.navigationViewStyle, 0
        ).use { a2 ->
            ViewAttributes(
                a.getDimensionPixelSize(
                    com.google.android.material.R.styleable.NavigationView_itemHorizontalPadding, 0
                ),
                a.getDimensionPixelSize(
                    com.google.android.material.R.styleable.NavigationView_itemVerticalPadding, 0
                ),
                itemBackground,
                itemForeground,
                a.getDimensionPixelSize(
                    com.google.android.material.R.styleable.NavigationView_itemIconSize, 0
                ),
                a.getColorStateList(
                    com.google.android.material.R.styleable.NavigationView_itemIconTint
                ),
                a.getDimensionPixelSize(
                    com.google.android.material.R.styleable.NavigationView_itemIconPadding, 0
                ),
                a.getResourceId(
                    com.google.android.material.R.styleable.NavigationView_itemTextAppearance,
                    ResourcesCompat.ID_NULL
                ),
                a.getColorStateList(
                    com.google.android.material.R.styleable.NavigationView_itemTextColor
                ),
                a2.getResourceId(
                    R.styleable.NavigationViewExtra_itemSubtitleTextAppearance,
                    ResourcesCompat.ID_NULL
                ),
                a2.getColorStateList(R.styleable.NavigationViewExtra_itemSubtitleTextColor),
                a2.getDimension(R.styleable.NavigationViewExtra_itemSubtitleTextSize, 0f),
                a.getDimensionPixelSize(
                    com.google.android.material.R.styleable.NavigationView_dividerInsetStart, 0
                ),
                a.getDimensionPixelSize(
                    com.google.android.material.R.styleable.NavigationView_dividerInsetEnd, 0
                ),
                a2.getDimensionPixelSize(R.styleable.NavigationViewExtra_dividerVerticalPadding, 0)
            )
        }
    }

    // @see com.google.android.material.navigation.NavigationView#createDefaultItemBackground
    private fun createItemShapeDrawable(
        @StyleRes shapeAppearance: Int,
        @StyleRes shapeAppearanceOverlay: Int,
        fillColor: ColorStateList?,
        @Px insetStart: Int,
        @Px insetEnd: Int,
        @Px insetTop: Int,
        @Px insetBottom: Int,
        context: Context
    ): Drawable {
        val shapeAppearanceModel =
            ShapeAppearanceModel.builder(context, shapeAppearance, shapeAppearanceOverlay).build()
        val materialShapeDrawable = MaterialShapeDrawable(shapeAppearanceModel)
            .apply { this.fillColor = fillColor }
        return AutoMirrorDrawable(
            InsetDrawable(materialShapeDrawable, insetStart, insetTop, insetEnd, insetBottom)
        )
    }

    /** Set by the fragment; closes an open row when a tap lands on it, resets rows when bound. */
    var swipeHelper: DrawerSwipeHelper? = null

    fun itemAt(position: Int): NavigationItem? = list.getOrNull(position)

    fun notifyCheckedChanged() {
        notifyItemRangeChanged(0, itemCount, PAYLOAD_CHECKED_CHANGED)
    }

    override val hasStableIds: Boolean
        get() = true

    override fun getItemId(position: Int): Long =
        getItem(position)?.id ?: list.subList(0, position).count { it == null }.toLong()

    override fun getItemViewType(position: Int): Int {
        val item = getItem(position)
        val viewType = if (item != null && !item.isSeparator) ViewType.ITEM else ViewType.DIVIDER
        return viewType.ordinal
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        return when (ViewType.entries[viewType]) {
            ViewType.ITEM ->
                ItemHolder(
                    NavigationItemBinding.inflate(parent.context.layoutInflater, parent, false)
                ).apply {
                    binding.itemLayout.updatePaddingRelative(
                        viewAttributes.itemHorizontalPadding,
                        viewAttributes.itemVerticalPadding,
                        viewAttributes.itemHorizontalPadding,
                        viewAttributes.itemVerticalPadding
                    )
                    binding.itemLayout.background =
                        viewAttributes.itemBackground?.constantState?.newDrawable()
                    binding.itemLayout.foregroundCompat =
                        viewAttributes.itemForeground?.constantState?.newDrawable()
                    binding.iconImage.updateLayoutParams {
                        width = viewAttributes.itemIconSize
                        height = viewAttributes.itemIconSize
                    }
                    binding.iconImage.imageTintList = viewAttributes.itemIconTint
                    binding.textLayout.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                        marginStart = viewAttributes.itemIconPadding
                    }
                    if (viewAttributes.itemTextAppearance != ResourcesCompat.ID_NULL) {
                        binding.titleText.setTextAppearanceCompat(viewAttributes.itemTextAppearance)
                    }
                    binding.titleText.setTextColor(viewAttributes.itemTextColor)
                    if (viewAttributes.itemSubtitleTextAppearance != ResourcesCompat.ID_NULL) {
                        binding.subtitleText.setTextAppearanceCompat(
                            viewAttributes.itemSubtitleTextAppearance
                        )
                    }
                    binding.subtitleText.setTextSize(
                        TypedValue.COMPLEX_UNIT_PX, viewAttributes.itemSubtitleTextSize
                    )
                    binding.subtitleText.setTextColor(viewAttributes.itemSubtitleTextColor)
                    // The text appearances above replace the font.
                    FontHelper.apply(binding.titleText)
                    FontHelper.apply(binding.subtitleText)
                }
            ViewType.DIVIDER ->
                DividerHolder(
                    NavigationDividerItemBinding.inflate(
                        parent.context.layoutInflater, parent, false
                    )
                ).apply {
                    binding.root.updatePaddingRelative(
                        viewAttributes.dividerInsetStart,
                        viewAttributes.dividerVerticalPadding,
                        viewAttributes.dividerInsetEnd,
                        viewAttributes.dividerVerticalPadding
                    )
                }
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        throw UnsupportedOperationException()
    }

    override fun onBindViewHolder(
        holder: RecyclerView.ViewHolder,
        position: Int,
        payloads: List<Any>
    ) {
        when (ViewType.entries[getItemViewType(position)]) {
            ViewType.ITEM -> {
                val item = getItem(position)!!
                val binding = (holder as ItemHolder).binding
                binding.itemLayout.isChecked = item.isChecked(listener)
                // Percent of the 14sp body text, so that the caption's default is below 100%.
                val captionPercent = Settings.DRAWER_CAPTION_TEXT_SIZE.valueCompat.toIntOrNull() ?: 70
                binding.subtitleText.setTextSize(
                    TypedValue.COMPLEX_UNIT_SP, BODY_TEXT_SIZE_SP * captionPercent / 100f
                )
                // Also when the highlight moves, which changes the ring's colour.
                bindUsageRing(binding, item)
                if (payloads.isNotEmpty()) {
                    return
                }
                val itemHolder = holder as ItemHolder
                binding.itemLayout.setOnClickListener {
                    // A tap on an open row only closes it.
                    if (swipeHelper?.closeIfOpen() != true) item.onClick(listener)
                }
                // A long press starts dragging the row (DrawerReorderCallback), so no listener here.
                binding.itemLayout.setOnLongClickListener(null)
                binding.itemLayout.isLongClickable = false
                bindActions(itemHolder, item)
                binding.iconImage.imageTintList =
                    if (item.isIconTinted) viewAttributes.itemIconTint else null
                binding.iconImage.setImageDrawable(item.getIcon(binding.iconImage.context))
                binding.titleText.text = item.getTitle(binding.titleText.context)
                binding.subtitleText.text = item.getSubtitle(binding.subtitleText.context)
            }
            ViewType.DIVIDER -> {}
        }
    }

    fun notifyUsageChanged() {
        notifyItemRangeChanged(0, itemCount, PAYLOAD_USAGE_CHANGED)
    }

    /**
     * The ring after a storage (owner request 2026-12-21): the space used, in the text colour until
     * it reaches the warning threshold, then in the warning and the critical colour.
     */
    private fun bindUsageRing(binding: NavigationItemBinding, item: NavigationItem) {
        val fraction = if (Settings.DRAWER_USAGE_RING.valueCompat) item.getUsageFraction() else null
        if (fraction == null) {
            binding.usageRing.visibility = View.GONE
            return
        }
        val percent = (fraction * 100).roundToInt()
        val warning = Settings.DRAWER_USAGE_WARNING_PERCENT.valueCompat.toIntOrNull() ?: 75
        val critical = Settings.DRAWER_USAGE_CRITICAL_PERCENT.valueCompat.toIntOrNull() ?: 85
        // The highlighted row takes the primary text colour whatever the level: the warning
        // colours are barely readable on the highlight.
        val checked = item.isChecked(listener)
        val states = if (checked) CHECKED_STATE else UNCHECKED_STATE
        val textColor = viewAttributes.itemTextColor?.getColorForState(states, binding.titleText.currentTextColor)
            ?: binding.titleText.currentTextColor
        val color = if (checked) {
            textColor
        } else {
            when {
                percent >= critical -> parseColor(Settings.DRAWER_USAGE_CRITICAL_COLOR.valueCompat)
                percent >= warning -> parseColor(Settings.DRAWER_USAGE_WARNING_COLOR.valueCompat)
                else -> null
            } ?: textColor
        }
        binding.usageRing.setUsage(fraction, color)
        binding.usageRing.visibility = View.VISIBLE
    }

    private fun parseColor(hex: String): Int? =
        try {
            Color.parseColor(hex)
        } catch (e: IllegalArgumentException) {
            null
        }

    private fun bindActions(holder: ItemHolder, item: NavigationItem) {
        val binding = holder.binding
        val density = binding.root.resources.displayMetrics.density
        holder.isSwipeable = item.isSwipeable
        binding.removeButton.visibility = if (item.canRemove) View.VISIBLE else View.GONE
        binding.setupButton.visibility = if (item.hasSetup) View.VISIBLE else View.GONE
        binding.amendButton.visibility = View.VISIBLE
        val buttons = listOf(binding.removeButton, binding.amendButton, binding.setupButton)
            .count { it.visibility == View.VISIBLE }
        holder.revealWidth = if (item.isSwipeable) {
            (buttons * BUTTON_WIDTH_DP * density).toInt() +
                binding.root.resources.getDimensionPixelSize(R.dimen.drawer_actions_start_padding)
        } else {
            0
        }
        binding.removeButton.setOnClickListener {
            swipeHelper?.close(true)
            item.onRemove(listener)
        }
        binding.amendButton.setOnClickListener {
            swipeHelper?.close(true)
            item.onAmend(listener)
        }
        binding.setupButton.setOnClickListener {
            swipeHelper?.close(true)
            item.onSetup(listener)
        }
        swipeHelper?.reset(holder)
        // The same three actions for TalkBack, which has no swipe to the side.
        holder.accessibilityActionIds.forEach {
            androidx.core.view.ViewCompat.removeAccessibilityAction(binding.itemLayout, it)
        }
        holder.accessibilityActionIds.clear()
        if (item.isSwipeable) {
            val context = binding.root.context
            fun add(label: Int, action: () -> Unit) {
                holder.accessibilityActionIds += androidx.core.view.ViewCompat.addAccessibilityAction(
                    binding.itemLayout, context.getString(label)
                ) { _, _ -> action(); true }
            }
            if (item.canRemove) add(R.string.drawer_action_remove) { item.onRemove(listener) }
            add(R.string.drawer_action_amend) { item.onAmend(listener) }
            if (item.hasSetup) add(R.string.drawer_action_setup) { item.onSetup(listener) }
        }
    }

    companion object {
        private const val BUTTON_WIDTH_DP = 48f
        private val PAYLOAD_CHECKED_CHANGED = Any()
        private val PAYLOAD_USAGE_CHANGED = Any()
        private val CHECKED_STATE = intArrayOf(android.R.attr.state_enabled, android.R.attr.state_checked)
        private val UNCHECKED_STATE = intArrayOf(android.R.attr.state_enabled)

        private const val BODY_TEXT_SIZE_SP = 14f
    }

    private class ViewAttributes(
        @Px val itemHorizontalPadding: Int,
        @Px val itemVerticalPadding: Int,
        val itemBackground: Drawable?,
        val itemForeground: Drawable?,
        @Px val itemIconSize: Int,
        val itemIconTint: ColorStateList?,
        @Px val itemIconPadding: Int,
        @StyleRes val itemTextAppearance: Int,
        val itemTextColor: ColorStateList?,
        @StyleRes val itemSubtitleTextAppearance: Int,
        val itemSubtitleTextColor: ColorStateList?,
        @Px val itemSubtitleTextSize: Float,
        @Px val dividerInsetStart: Int,
        @Px val dividerInsetEnd: Int,
        @Px val dividerVerticalPadding: Int
    )

    private enum class ViewType {
        ITEM,
        DIVIDER
    }

    class ItemHolder(val binding: NavigationItemBinding) : RecyclerView.ViewHolder(binding.root) {
        var isSwipeable = false
        /** Width of the visible action buttons, how far the row slides when opened. */
        var revealWidth = 0
        val accessibilityActionIds = mutableListOf<Int>()
    }

    private class DividerHolder(
        val binding: NavigationDividerItemBinding
    ) : RecyclerView.ViewHolder(binding.root)
}
