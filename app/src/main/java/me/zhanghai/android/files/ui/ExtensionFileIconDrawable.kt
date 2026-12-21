/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.ui

import android.content.Context
import android.graphics.Color
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import androidx.core.graphics.PathParser
import me.zhanghai.android.files.file.MimeTypeIcon

/**
 * The owner's file icon (a page with a folded corner) with a capsule near its bottom (always #E9F1F2), in which the
 * file's extension is written in capitals, centred. The page is coloured from [FileIconColors]: that colour in front,
 * a darker shade in the folded corner. Everything is drawn here (art/matriarch_file_icon.svg has the same shapes); the
 * outlines are one path, so that where they meet they are not painted twice. Extensions longer than
 * [MAX_LENGTH] characters do not fit and are not written, and a file without one gets the empty capsule. The drawable
 * is square (like the other list icons) and the page is centred in it.
 */
class ExtensionFileIconDrawable(
    context: Context,
    extension: String,
    type: MimeTypeIcon
) : Drawable() {
    private val label = extension.uppercase().takeIf { it.length in 1..MAX_LENGTH }
    // A missing or too long extension gets the plain page of the owner's first drawing (Matriarch_Files-1024.png): no capsule.
    private val isPlain = extension.length !in 1..MAX_LENGTH
    private val pageColor = if (isPlain) PLAIN_PAGE_COLOR else FileIconColors.colorFor(type, extension)
    private val pagePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pageColor }
    private val foldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (isPlain) PLAIN_FOLD_COLOR else darken(pageColor)
    }
    private val capsulePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = CAPSULE_COLOR }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = OUTLINE_COLOR
        style = Paint.Style.STROKE
        strokeWidth = STROKE_WIDTH
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = TEXT_COLOR
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }
    private val path = Path()
    private val matrix = Matrix()
    private val textBounds = Rect()

    override fun getIntrinsicWidth(): Int = SIZE
    override fun getIntrinsicHeight(): Int = SIZE

    override fun draw(canvas: Canvas) {
        val bounds = bounds
        val side = minOf(bounds.width(), bounds.height()).toFloat()
        val pageHeight = side * PAGE_HEIGHT_FRACTION
        val pageWidth = pageHeight * VIEWPORT_WIDTH / VIEWPORT_HEIGHT
        val left = bounds.exactCenterX() - pageWidth / 2
        val top = bounds.exactCenterY() - pageHeight / 2
        val scale = pageWidth / VIEWPORT_WIDTH
        matrix.setScale(scale, scale)
        matrix.postTranslate(left, top)
        strokePaint.strokeWidth = STROKE_WIDTH * scale
        drawShape(canvas, PAGE_PATH, pagePaint)
        if (!isPlain) {
            drawShape(canvas, CAPSULE_PATH, capsulePaint)
        }
        drawShape(canvas, FOLD_PATH, foldPaint)
        drawShape(canvas, if (isPlain) PLAIN_OUTLINE_PATH else OUTLINE_PATH, strokePaint)
        val label = label ?: return
        textPaint.textSize = REFERENCE_TEXT_SIZE
        val referenceWidth = textPaint.measureText(label)
        textPaint.getTextBounds("H", 0, 1, textBounds)
        val referenceCapHeight = textBounds.height().toFloat()
        textPaint.textSize = REFERENCE_TEXT_SIZE * minOf(
            TEXT_AREA_WIDTH * scale / referenceWidth, TEXT_MAX_CAP_HEIGHT * scale / referenceCapHeight
        )
        textPaint.getTextBounds("H", 0, 1, textBounds)
        val capHeight = textBounds.height().toFloat()
        canvas.drawText(
            label, left + TEXT_CENTER_X * scale, top + CAPSULE_CENTER_Y * scale + capHeight / 2, textPaint
        )
    }

    private fun drawShape(canvas: Canvas, shape: Path, paint: Paint) {
        path.set(shape)
        path.transform(matrix)
        canvas.drawPath(path, paint)
    }

    override fun setAlpha(alpha: Int) {
        textPaint.alpha = alpha
        capsulePaint.alpha = alpha
        pagePaint.alpha = alpha
        foldPaint.alpha = alpha
        strokePaint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        textPaint.colorFilter = colorFilter
        capsulePaint.colorFilter = colorFilter
        pagePaint.colorFilter = colorFilter
        foldPaint.colorFilter = colorFilter
        strokePaint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

    companion object {
        const val MAX_LENGTH = 5

        /** The extension of a file name, or an empty string (no dot, or only a leading one, as in ".bashrc"). */
        fun extensionOf(fileName: String): String {
            val dot = fileName.lastIndexOf('.')
            return if (dot > 0 && dot < fileName.length - 1) fileName.substring(dot + 1) else ""
        }

        // Dimensions are in the units of the vector drawable's viewport (712 x 968), see art/matriarch_file_icon.svg.
        private const val VIEWPORT_WIDTH = 712f
        private const val VIEWPORT_HEIGHT = 968f
        private val PAGE_PATH = PathParser.createPathFromPathData(
            "M85,6.75H530L705.25,180V882A78,78 0 0 1 627,961.25H85A78,78 0 0 1 6.75,882V85A78,78 0 0 1 85,6.75Z"
        )
        private val CAPSULE_PATH = PathParser.createPathFromPathData(
            "M6.75,568H550A75,127.25 0 0 1 550,822.5H6.75Z"
        )
        private val FOLD_PATH = PathParser.createPathFromPathData(
            "M527,6.75V93.5A90,90 0 0 0 617,183.5H705.25L530,6.75Z"
        )
        // Page outline, the fold's edge and the capsule's outline (open at the left, where it joins the page's border).
        private val OUTLINE_PATH = PathParser.createPathFromPathData(
            "M85,6.75H530L705.25,180V882A78,78 0 0 1 627,961.25H85A78,78 0 0 1 6.75,882V85A78,78 0 0 1 85,6.75Z" +
                "M527,6.75V93.5A90,90 0 0 0 617,183.5H705.25M6.75,568H550A75,127.25 0 0 1 550,822.5H6.75"
        )
        private val PLAIN_OUTLINE_PATH = PathParser.createPathFromPathData(
            "M85,6.75H530L705.25,180V882A78,78 0 0 1 627,961.25H85A78,78 0 0 1 6.75,882V85A78,78 0 0 1 85,6.75Z" +
                "M527,6.75V93.5A90,90 0 0 0 617,183.5H705.25"
        )
        private const val PLAIN_PAGE_COLOR = 0xFFE6FAFF.toInt()
        private const val PLAIN_FOLD_COLOR = 0xFFE9F1F2.toInt()
        private const val STROKE_WIDTH = 13.5f
        private const val OUTLINE_COLOR = 0xFF081218.toInt()
        private const val CAPSULE_COLOR = 0xFFE9F1F2.toInt()

        private fun darken(color: Int): Int {
            val hsv = FloatArray(3)
            Color.colorToHSV(color, hsv)
            hsv[2] *= 0.78f
            return Color.HSVToColor(hsv)
        }
        private const val CAPSULE_CENTER_Y = 695.25f
        // Middle of the inside of the capsule, which is open at the left (the page's edge) and rounded at the right.
        private const val TEXT_CENTER_X = 316f
        private const val TEXT_AREA_WIDTH = 520f
        private const val TEXT_MAX_CAP_HEIGHT = 130f

        private const val SIZE = 48
        private const val PAGE_HEIGHT_FRACTION = 44f / 48f
        private const val TEXT_COLOR = 0xFF081218.toInt()
        private const val REFERENCE_TEXT_SIZE = 100f
    }
}
