package com.kub.pixel_svitla.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.kub.pixel_svitla.R
import com.kub.pixel_svitla.data.BoundaryLabelItem
import com.kub.pixel_svitla.data.KYIV_ZONE
import com.kub.pixel_svitla.data.ScheduleDay
import com.kub.pixel_svitla.data.ScheduleUiState
import com.kub.pixel_svitla.data.SegmentState
import com.kub.pixel_svitla.data.TimelineSegment
import com.kub.pixel_svitla.data.VisualSegment
import com.kub.pixel_svitla.data.buildBoundaryItems
import com.kub.pixel_svitla.data.computeVisualSegments
import com.kub.pixel_svitla.data.durationMinutes
import com.kub.pixel_svitla.data.formatDuration
import com.kub.pixel_svitla.data.formatIntervalCount
import com.kub.pixel_svitla.data.interpolateVisualPct
import com.kub.pixel_svitla.data.recordForDay
import com.kub.pixel_svitla.data.resolveMidnightContinuity
import com.kub.pixel_svitla.data.toClockText
import com.kub.pixel_svitla.data.toMinutes
import com.kub.pixel_svitla.ui.theme.PixelTypefaceHelper
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate
import java.time.ZonedDateTime
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max

object ScheduleShareHelper {
    fun buildShareChooserIntent(context: Context, ui: ScheduleUiState): Intent {
        val todayDate = LocalDate.now(KYIV_ZONE)
        val record = ui.schedule?.recordForDay(ui.selectedDay, ui.historyByDate, todayDate)
        val queueData = record?.queues?.get(ui.selectedQueue)
        val intervals = queueData?.timeline.orEmpty()
        val published = record != null &&
            (record.sourceStatus == "live" || record.sourceStatus == "no_outages") &&
            intervals.isNotEmpty()
        val dateStr = record?.date ?: todayDate.plusDays(ui.selectedDay.offset).toString()

        val textSummary = buildTextSummary(ui.selectedQueue, ui.selectedDay, dateStr, intervals, published)
        val pngFile = runCatching {
            renderShareCardPng(context, ui, dateStr, intervals, published)
        }.getOrNull()

        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            if (pngFile != null) {
                val uri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    pngFile
                )
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TEXT, textSummary)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } else {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, textSummary)
            }
        }
        return Intent.createChooser(sendIntent, "Поділитися графіком").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun shareSchedule(context: Context, ui: ScheduleUiState) {
        context.startActivity(buildShareChooserIntent(context, ui))
    }

    private fun buildTextSummary(
        queue: String,
        day: ScheduleDay,
        dateStr: String,
        intervals: List<TimelineSegment>,
        published: Boolean
    ): String = buildString {
        appendLine("Pixel-Svitlo · Черга $queue")
        appendLine("${day.label} ($dateStr)")
        if (!published) {
            append("Графік на цей день ще не опубліковано")
        } else {
            val outages = intervals.filter { it.state == SegmentState.OFF || it.state == SegmentState.POSSIBLE }
            if (outages.isEmpty()) {
                append("Відключень не заплановано")
            } else {
                appendLine("Відключення:")
                outages.forEach { seg ->
                    val suffix = if (seg.state == SegmentState.POSSIBLE) " (можливе)" else ""
                    appendLine("• ${seg.from} — ${seg.to}$suffix")
                }
            }
        }
    }

    private data class SharePlacedLabel(
        val minute: Int,
        val pct: Float,
        val isPowerOn: Boolean,
        val text: String,
        val leftX: Float,
        val rightX: Float
    )

    private fun renderShareCardPng(
        context: Context,
        ui: ScheduleUiState,
        dateStr: String,
        intervals: List<TimelineSegment>,
        published: Boolean
    ): File {
        val queue = ui.selectedQueue
        val day = ui.selectedDay

        val pixelRegular = PixelTypefaceHelper.uiPixelTypeface(context, weight = 480)
        val pixelSemiBold = PixelTypefaceHelper.uiPixelTypeface(context, weight = 600)
        val pixelBold = PixelTypefaceHelper.uiPixelTypeface(context, weight = 720)
        val dotoBold = PixelTypefaceHelper.dotoTypeface(context, extraBold = true)

        val scale = 2f
        val w = 540f
        val outerPad = 18f
        val innerPad = 24f
        val cardW = w - outerPad * 2f
        val innerW = cardW - innerPad * 2f

        val visualSegments: List<VisualSegment> = if (published) {
            computeVisualSegments(intervals)
        } else {
            computeVisualSegments(emptyList())
        }
        val boundaryItems = buildBoundaryItems(visualSegments, published)

        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 11.5f
            letterSpacing = 0.03f
            typeface = dotoBold
        }
        val leftX = outerPad + innerPad
        val bottomLabels = mutableListOf<SharePlacedLabel>()
        val topLabels = mutableListOf<SharePlacedLabel>()
        val minGap = 8f
        val orderedItems = boundaryItems.sortedWith(
            compareByDescending<BoundaryLabelItem> { it.priority }.thenBy { it.minute }
        )

        for (item in orderedItems) {
            val text = item.minute.toClockText(isEnd = item.minute == 1440)
            val textW = labelPaint.measureText(text)
            val exactX = leftX + innerW * item.pct / 100f
            val centered = (exactX - textW / 2f).coerceIn(leftX, leftX + innerW - textW)
            fun overlaps(row: List<SharePlacedLabel>, candLeft: Float): Boolean =
                row.any { candLeft < it.rightX + minGap && candLeft + textW + minGap > it.leftX }

            if (!overlaps(bottomLabels, centered)) {
                bottomLabels += SharePlacedLabel(item.minute, item.pct, item.isPowerOn, text, centered, centered + textW)
            } else if (!overlaps(topLabels, centered)) {
                topLabels += SharePlacedLabel(item.minute, item.pct, item.isPowerOn, text, centered, centered + textW)
            } else {
                val nudged = listOf(-12f, 12f, -22f, 22f).firstNotNullOfOrNull { delta ->
                    val cand = (exactX - textW / 2f + delta).coerceIn(leftX, leftX + innerW - textW)
                    if (abs(cand + textW / 2f - exactX) <= 28f && !overlaps(bottomLabels, cand)) cand else null
                }
                if (nudged != null) {
                    bottomLabels += SharePlacedLabel(item.minute, item.pct, item.isPowerOn, text, nudged, nudged + textW)
                }
            }
        }

        val hasTopLabels = topLabels.isNotEmpty()
        val cols = if (intervals.size >= 2) 2 else 1
        val rowsCount = max(1, ceil(intervals.size / cols.toDouble()).toInt())
        val rowH = 44f
        val rowGap = 8f
        val listH = if (intervals.isNotEmpty()) rowsCount * rowH + (rowsCount - 1) * rowGap else 48f

        val headerH = 52f
        val statusH = 64f
        val timelineBlockH = if (hasTopLabels) 108f else 88f
        val listHeaderH = 28f
        val footerH = 34f
        val cardH = innerPad + headerH + 16f + statusH + 18f + timelineBlockH + 14f +
            listHeaderH + listH + 18f + footerH + innerPad
        val h = outerPad * 2f + cardH

        val bitmap = Bitmap.createBitmap((w * scale).toInt(), (h * scale).toInt(), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.scale(scale, scale)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        canvas.drawColor(Color.parseColor("#0B0D17"))

        val cardRect = RectF(outerPad, outerPad, outerPad + cardW, outerPad + cardH)
        paint.style = Paint.Style.FILL
        paint.color = Color.parseColor("#F5101028")
        canvas.drawRoundRect(cardRect, 14f, 14f, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1f
        paint.color = Color.parseColor("#667462F5")
        canvas.drawRoundRect(cardRect, 14f, 14f, paint)
        paint.style = Paint.Style.FILL

        // Subtle pixel dot-matrix grid overlay on card
        paint.color = Color.parseColor("#0BFFFFFF")
        var gy = outerPad + 10f
        while (gy < outerPad + cardH) {
            var gx = outerPad + 10f
            while (gx < outerPad + cardW) {
                canvas.drawRect(gx, gy, gx + 1.2f, gy + 1.2f, paint)
                gx += 10f
            }
            gy += 10f
        }

        var y = outerPad + innerPad

        ContextCompat.getDrawable(context, R.drawable.ic_logo_color)?.let { logoDrawable ->
            logoDrawable.setBounds(leftX.toInt(), y.toInt(), (leftX + 40f).toInt(), (y + 40f).toInt())
            logoDrawable.draw(canvas)
        }

        paint.color = Color.parseColor("#F4F4F8")
        paint.textSize = 24f
        paint.letterSpacing = 0.05f
        paint.typeface = pixelBold
        canvas.drawText("Pixel-Svitlo", leftX + 52f, y + 21f, paint)

        paint.color = Color.parseColor("#9496B8")
        paint.textSize = 12.5f
        paint.letterSpacing = 0.04f
        paint.typeface = pixelRegular
        canvas.drawText("Хмельницька область", leftX + 52f, y + 37f, paint)

        val queuePrefix = "Черга "
        paint.textSize = 14f
        paint.typeface = pixelSemiBold
        val qPrefixW = paint.measureText(queuePrefix)
        paint.textSize = 14.5f
        paint.typeface = dotoBold
        val qNumW = paint.measureText(queue)
        val qWidth = qPrefixW + qNumW + 22f
        val qX = leftX + innerW - qWidth
        val qRect = RectF(qX, y + 1f, qX + qWidth, y + 27f)
        paint.color = Color.parseColor("#296852F0")
        canvas.drawRoundRect(qRect, 7f, 7f, paint)
        paint.style = Paint.Style.STROKE
        paint.color = Color.parseColor("#70A799FF")
        canvas.drawRoundRect(qRect, 7f, 7f, paint)
        paint.style = Paint.Style.FILL

        val qStartX = qX + 11f
        paint.color = Color.parseColor("#A799FF")
        paint.textSize = 14f
        paint.typeface = pixelSemiBold
        canvas.drawText(queuePrefix, qStartX, y + 19f, paint)
        paint.textSize = 14.5f
        paint.typeface = dotoBold
        canvas.drawText(queue, qStartX + qPrefixW, y + 19f, paint)

        paint.textAlign = Paint.Align.RIGHT
        paint.color = Color.parseColor("#9496B8")
        paint.textSize = 12f
        paint.typeface = pixelRegular
        canvas.drawText("${day.label} · $dateStr", leftX + innerW, y + 43f, paint)
        paint.textAlign = Paint.Align.LEFT

        y += headerH + 16f

        val onMinutes = intervals.filter { it.state == SegmentState.ON }.sumOf { durationMinutes(it) }
        val offMinutes = intervals.filter {
            it.state == SegmentState.OFF || it.state == SegmentState.POSSIBLE
        }.sumOf { durationMinutes(it) }

        val kyivNow = ZonedDateTime.now(KYIV_ZONE)
        val todayDate = kyivNow.toLocalDate()
        val nowMinuteInt = kyivNow.hour * 60 + kyivNow.minute
        val nowMinuteExact = kyivNow.hour * 60f + kyivNow.minute + kyivNow.second / 60f

        var statusTitle = if (published) "Розклад опубліковано" else "Графік ще не опубліковано"
        var statusAccentTime: String? = null
        var statusAccentColor = Color.parseColor("#58B478")
        var statusColor = Color.parseColor("#9496B8")
        if (published && day == ScheduleDay.TODAY) {
            val curr = intervals.firstOrNull {
                val s = it.from.toMinutes() ?: 0
                val e = it.to.toMinutes(isEnd = true) ?: 0
                nowMinuteInt in s until e
            }
            if (curr != null) {
                val tomorrowRecord = ui.schedule?.recordForDay(ScheduleDay.TOMORROW, ui.historyByDate, todayDate)
                val tomorrowTimeline = tomorrowRecord?.queues?.get(queue)?.timeline.orEmpty()
                val tomorrowPublished = tomorrowRecord != null &&
                    (tomorrowRecord.sourceStatus == "live" || tomorrowRecord.sourceStatus == "no_outages") &&
                    tomorrowTimeline.isNotEmpty()
                val continuity = resolveMidnightContinuity(intervals, curr, tomorrowTimeline, tomorrowPublished)
                statusColor = curr.state.toAndroidColor()
                when (curr.state) {
                    SegmentState.ON -> {
                        if (continuity.hasNextChange && continuity.nextChangeLabel != null) {
                            statusTitle = "Світло є · вимкнення о "
                            statusAccentTime = continuity.nextChangeLabel
                            statusAccentColor = Color.parseColor("#E06354")
                        } else {
                            statusTitle = "Світло є"
                        }
                    }
                    SegmentState.OFF -> {
                        if (continuity.hasNextChange && continuity.nextChangeLabel != null) {
                            statusTitle = "Світла немає · увімкнення о "
                            statusAccentTime = continuity.nextChangeLabel
                            statusAccentColor = Color.parseColor("#58B478")
                        } else {
                            statusTitle = "Світла немає"
                        }
                    }
                    SegmentState.POSSIBLE -> statusTitle = "Можливе відключення"
                    SegmentState.UNKNOWN -> statusTitle = "Немає даних"
                }
            }
        }

        val statusRect = RectF(leftX, y, leftX + innerW, y + statusH)
        paint.color = Color.parseColor("#B818183A")
        canvas.drawRoundRect(statusRect, 10f, 10f, paint)
        paint.style = Paint.Style.STROKE
        paint.color = Color.parseColor("#5C7462F5")
        canvas.drawRoundRect(statusRect, 10f, 10f, paint)
        paint.style = Paint.Style.FILL

        // Square pixel status indicator
        paint.color = statusColor
        canvas.drawRect(leftX + 14f, y + 19f, leftX + 22f, y + 27f, paint)

        paint.color = Color.parseColor("#F4F4F8")
        paint.textSize = 17f
        paint.typeface = pixelBold
        canvas.drawText(statusTitle, leftX + 32f, y + 28f, paint)
        if (statusAccentTime != null) {
            val prefixW = paint.measureText(statusTitle)
            paint.color = statusAccentColor
            paint.textSize = 15.5f
            paint.typeface = dotoBold
            canvas.drawText(statusAccentTime, leftX + 32f + prefixW, y + 28f, paint)
        }

        if (published) {
            val prefixOn = "Зі світлом: "
            val valOn = formatDuration(onMinutes)
            val midDot = "  •  "
            val prefixOff = "Без світла: "
            val valOff = formatDuration(offMinutes)

            var sx = leftX + 32f
            val sy = y + 48f
            paint.textSize = 13.5f
            paint.typeface = pixelRegular
            paint.color = Color.parseColor("#9496B8")
            canvas.drawText(prefixOn, sx, sy, paint)
            sx += paint.measureText(prefixOn)

            paint.textSize = 13f
            paint.typeface = dotoBold
            paint.color = Color.parseColor("#58B478")
            canvas.drawText(valOn, sx, sy, paint)
            sx += paint.measureText(valOn)

            paint.textSize = 13.5f
            paint.typeface = pixelRegular
            paint.color = Color.parseColor("#9496B8")
            canvas.drawText(midDot + prefixOff, sx, sy, paint)
            sx += paint.measureText(midDot + prefixOff)

            paint.textSize = 13f
            paint.typeface = dotoBold
            paint.color = Color.parseColor("#E06354")
            canvas.drawText(valOff, sx, sy, paint)
        }

        y += statusH + 18f

        paint.color = Color.parseColor("#A799FF")
        paint.textSize = 12.5f
        paint.typeface = pixelBold
        canvas.drawText("24-ГОДИННА ШКАЛА", leftX, y + 10f, paint)
        paint.textAlign = Paint.Align.RIGHT
        paint.color = Color.parseColor("#9496B8")
        paint.textSize = 11.5f
        paint.typeface = dotoBold
        canvas.drawText("00 — 24", leftX + innerW, y + 10f, paint)
        paint.textAlign = Paint.Align.LEFT

        val topLabelBaseline = y + 26f
        val barY = if (hasTopLabels) y + 38f else y + 22f
        val barH = 26f

        if (hasTopLabels) {
            val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                strokeWidth = 1.2f
                style = Paint.Style.STROKE
            }
            for (lbl in topLabels.sortedBy { it.minute }) {
                val tx = leftX + innerW * lbl.pct / 100f
                val color = if (lbl.isPowerOn) Color.parseColor("#58B478") else Color.parseColor("#9496B8")
                tickPaint.color = color
                canvas.drawLine(tx, barY - 6f, tx, barY - 2f, tickPaint)
                labelPaint.color = color
                canvas.drawText(lbl.text, lbl.leftX, topLabelBaseline, labelPaint)
            }
        }

        val barRect = RectF(leftX, barY, leftX + innerW, barY + barH)
        val barClip = Path().apply { addRoundRect(barRect, 8f, 8f, Path.Direction.CW) }
        canvas.save()
        canvas.clipPath(barClip)
        for (seg in visualSegments) {
            val sx = leftX + innerW * seg.vStartPct / 100f
            val sw = innerW * (seg.vEndPct - seg.vStartPct) / 100f
            paint.color = seg.state.toAndroidColor()
            canvas.drawRect(sx, barY, sx + sw + 0.5f, barY + barH, paint)
        }
        paint.color = Color.parseColor("#0B0D17")
        for (i in 1 until visualSegments.size) {
            val sx = leftX + innerW * visualSegments[i].vStartPct / 100f
            canvas.drawRect(sx - 1.2f, barY, sx + 1.2f, barY + barH, paint)
        }
        canvas.restore()

        if (published && day == ScheduleDay.TODAY && nowMinuteExact in 0f..1440f) {
            val pct = interpolateVisualPct(visualSegments, nowMinuteExact)
            val mx = leftX + innerW * pct / 100f
            val lineTop = barY - 3f
            val lineBottom = barY + barH + 3f

            paint.style = Paint.Style.STROKE
            paint.strokeCap = Paint.Cap.SQUARE
            paint.color = Color.parseColor("#0B0D17")
            paint.strokeWidth = 5.5f
            canvas.drawLine(mx, lineTop, mx, lineBottom, paint)
            paint.style = Paint.Style.FILL
            canvas.drawRect(mx - 4.5f, lineTop - 4.5f, mx + 4.5f, lineTop + 4.5f, paint)

            paint.style = Paint.Style.STROKE
            paint.color = Color.parseColor("#9FA8FF")
            paint.strokeWidth = 2.6f
            canvas.drawLine(mx, lineTop, mx, lineBottom, paint)
            paint.style = Paint.Style.FILL
            canvas.drawRect(mx - 3f, lineTop - 3f, mx + 3f, lineTop + 3f, paint)
        }

        val bottomTickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            strokeWidth = 1.2f
            style = Paint.Style.STROKE
        }
        val bottomLabelBaseline = barY + barH + 17f
        for (lbl in bottomLabels.sortedBy { it.minute }) {
            val tx = leftX + innerW * lbl.pct / 100f
            val color = if (lbl.isPowerOn) Color.parseColor("#58B478") else Color.parseColor("#9496B8")
            bottomTickPaint.color = color
            canvas.drawLine(tx, barY + barH + 2f, tx, barY + barH + 6f, bottomTickPaint)
            labelPaint.color = color
            canvas.drawText(lbl.text, lbl.leftX, bottomLabelBaseline, labelPaint)
        }

        y += timelineBlockH + 14f

        paint.color = Color.parseColor("#A799FF")
        paint.textSize = 12.5f
        paint.typeface = pixelBold
        canvas.drawText("ІНТЕРВАЛИ ДОБИ", leftX, y + 12f, paint)
        paint.textAlign = Paint.Align.RIGHT
        paint.color = Color.parseColor("#9496B8")
        paint.textSize = 12f
        paint.typeface = pixelSemiBold
        canvas.drawText(formatIntervalCount(intervals.size), leftX + innerW, y + 12f, paint)
        paint.textAlign = Paint.Align.LEFT
        y += listHeaderH

        if (intervals.isEmpty()) {
            val emptyRect = RectF(leftX, y, leftX + innerW, y + 46f)
            paint.color = Color.parseColor("#F5101028")
            canvas.drawRoundRect(emptyRect, 9f, 9f, paint)
            paint.color = Color.parseColor("#9496B8")
            paint.textSize = 13.5f
            paint.typeface = pixelRegular
            canvas.drawText("Графік на цей день ще не опубліковано", leftX + 14f, y + 27f, paint)
            y += 48f
        } else {
            val colGap = 8f
            val cellW = if (cols == 2) (innerW - colGap) / 2f else innerW
            intervals.forEachIndexed { idx, item ->
                val col = idx % cols
                val row = idx / cols
                val ix = leftX + col * (cellW + colGap)
                val iy = y + row * (rowH + rowGap)
                val cellRect = RectF(ix, iy, ix + cellW, iy + rowH)
                paint.color = if (item.state == SegmentState.OFF) Color.parseColor("#24E06354")
                else Color.parseColor("#F5101028")
                canvas.drawRoundRect(cellRect, 8f, 8f, paint)
                paint.style = Paint.Style.STROKE
                paint.color = if (item.state == SegmentState.OFF) Color.parseColor("#66E06354")
                else Color.parseColor("#577462F5")
                canvas.drawRoundRect(cellRect, 8f, 8f, paint)
                paint.style = Paint.Style.FILL

                // Square pixel status marker
                paint.color = item.state.toAndroidColor()
                canvas.drawRect(ix + 11f, iy + 18f, ix + 17f, iy + 24f, paint)

                paint.color = Color.parseColor("#F4F4F8")
                paint.textSize = 12.5f
                paint.typeface = dotoBold
                canvas.drawText("${item.from} — ${item.to}", ix + 24f, iy + 20f, paint)

                paint.color = Color.parseColor("#9496B8")
                paint.textSize = 12f
                paint.typeface = pixelRegular
                val stateLabel = when (item.state) {
                    SegmentState.ON -> "Світло є"
                    SegmentState.OFF -> "Світла немає"
                    SegmentState.POSSIBLE -> "Можливе"
                    SegmentState.UNKNOWN -> "Немає даних"
                }
                canvas.drawText(
                    "${formatDuration(durationMinutes(item))} · $stateLabel",
                    ix + 24f,
                    iy + 35f,
                    paint
                )
            }
            y += listH
        }

        y += 18f
        paint.color = Color.parseColor("#4D7462F5")
        canvas.drawRect(leftX, y, leftX + innerW, y + 1f, paint)

        paint.color = Color.parseColor("#9496B8")
        paint.textSize = 12f
        paint.typeface = pixelRegular
        canvas.drawText("Джерело: Хмельницькобленерго", leftX, y + 22f, paint)
        paint.textAlign = Paint.Align.RIGHT
        paint.color = Color.parseColor("#A799FF")
        paint.textSize = 16f
        paint.typeface = pixelBold
        canvas.drawText("Pixel-Svitlo", leftX + innerW, y + 23f, paint)

        val dir = File(context.cacheDir, "shared_cards").apply { mkdirs() }
        val file = File(dir, "pixel-svitlo-$queue-$dateStr.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        bitmap.recycle()
        return file
    }

    private fun SegmentState.toAndroidColor(): Int = when (this) {
        SegmentState.ON -> Color.parseColor("#58B478")
        SegmentState.OFF -> Color.parseColor("#E06354")
        SegmentState.POSSIBLE -> Color.parseColor("#6852F0")
        SegmentState.UNKNOWN -> Color.parseColor("#9496B8")
    }
}
