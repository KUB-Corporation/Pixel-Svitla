package com.kub.pixel_svitla.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kub.pixel_svitla.R
import com.kub.pixel_svitla.data.BoundaryLabelItem
import com.kub.pixel_svitla.data.IntervalPhase
import com.kub.pixel_svitla.data.KYIV_ZONE
import com.kub.pixel_svitla.data.ScheduleDay
import com.kub.pixel_svitla.data.ScheduleUiState
import com.kub.pixel_svitla.data.SegmentState
import com.kub.pixel_svitla.data.TimelineSegment
import com.kub.pixel_svitla.data.VisualSegment
import com.kub.pixel_svitla.data.buildBoundaryItems
import com.kub.pixel_svitla.data.computeVisualSegments
import com.kub.pixel_svitla.data.durationMinutes
import com.kub.pixel_svitla.data.findChangedIntervals
import com.kub.pixel_svitla.data.formatDuration
import com.kub.pixel_svitla.data.formatHours
import com.kub.pixel_svitla.data.formatIntervalCount
import com.kub.pixel_svitla.data.formatUpdatedAt
import com.kub.pixel_svitla.data.interpolateVisualPct
import com.kub.pixel_svitla.data.intervalPhase
import com.kub.pixel_svitla.data.recordForDay
import com.kub.pixel_svitla.data.toClockText
import com.kub.pixel_svitla.data.toMinutes
import com.kub.pixel_svitla.ui.theme.DotoFontFamily
import com.kub.pixel_svitla.ui.theme.Jersey10FontFamily
import com.kub.pixel_svitla.ui.theme.PixelColors
import java.time.Instant
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun DayTabsWithShare(
    ui: ScheduleUiState,
    onDaySelected: (ScheduleDay) -> Unit,
    onShare: () -> Unit
) {
    val todayDate = LocalDate.now(KYIV_ZONE)
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        val barShape = RoundedCornerShape(10.dp)
        Row(
            modifier = Modifier
                .weight(1f)
                .clip(barShape)
                .background(PixelColors.GlassSurface)
                .border(1.dp, PixelColors.GlassBorder, barShape)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            ScheduleDay.entries.forEach { option ->
                val active = option == ui.selectedDay
                val record = ui.schedule?.recordForDay(option, ui.historyByDate, todayDate)
                val hasSchedule = record != null &&
                    (record.sourceStatus == "live" || record.sourceStatus == "no_outages") &&
                    record.queues[ui.selectedQueue]?.published == true
                val bgColor by animateColorAsState(
                    targetValue = if (active) PixelColors.AccentPrimary.copy(alpha = 0.28f) else Color.Transparent,
                    animationSpec = tween(220),
                    label = "tab_bg_${option.key}"
                )
                Surface(
                    onClick = { onDaySelected(option) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("day_tab_${option.key}"),
                    shape = RoundedCornerShape(7.dp),
                    color = bgColor,
                    border = if (active) BorderStroke(1.dp, PixelColors.BorderStrong) else null
                ) {
                    Box(
                        modifier = Modifier.padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = option.label,
                                color = if (active) PixelColors.TextMain else PixelColors.TextMuted,
                                fontFamily = Jersey10FontFamily,
                                fontSize = 15.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                letterSpacing = 0.7.sp,
                                maxLines = 1
                            )
                            if (hasSchedule) {
                                Spacer(Modifier.width(5.dp))
                                Box(
                                    Modifier
                                        .size(5.dp)
                                        .clip(RoundedCornerShape(1.5.dp))
                                        .background(if (active) PixelColors.AccentLight else PixelColors.TextMuted.copy(alpha = 0.6f))
                                )
                            }
                        }
                    }
                }
            }
        }

        val shareShape = RoundedCornerShape(10.dp)
        IconButton(
            onClick = onShare,
            modifier = Modifier
                .testTag("share_button")
                .size(50.dp)
                .clip(shareShape)
                .background(
                    Brush.linearGradient(
                        listOf(
                            PixelColors.AccentPrimary,
                            PixelColors.AccentPrimary.copy(alpha = 0.78f)
                        )
                    )
                )
                .border(1.dp, PixelColors.AccentLight.copy(alpha = 0.55f), shareShape)
        ) {
            Icon(
                imageVector = Icons.Default.Share,
                contentDescription = stringResource(R.string.share_cd),
                tint = Color.White,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
fun StatsCard(ui: ScheduleUiState) {
    val todayDate = LocalDate.now(KYIV_ZONE)
    val record = ui.schedule?.recordForDay(ui.selectedDay, ui.historyByDate, todayDate)
    val queue = record?.queues?.get(ui.selectedQueue)
    val timeline = queue?.timeline.orEmpty()
    val published = record != null &&
        (record.sourceStatus == "live" || record.sourceStatus == "no_outages") &&
        timeline.isNotEmpty()
    val onMinutes = timeline.filter { it.state == SegmentState.ON }.sumOf { durationMinutes(it) }
    val offMinutes = timeline.filter {
        it.state == SegmentState.OFF || it.state == SegmentState.POSSIBLE
    }.sumOf { durationMinutes(it) }

    val dateText = record?.date?.let {
        runCatching {
            LocalDate.parse(it).format(DateTimeFormatter.ofPattern("d MMMM", Locale("uk")))
        }.getOrNull()
    } ?: ui.selectedDay.label.lowercase()

    val onValue = if (!published) "—" else formatHours(onMinutes)
    val offValue = if (!published) "—" else formatHours(offMinutes)
    val totalKnown = (onMinutes + offMinutes).coerceAtLeast(1)
    val onRatio = if (published) (onMinutes.toFloat() / totalKnown.toFloat()).coerceIn(0f, 1f) else 0.5f

    val cardShape = RoundedCornerShape(14.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(PixelColors.GlassSurface)
            .border(1.dp, PixelColors.GlassBorder, cardShape)
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column {
                Text(
                    text = "БАЛАНС ДОБИ · ${ui.selectedDay.label.uppercase()}",
                    color = PixelColors.AccentLight,
                    fontFamily = Jersey10FontFamily,
                    fontSize = 15.5.sp,
                    letterSpacing = 1.sp
                )
                Text(
                    text = dateText,
                    color = PixelColors.TextMain,
                    fontFamily = Jersey10FontFamily,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.6.sp
                )
            }
            Spacer(Modifier.weight(1f))
            Text(
                text = formatUpdatedAt(queue?.updatedAt ?: record?.updatedAt),
                color = PixelColors.TextMuted,
                fontFamily = Jersey10FontFamily,
                fontSize = 12.sp,
                letterSpacing = 0.5.sp
            )
        }

        Spacer(Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            BentoStatTile(
                label = "Зі світлом",
                value = onValue,
                dotColor = PixelColors.PowerOn,
                glowColor = PixelColors.PowerOnGlow,
                modifier = Modifier.weight(1f)
            )
            BentoStatTile(
                label = "Без світла",
                value = offValue,
                dotColor = PixelColors.PowerOff,
                glowColor = PixelColors.PowerOffGlow,
                modifier = Modifier.weight(1f)
            )
        }

        if (published) {
            Spacer(Modifier.height(12.dp))
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(2.dp))
            ) {
                val splitX = size.width * onRatio
                drawRect(
                    color = PixelColors.PowerOff.copy(alpha = 0.78f),
                    topLeft = Offset.Zero,
                    size = size
                )
                if (splitX > 0f) {
                    drawRect(
                        color = PixelColors.PowerOnGlow,
                        topLeft = Offset.Zero,
                        size = Size(splitX, size.height)
                    )
                }
                if (onRatio in 0.02f..0.98f) {
                    drawLine(
                        color = PixelColors.Base,
                        start = Offset(splitX, 0f),
                        end = Offset(splitX, size.height),
                        strokeWidth = 2.5.dp.toPx()
                    )
                }
            }
        }
    }
}

