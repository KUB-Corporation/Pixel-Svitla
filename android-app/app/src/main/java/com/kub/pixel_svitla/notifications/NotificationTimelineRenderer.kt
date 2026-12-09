package com.kub.pixel_svitla.notifications

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Typeface
import com.kub.pixel_svitla.data.BoundaryLabelItem
import com.kub.pixel_svitla.data.SegmentState
import com.kub.pixel_svitla.data.TimelineSegment
import com.kub.pixel_svitla.data.buildBoundaryItems
import com.kub.pixel_svitla.data.computeVisualSegments
import com.kub.pixel_svitla.data.interpolateVisualPct
import com.kub.pixel_svitla.data.toClockText
import com.kub.pixel_svitla.ui.theme.PixelTypefaceHelper
import kotlin.math.abs
import kotlin.math.ceil

object NotificationTimelineRenderer {
    private val COLOR_GREEN_BAR = Color.parseColor("#3A7D54")
    private val COLOR_CORAL_BAR = Color.parseColor("#E06354")
    private val COLOR_POSSIBLE_BAR = Color.parseColor("#6852F0")
    private val COLOR_UNKNOWN_BAR = Color.parseColor("#545873")
    private val COLOR_MARKER = Color.parseColor("#9FA8FF")

    fun renderPixelTextBitmap(
        text: String,
        typeface: Typeface,
        textColor: Int,
        textSizePx: Float = 52f,
        letterSpacingEm: Float = 0.04f
    ): Bitmap {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            this.color = textColor
            this.textSize = textSizePx
            this.letterSpacing = letterSpacingEm
        }
        val height = 66
        val measured = ceil(paint.measureText(text).toDouble()).toInt().coerceAtLeast(16)
        val bitmap = Bitmap.createBitmap(measured + 8, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val fm = paint.fontMetrics
        val baseline = (height - (fm.descent + fm.ascent)) / 2f
        canvas.drawText(text, 2f, baseline, paint)
        return bitmap
    }

    fun renderTimelineBitmap(
        context: Context,
        segments: List<TimelineSegment>,
        published: Boolean,
        nowMinuteExact: Float,
        nextChangeMinute: Int?,
        nextChangeState: SegmentState?,
        isNightMode: Boolean
    ): Bitmap {
        val width = 920
        val height = 126
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        val neutralColor = if (isNightMode) Color.parseColor("#E3E6F3") else Color.parseColor("#2B3042")
        val greenTextColor = if (isNightMode) Color.parseColor("#58B478") else Color.parseColor("#2E7D4E")
        val coralTextColor = if (isNightMode) Color.parseColor("#E06354") else Color.parseColor("#D14334")
        val markerHaloColor = if (isNightMode) Color.parseColor("#141622") else Color.parseColor("#FFFFFF")

        val padX = 10f
        val barWidth = width - padX * 2f
        val barTop = 14f
        val barHeight = 51f
        val barBottom = barTop + barHeight
        val radius = 16f

        val visualSegments = if (published && segments.isNotEmpty()) {
            computeVisualSegments(segments)
        } else {
            computeVisualSegments(emptyList())
        }

        // 17dp-equivalent rounded-pixel bar with #3A7D54 green and #E06354 coral segments
        val barRect = RectF(padX, barTop, padX + barWidth, barBottom)
        val clipPath = Path().apply { addRoundRect(barRect, radius, radius, Path.Direction.CW) }
        val layerSave = canvas.saveLayer(0f, 0f, width.toFloat(), height.toFloat(), null)
        canvas.save()
        canvas.clipPath(clipPath)

        paint.style = Paint.Style.FILL
        paint.color = COLOR_UNKNOWN_BAR
        canvas.drawRect(barRect, paint)

        for (seg in visualSegments) {
            val left = padX + barWidth * seg.vStartPct / 100f
            val right = padX + barWidth * seg.vEndPct / 100f
            paint.color = when (seg.state) {
                SegmentState.ON -> COLOR_GREEN_BAR
                SegmentState.OFF -> COLOR_CORAL_BAR
                SegmentState.POSSIBLE -> COLOR_POSSIBLE_BAR
                SegmentState.UNKNOWN -> COLOR_UNKNOWN_BAR
            }
            canvas.drawRect(left, barTop, right + 0.5f, barBottom, paint)
        }

        val clearPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
            style = Paint.Style.FILL
        }
        for (i in 1 until visualSegments.size) {
            val sx = padX + barWidth * visualSegments[i].vStartPct / 100f
            canvas.drawRect(sx - 2f, barTop, sx + 2f, barBottom, clearPaint)
        }
        canvas.restore()
        canvas.restoreToCount(layerSave)