@Composable
private fun BentoStatTile(
    label: String,
    value: String,
    dotColor: Color,
    glowColor: Color,
    modifier: Modifier = Modifier
) {
    val tileShape = RoundedCornerShape(10.dp)
    Column(
        modifier = modifier
            .clip(tileShape)
            .background(
                Brush.verticalGradient(
                    listOf(
                        dotColor.copy(alpha = 0.14f),
                        PixelColors.PillDark.copy(alpha = 0.9f)
                    )
                )
            )
            .border(1.dp, dotColor.copy(alpha = 0.42f), tileShape)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Box(
                Modifier
                    .size(7.dp)
                    .clip(RoundedCornerShape(1.5.dp))
                    .background(glowColor)
            )
            Text(
                text = label,
                color = PixelColors.TextMuted,
                fontFamily = Jersey10FontFamily,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.6.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = value,
            color = glowColor,
            fontFamily = DotoFontFamily,
            fontSize = 23.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 0.6.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun TimelineCard(
    ui: ScheduleUiState,
    now: Instant,
    overrideDay: ScheduleDay? = null,
    onRefresh: () -> Unit = {}
) {
    val displayDay = overrideDay ?: ui.selectedDay
    val kyivNow = ZonedDateTime.ofInstant(now, KYIV_ZONE)
    val todayDate = kyivNow.toLocalDate()
    val record = ui.schedule?.recordForDay(displayDay, ui.historyByDate, todayDate)
    val queue = record?.queues?.get(ui.selectedQueue)
    val segments = queue?.timeline.orEmpty()
    val published = record != null &&
        (record.sourceStatus == "live" || record.sourceStatus == "no_outages") &&
        segments.isNotEmpty()
    val nowMinute = kyivNow.hour * 60 + kyivNow.minute + kyivNow.second / 60f

    var selectedSegmentIndex by remember(displayDay, ui.selectedQueue, segments) {
        mutableStateOf<Int?>(null)
    }

    val cardShape = RoundedCornerShape(14.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(PixelColors.GlassSurface)
            .border(1.dp, PixelColors.GlassBorder, cardShape)
            .padding(18.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (overrideDay == ScheduleDay.TOMORROW) "ПРОГНОЗ НА ЗАВТРА" else "24-ГОДИННА ШКАЛА",
                    color = PixelColors.AccentLight,
                    fontFamily = Jersey10FontFamily,
                    fontSize = 15.5.sp,
                    letterSpacing = 1.sp
                )
                Text(
                    text = "Графік на ${displayDay.label.lowercase()}",
                    color = PixelColors.TextMain,
                    fontFamily = Jersey10FontFamily,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.6.sp
                )
            }
            val dateChipShape = RoundedCornerShape(7.dp)
            Box(
                modifier = Modifier
                    .clip(dateChipShape)
                    .background(PixelColors.PillDark)
                    .border(1.dp, PixelColors.Border, dateChipShape)
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Text(
                    text = record?.date ?: "00 — 24",
                    color = PixelColors.TextMuted,
                    fontFamily = DotoFontFamily,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.6.sp
                )
            }
        }
        Spacer(Modifier.height(14.dp))

        if (!published) {
            EmptySchedule(displayDay, onRefresh)
        } else {
            val visualSegments = remember(segments) { computeVisualSegments(segments) }
            val boundaryItems = remember(visualSegments, published) {
                buildBoundaryItems(visualSegments, published)
            }
            val nowMinuteInt = nowMinute.toInt()
            val selectedSeg = selectedSegmentIndex?.let { visualSegments.getOrNull(it) }

            AnimatedVisibility(
                visible = selectedSeg != null,
                enter = fadeIn(tween(180)) + expandVertically(tween(200)),
                exit = fadeOut(tween(150)) + shrinkVertically(tween(160))
            ) {
                selectedSeg?.let { seg ->
                    val segColor = seg.state.color()
                    val dur = formatDuration(seg.endMinute - seg.startMinute)
                    val label = when (seg.state) {
                        SegmentState.ON -> "світло є"
                        SegmentState.OFF -> "світла немає"
                        SegmentState.POSSIBLE -> "можливе відключення"
                        SegmentState.UNKNOWN -> "немає даних"
                    }
                    val calloutShape = RoundedCornerShape(8.dp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp)
                            .clip(calloutShape)
                            .background(segColor.copy(alpha = 0.14f))
                            .border(1.dp, segColor.copy(alpha = 0.5f), calloutShape)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(Modifier.size(7.dp).clip(RoundedCornerShape(1.5.dp)).background(segColor))
                        Text(
                            text = "${seg.startMinute.toClockText()} – ${seg.endMinute.toClockText(isEnd = true)}",
                            color = PixelColors.TextMain,
                            fontFamily = DotoFontFamily,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.5.sp
                        )
                        Text(
                            text = "· $dur ($label)",
                            color = segColor,
                            fontFamily = Jersey10FontFamily,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (selectedSeg == null) {
                Row(
                    modifier = Modifier.padding(bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.TouchApp,
                        contentDescription = null,
                        tint = PixelColors.TextMuted.copy(alpha = 0.78f),
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "Торкніться ділянки шкали для деталей інтервалу",
                        color = PixelColors.TextMuted.copy(alpha = 0.85f),
                        fontFamily = Jersey10FontFamily,
                        fontSize = 12.5.sp,
                        letterSpacing = 0.5.sp
                    )
                }
            }

            TimelineWithSmartLabels(
                visualSegments = visualSegments,
                boundaryItems = boundaryItems,
                day = displayDay,
                nowMinuteExact = nowMinute,
                nowMinuteInt = nowMinuteInt,
                selectedIndex = selectedSegmentIndex,
                onSegmentTap = { index ->
                    selectedSegmentIndex = if (selectedSegmentIndex == index) null else index
                }
            )

            Spacer(Modifier.height(14.dp))
            val legendShape = RoundedCornerShape(8.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(legendShape)
                    .background(PixelColors.PillDark.copy(alpha = 0.78f))
                    .border(1.dp, PixelColors.Border, legendShape)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                LegendDot("Світло є", PixelColors.PowerOn)
                LegendDot("Немає", PixelColors.PowerOff)
                LegendDot("Можливе", PixelColors.PowerPossible)
                LegendDot("Даних нема", PixelColors.TextMuted)
            }
        }
    }
}

@Composable
private fun TimelineWithSmartLabels(
    visualSegments: List<VisualSegment>,
    boundaryItems: List<BoundaryLabelItem>,
    day: ScheduleDay,
    nowMinuteExact: Float,
    nowMinuteInt: Int,
    selectedIndex: Int?,
    onSegmentTap: (Int) -> Unit
) {
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelSmall.copy(
        fontFamily = DotoFontFamily,
        fontSize = 11.5.sp,
        letterSpacing = 0.4.sp,
        fontWeight = FontWeight.Bold
    )

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val widthPx = with(density) { maxWidth.toPx() }
        val placement = remember(boundaryItems, widthPx) {
            placeBoundaryLabels(boundaryItems, widthPx) { text ->
                textMeasurer.measure(text, labelStyle).size.width.toFloat()
            }
        }
        val hasTop = placement.topRow.isNotEmpty()

        Column(modifier = Modifier.fillMaxWidth()) {
            if (hasTop) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(22.dp)
                ) {
                    placement.topRow.forEach { p ->
                        val tickX = (widthPx * p.pct / 100f).roundToInt()
                        Box(
                            modifier = Modifier
                                .offset { IntOffset(tickX, with(density) { 16.dp.roundToPx() }) }
                                .width(1.5.dp)
                                .height(5.dp)
                                .background(if (p.isPowerOn) PixelColors.PowerOn else PixelColors.TextMuted)
                        )
                        Text(
                            text = p.text,
                            style = labelStyle,
                            color = if (p.isPowerOn) PixelColors.PowerOn else PixelColors.TextMuted,
                            modifier = Modifier.offset { IntOffset(p.leftPx.roundToInt(), 0) }
                        )
                    }
                }
            }

            val trackShape = RoundedCornerShape(8.dp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp)
                    .clip(trackShape)
                    .background(PixelColors.TrackBg)
                    .border(1.dp, Color.White.copy(alpha = 0.1f), trackShape)
                    .pointerInput(visualSegments) {
                        detectTapGestures { offset ->
                            val pct = (offset.x / size.width.toFloat() * 100f).coerceIn(0f, 100f)
                            val tappedIndex = visualSegments.indexOfFirst { pct >= it.vStartPct && pct <= it.vEndPct }
                            if (tappedIndex >= 0) onSegmentTap(tappedIndex)
                        }
                    }
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    visualSegments.forEachIndexed { idx, seg ->
                        val left = size.width * seg.vStartPct / 100f
                        val width = size.width * (seg.vEndPct - seg.vStartPct) / 100f
                        val phase = intervalPhase(day, seg.startMinute, seg.endMinute, nowMinuteInt)
                        val isSelected = selectedIndex == idx
                        val alpha = when {
                            isSelected -> 1f
                            phase == IntervalPhase.PAST -> 0.52f
                            else -> 1f
                        }
                        drawRect(
                            color = seg.state.color().copy(alpha = alpha),
                            topLeft = Offset(left, 0f),
                            size = Size(width + 1f, size.height)
                        )
                        if (isSelected) {
                            drawRect(
                                color = Color.White.copy(alpha = 0.25f),
                                topLeft = Offset(left, 0f),
                                size = Size(width, 3.dp.toPx())
                            )
                        }
                        if (idx > 0) {
                            drawLine(
                                color = PixelColors.Base,
                                start = Offset(left, 0f),
                                end = Offset(left, size.height),
                                strokeWidth = 2.dp.toPx()
                            )
                        }
                    }
                    if (day == ScheduleDay.TODAY && nowMinuteExact in 0f..1440f) {
                        val pct = interpolateVisualPct(visualSegments, nowMinuteExact)
                        val x = size.width * pct / 100f
                        drawLine(
                            color = PixelColors.Base,
                            start = Offset(x, 0f),
                            end = Offset(x, size.height),
                            strokeWidth = 4.5.dp.toPx(),
                            cap = StrokeCap.Butt
                        )
                        drawLine(
                            color = Color(0xFF9FA8FF),
                            start = Offset(x, 0f),
                            end = Offset(x, size.height),
                            strokeWidth = 2.4.dp.toPx(),
                            cap = StrokeCap.Butt
                        )
                        val boxOuter = 8.dp.toPx()
                        val boxInner = 4.5.dp.toPx()
                        drawRect(
                            color = PixelColors.Base,
                            topLeft = Offset(x - boxOuter / 2f, (size.height - boxOuter) / 2f),
                            size = Size(boxOuter, boxOuter)
                        )
                        drawRect(
                            color = Color.White,
                            topLeft = Offset(x - boxInner / 2f, (size.height - boxInner) / 2f),
                            size = Size(boxInner, boxInner)
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(24.dp)
            ) {
                placement.bottomRow.forEach { p ->
                    val tickX = (widthPx * p.pct / 100f).roundToInt()
                    Box(
                        modifier = Modifier
                            .offset { IntOffset(tickX, with(density) { 2.dp.roundToPx() }) }
                            .width(1.5.dp)
                            .height(5.dp)
                            .background(if (p.isPowerOn) PixelColors.PowerOn else PixelColors.TextMuted)
                    )
                    Text(
                        text = p.text,
                        style = labelStyle,
                        color = if (p.isPowerOn) PixelColors.PowerOn else PixelColors.TextMuted,
                        modifier = Modifier.offset {
                            IntOffset(p.leftPx.roundToInt(), with(density) { 7.dp.roundToPx() })
                        }
                    )
                }
            }
        }
    }
}

private data class PlacedLabel(
    val minute: Int,
    val pct: Float,
    val isPowerOn: Boolean,
    val text: String,
    val leftPx: Float,
    val rightPx: Float
)

private data class LabelPlacementResult(
    val bottomRow: List<PlacedLabel>,
    val topRow: List<PlacedLabel>
)

private fun placeBoundaryLabels(
    items: List<BoundaryLabelItem>,
    widthPx: Float,
    measureTextPx: (String) -> Float
): LabelPlacementResult {
    if (items.isEmpty() || widthPx <= 0f) return LabelPlacementResult(emptyList(), emptyList())
    val gapPx = 12f
    val bottomRow = mutableListOf<PlacedLabel>()
    val topRow = mutableListOf<PlacedLabel>()

    fun overlaps(row: List<PlacedLabel>, left: Float, textW: Float): Boolean {
        val right = left + textW
        return row.any { left < it.rightPx + gapPx && right + gapPx > it.leftPx }
    }

    fun clampLeft(left: Float, textW: Float): Float =
        left.coerceIn(0f, (widthPx - textW).coerceAtLeast(0f))

    val ordered = items.sortedWith(compareByDescending<BoundaryLabelItem> { it.priority }.thenBy { it.minute })
    for (item in ordered) {
        val text = item.minute.toClockText(isEnd = item.minute == 1440)
        val textW = measureTextPx(text)
        val exactX = widthPx * item.pct / 100f
        val centered = clampLeft(exactX - textW / 2f, textW)

        if (!overlaps(bottomRow, centered, textW)) {
            bottomRow += PlacedLabel(item.minute, item.pct, item.isPowerOn, text, centered, centered + textW)
        } else if (!overlaps(topRow, centered, textW)) {
            topRow += PlacedLabel(item.minute, item.pct, item.isPowerOn, text, centered, centered + textW)
        } else {
            val nudged = listOf(-12f, 12f, -24f, 24f).firstNotNullOfOrNull { delta ->
                val cand = clampLeft(exactX - textW / 2f + delta, textW)
                if (abs(cand + textW / 2f - exactX) <= 32f && !overlaps(bottomRow, cand, textW)) cand else null
            }
            if (nudged != null) {
                bottomRow += PlacedLabel(item.minute, item.pct, item.isPowerOn, text, nudged, nudged + textW)
            }
        }
    }

    return LabelPlacementResult(
        bottomRow = bottomRow.sortedBy { it.minute },
        topRow = topRow.sortedBy { it.minute }
    )
}

@Composable
fun IntervalListCard(
    ui: ScheduleUiState,
    now: Instant,
    overrideDay: ScheduleDay? = null
) {
    val displayDay = overrideDay ?: ui.selectedDay
    val kyivNow = ZonedDateTime.ofInstant(now, KYIV_ZONE)
    val todayDate = kyivNow.toLocalDate()
    val nowMinuteInt = kyivNow.hour * 60 + kyivNow.minute
    val record = ui.schedule?.recordForDay(displayDay, ui.historyByDate, todayDate)
    val queue = record?.queues?.get(ui.selectedQueue)
    val intervals = queue?.timeline.orEmpty()
    val dateKey = record?.date

    val previousIntervals = if (dateKey != null && ui.scheduleDiff?.currentSchedules?.containsKey(dateKey) == true) {
        ui.scheduleDiff.previousSchedules[dateKey].orEmpty()
    } else null
    val changedMap = remember(intervals, previousIntervals) {
        findChangedIntervals(intervals, previousIntervals)
    }

    val cardShape = RoundedCornerShape(14.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(PixelColors.GlassSurface)
            .border(1.dp, PixelColors.GlassBorder, cardShape)
            .padding(18.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "ДЕТАЛІЗАЦІЯ ДОБИ",
                    color = PixelColors.AccentLight,
                    fontFamily = Jersey10FontFamily,
                    fontSize = 15.5.sp,
                    letterSpacing = 1.sp
                )
                Text(
                    text = "Інтервали",
                    color = PixelColors.TextMain,
                    fontFamily = Jersey10FontFamily,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.6.sp
                )
            }
            val countShape = RoundedCornerShape(7.dp)
            Box(
                modifier = Modifier
                    .clip(countShape)
                    .background(PixelColors.PillDark)
                    .border(1.dp, PixelColors.Border, countShape)
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Text(
                    text = formatIntervalCount(intervals.size),
                    color = PixelColors.TextMuted,
                    fontFamily = Jersey10FontFamily,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.6.sp
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        if (intervals.isEmpty()) {
            Text(
                emptyScheduleMessage(displayDay),
                color = PixelColors.TextMuted,
                fontFamily = Jersey10FontFamily,
                fontSize = 14.5.sp,
                letterSpacing = 0.5.sp
            )
        } else {
            intervals.forEachIndexed { index, segment ->
                if (index > 0) Spacer(Modifier.height(8.dp))
                val startMin = segment.from.toMinutes() ?: 0
                val endMin = segment.to.toMinutes(isEnd = true) ?: 0
                val phase = intervalPhase(displayDay, startMin, endMin, nowMinuteInt)
                val changed = changedMap.containsKey(index)
                val prev = changedMap[index]
                IntervalRow(segment, phase, changed, prev)
            }
        }
    }
}

@Composable
private fun IntervalRow(
    segment: TimelineSegment,
    phase: IntervalPhase,
    changed: Boolean,
    previousSegment: TimelineSegment?
) {
    val color = segment.state.color()
    val borderColor = when {
        phase == IntervalPhase.CURRENT -> color.copy(alpha = 0.72f)
        changed -> PixelColors.AccentLight.copy(alpha = 0.55f)
        else -> PixelColors.Border
    }
    val rowShape = RoundedCornerShape(10.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (phase == IntervalPhase.PAST) 0.58f else 1f)
            .clip(rowShape)
            .background(
                if (phase == IntervalPhase.CURRENT) {
                    Brush.horizontalGradient(
                        listOf(color.copy(alpha = 0.14f), PixelColors.PillDark.copy(alpha = 0.9f))
                    )
                } else {
                    Brush.horizontalGradient(
                        listOf(PixelColors.PillDark.copy(alpha = 0.72f), PixelColors.PillDark.copy(alpha = 0.72f))
                    )
                }
            )
            .border(1.dp, borderColor, rowShape)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(4.dp)
                .height(28.dp)
                .clip(RoundedCornerShape(1.5.dp))
                .background(color)
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "${segment.from} — ${segment.to}",
                    color = PixelColors.TextMain,
                    fontFamily = DotoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    letterSpacing = 0.5.sp
                )
                Text(
                    text = formatDuration(durationMinutes(segment)),
                    color = PixelColors.TextMuted,
                    fontFamily = DotoFontFamily,
                    fontSize = 12.5.sp,
                    letterSpacing = 0.5.sp
                )
            }
            if (previousSegment != null) {
                Text(
                    text = "було ${previousSegment.from} — ${previousSegment.to}",
                    color = PixelColors.AccentLight,
                    fontFamily = Jersey10FontFamily,
                    fontSize = 12.5.sp,
                    letterSpacing = 0.5.sp
                )
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (phase == IntervalPhase.CURRENT) {
                BadgeChip("ЗАРАЗ", PixelColors.AccentLight)
            }
            if (changed) {
                BadgeChip("ЗМІНА", PixelColors.AccentPrimary)
            }
            Box(Modifier.size(7.dp).clip(RoundedCornerShape(1.5.dp)).background(color))
            Text(
                text = when (segment.state) {
                    SegmentState.ON -> "Світло є"
                    SegmentState.OFF -> "Світла немає"
                    SegmentState.POSSIBLE -> "Можливе"
                    SegmentState.UNKNOWN -> "Немає даних"
                },
                color = color,
                fontFamily = Jersey10FontFamily,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.5.sp
            )
        }
    }
}

@Composable
private fun BadgeChip(label: String, color: Color) {
    val badgeShape = RoundedCornerShape(4.dp)
    Box(
        modifier = Modifier
            .clip(badgeShape)
            .background(color.copy(alpha = 0.18f))
            .border(1.dp, color.copy(alpha = 0.5f), badgeShape)
            .padding(horizontal = 8.dp, vertical = 2.dp)
    ) {
        Text(
            text = label,
            color = color,
            fontFamily = Jersey10FontFamily,
            fontSize = 12.5.sp,
            letterSpacing = 0.7.sp
        )
    }
}

@Composable
private fun EmptySchedule(day: ScheduleDay, onRefresh: () -> Unit) {
    val emptyShape = RoundedCornerShape(10.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(emptyShape)
            .background(PixelColors.PillDark.copy(alpha = 0.7f))
            .border(1.dp, PixelColors.Border, emptyShape)
            .padding(horizontal = 16.dp, vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = Icons.Default.Schedule,
            contentDescription = null,
            tint = PixelColors.AccentLight,
            modifier = Modifier.size(32.dp)
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = emptyScheduleMessage(day),
            color = PixelColors.TextMain,
            fontFamily = Jersey10FontFamily,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.6.sp
        )
        Spacer(Modifier.height(4.dp))
        Text(
            when (day) {
                ScheduleDay.TOMORROW -> "Обленерго зазвичай оновлює дані ввечері. Перевірте трохи пізніше."
                ScheduleDay.YESTERDAY -> "Історичні дані за цей день недоступні або ще не збережені."
                ScheduleDay.TODAY -> "Дані з’являться після наступного оновлення."
            },
            color = PixelColors.TextMuted,
            fontFamily = Jersey10FontFamily,
            fontSize = 13.sp,
            letterSpacing = 0.5.sp
        )
        Spacer(Modifier.height(12.dp))
        Surface(
            onClick = onRefresh,
            shape = RoundedCornerShape(8.dp),
            color = PixelColors.AccentPrimary.copy(alpha = 0.22f),
            border = BorderStroke(1.dp, PixelColors.BorderStrong)
        ) {
            Text(
                "Оновити",
                color = PixelColors.AccentLight,
                fontFamily = Jersey10FontFamily,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.7.sp,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 9.dp)
            )
        }
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(Modifier.size(7.dp).clip(RoundedCornerShape(1.5.dp)).background(color))
        Text(
            text = label,
            color = PixelColors.TextMuted,
            fontFamily = Jersey10FontFamily,
            fontSize = 12.sp,
            letterSpacing = 0.5.sp,
            maxLines = 1
        )
    }
}

private fun SegmentState.color(): Color = when (this) {
    SegmentState.ON -> PixelColors.PowerOn
    SegmentState.OFF -> PixelColors.PowerOff
    SegmentState.POSSIBLE -> PixelColors.PowerPossible
    SegmentState.UNKNOWN -> PixelColors.TextMuted
}

private fun emptyScheduleMessage(day: ScheduleDay): String = when (day) {
    ScheduleDay.YESTERDAY -> "Графік за вчора не збережено"
    ScheduleDay.TODAY -> "Графік на сьогодні ще не опубліковано"
    ScheduleDay.TOMORROW -> "Графік на завтра ще не опубліковано"
}