        // Ticks & boundary labels underneath in dot-matrix Doto font
        val boundaryItems = buildBoundaryItems(visualSegments, published)
        val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            strokeWidth = 3f
            style = Paint.Style.STROKE
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 33f
            letterSpacing = 0.03f
            typeface = PixelTypefaceHelper.dotoTypeface(context, extraBold = true)
        }

        data class PlacedTickLabel(
            val minute: Int,
            val pct: Float,
            val text: String,
            val left: Float,
            val right: Float,
            val textColor: Int
        )

        val placed = mutableListOf<PlacedTickLabel>()
        val minGap = 14f
        val ordered = boundaryItems.sortedWith(
            compareByDescending<BoundaryLabelItem> {
                if (nextChangeMinute != null && it.minute == nextChangeMinute) 3 else it.priority
            }.thenBy { it.minute }
        )

        for (item in ordered) {
            val isNextChange = nextChangeMinute != null && item.minute == nextChangeMinute && nextChangeMinute in 1..1439
            val color = if (isNextChange) {
                when (nextChangeState) {
                    SegmentState.ON -> greenTextColor
                    SegmentState.OFF, SegmentState.POSSIBLE -> coralTextColor
                    else -> neutralColor
                }
            } else neutralColor

            val labelText = item.minute.toClockText(isEnd = item.minute == 1440)
            val textW = labelPaint.measureText(labelText)
            val exactX = padX + barWidth * item.pct / 100f

            val centeredLeft = (exactX - textW / 2f).coerceIn(padX, width - padX - textW)
            val overlaps = placed.any { centeredLeft < it.right + minGap && centeredLeft + textW + minGap > it.left }
            val chosenLeft = if (!overlaps) {
                centeredLeft
            } else {
                listOf(-18f, 18f, -34f, 34f).firstNotNullOfOrNull { delta ->
                    val cand = (exactX - textW / 2f + delta).coerceIn(padX, width - padX - textW)
                    if (abs(cand + textW / 2f - exactX) <= 44f &&
                        placed.none { cand < it.right + minGap && cand + textW + minGap > it.left }
                    ) cand else null
                }
            }

            if (chosenLeft != null) {
                placed += PlacedTickLabel(
                    minute = item.minute,
                    pct = item.pct,
                    text = labelText,
                    left = chosenLeft,
                    right = chosenLeft + textW,
                    textColor = color
                )
            }
        }

        val tickTop = barBottom + 10f
        val tickBottom = tickTop + 8f
        val labelBaseline = tickBottom + 32f

        for (item in placed.sortedBy { it.minute }) {
            val tickX = padX + barWidth * item.pct / 100f
            tickPaint.color = item.textColor
            canvas.drawLine(tickX, tickTop, tickX, tickBottom, tickPaint)

            labelPaint.color = item.textColor
            canvas.drawText(item.text, item.left, labelBaseline, labelPaint)
        }

        // Current-time marker (#9FA8FF) & top pixel dot
        if (published && nowMinuteExact in 0f..1440f) {
            val pct = interpolateVisualPct(visualSegments, nowMinuteExact)
            val mx = padX + barWidth * pct / 100f
            val lineTop = barTop - 6f
            val lineBottom = barBottom + 6f

            paint.style = Paint.Style.STROKE
            paint.strokeCap = Paint.Cap.SQUARE
            paint.color = markerHaloColor
            paint.strokeWidth = 10f
            canvas.drawLine(mx, lineTop, mx, lineBottom, paint)

            paint.style = Paint.Style.FILL
            canvas.drawRect(mx - 8f, lineTop - 8f, mx + 8f, lineTop + 8f, paint)

            paint.style = Paint.Style.STROKE
            paint.color = COLOR_MARKER
            paint.strokeWidth = 5.5f
            canvas.drawLine(mx, lineTop, mx, lineBottom, paint)

            paint.style = Paint.Style.FILL
            canvas.drawRect(mx - 5f, lineTop - 5f, mx + 5f, lineTop + 5f, paint)
        }

        return bitmap
    }
}
