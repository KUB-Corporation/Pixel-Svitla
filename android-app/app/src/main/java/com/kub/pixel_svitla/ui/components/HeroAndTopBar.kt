package com.kub.pixel_svitla.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kub.pixel_svitla.R
import com.kub.pixel_svitla.data.KYIV_ZONE
import com.kub.pixel_svitla.data.ScheduleDay
import com.kub.pixel_svitla.data.ScheduleUiState
import com.kub.pixel_svitla.data.SegmentState
import com.kub.pixel_svitla.data.formatDuration
import com.kub.pixel_svitla.data.formatUpdatedAt
import com.kub.pixel_svitla.data.recordForDay
import com.kub.pixel_svitla.data.resolveMidnightContinuity
import com.kub.pixel_svitla.data.toMinutes
import com.kub.pixel_svitla.ui.theme.DotoFontFamily
import com.kub.pixel_svitla.ui.theme.Jersey10FontFamily
import com.kub.pixel_svitla.ui.theme.PixelColors
import java.time.Instant
import java.time.ZonedDateTime

@Composable
fun TopBar(
    ui: ScheduleUiState,
    onOpenQueuePicker: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val logoShape = RoundedCornerShape(10.dp)
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(logoShape)
                .background(
                    Brush.linearGradient(
                        listOf(
                            PixelColors.AccentPrimary.copy(alpha = 0.25f),
                            PixelColors.CardSolid
                        )
                    )
                )
                .border(1.dp, PixelColors.BorderStrong, logoShape),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(R.drawable.ic_logo_color),
                contentDescription = stringResource(R.string.app_name),
                modifier = Modifier.size(30.dp),
                contentScale = ContentScale.Fit
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.brand_title),
                color = PixelColors.TextMain,
                fontFamily = Jersey10FontFamily,
                fontSize = 26.sp,
                letterSpacing = 1.1.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "ХМЕЛЬНИЦЬКОБЛЕНЕРГО",
                color = PixelColors.TextMuted,
                fontFamily = Jersey10FontFamily,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(Modifier.width(8.dp))

        val selectorShape = RoundedCornerShape(10.dp)
        Row(
            modifier = Modifier
                .testTag("queue_picker_button")
                .minimumInteractiveComponentSize()
                .clip(selectorShape)
                .background(
                    Brush.linearGradient(
                        listOf(
                            PixelColors.AccentPrimary.copy(alpha = 0.24f),
                            PixelColors.GlassSurface
                        )
                    )
                )
                .border(1.dp, PixelColors.BorderStrong, selectorShape)
                .clickable(role = Role.Button, onClick = onOpenQueuePicker)
                .padding(horizontal = 13.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(horizontalAlignment = Alignment.Start) {
                Text(
                    text = "ЧЕРГА",
                    color = PixelColors.AccentLight,
                    fontFamily = Jersey10FontFamily,
                    fontSize = 12.5.sp,
                    letterSpacing = 0.9.sp
                )
                Text(
                    text = ui.selectedQueue,
                    color = PixelColors.TextMain,
                    fontFamily = DotoFontFamily,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 18.sp,
                    letterSpacing = 0.6.sp
                )
            }
            Spacer(Modifier.width(6.dp))
            Icon(
                imageVector = Icons.Default.KeyboardArrowDown,
                contentDescription = stringResource(R.string.queue_prefix),
                tint = PixelColors.AccentLight,
                modifier = Modifier.size(19.dp)
            )
        }

        Spacer(Modifier.width(8.dp))

        val settingsShape = RoundedCornerShape(10.dp)
        IconButton(
            onClick = onOpenSettings,
            modifier = Modifier
                .testTag("settings_button")
                .size(48.dp)
                .clip(settingsShape)
                .background(PixelColors.GlassSurface)
                .border(1.dp, PixelColors.GlassBorder, settingsShape)
        ) {
            Icon(
                imageVector = Icons.Default.Settings,
                contentDescription = stringResource(R.string.settings_cd),
                tint = PixelColors.TextMain,
                modifier = Modifier.size(21.dp)
            )
        }
    }
}

@Composable
fun HeroCard(
    ui: ScheduleUiState,
    now: Instant,
    onRefresh: () -> Unit
) {
    val kyivNow = ZonedDateTime.ofInstant(now, KYIV_ZONE)
    val todayDate = kyivNow.toLocalDate()
    val todayRecord = ui.schedule?.recordForDay(ScheduleDay.TODAY, ui.historyByDate, todayDate)
    val queue = todayRecord?.queues?.get(ui.selectedQueue)
    val timeline = queue?.timeline.orEmpty()
    val published = todayRecord != null &&
        (todayRecord.sourceStatus == "live" || todayRecord.sourceStatus == "no_outages") &&
        timeline.isNotEmpty()

    val nowMinuteExact = kyivNow.hour * 60f + kyivNow.minute + kyivNow.second / 60f
    val nowMinuteInt = kyivNow.hour * 60 + kyivNow.minute
    val segment = if (published) {
        timeline.firstOrNull { part ->
            val start = part.from.toMinutes()
            val end = part.to.toMinutes(isEnd = true)
            start != null && end != null && nowMinuteInt in start until end
        }
    } else null

    val powerState = when {
        segment != null -> segment.state
        queue?.lightOn == true -> SegmentState.ON
        queue?.lightOn == false -> SegmentState.OFF
        else -> SegmentState.UNKNOWN
    }
    val targetTint = when (powerState) {
        SegmentState.ON -> PixelColors.PowerOn
        SegmentState.OFF -> PixelColors.PowerOff
        SegmentState.POSSIBLE -> PixelColors.PowerPossible
        SegmentState.UNKNOWN -> PixelColors.TextMuted
    }
    val glowTintTarget = when (powerState) {
        SegmentState.ON -> PixelColors.PowerOnGlow
        SegmentState.OFF -> PixelColors.PowerOffGlow
        SegmentState.POSSIBLE -> PixelColors.AccentLight
        SegmentState.UNKNOWN -> PixelColors.TextMuted
    }
    val tint by animateColorAsState(targetTint, tween(450), label = "hero_tint")
    val glowTint by animateColorAsState(glowTintTarget, tween(450), label = "hero_glow_tint")

    val tomorrowRecord = ui.schedule?.recordForDay(ScheduleDay.TOMORROW, ui.historyByDate, todayDate)
    val tomorrowTimeline = tomorrowRecord?.queues?.get(ui.selectedQueue)?.timeline.orEmpty()
    val tomorrowPublished = tomorrowRecord != null &&
        (tomorrowRecord.sourceStatus == "live" || tomorrowRecord.sourceStatus == "no_outages") &&
        tomorrowTimeline.isNotEmpty()

    val continuity = if (segment != null) {
        resolveMidnightContinuity(timeline, segment, tomorrowTimeline, tomorrowPublished)
    } else null

    val timerText = if (continuity != null && continuity.hasNextChange) {
        val target = todayDate.atStartOfDay(KYIV_ZONE).toInstant()
            .plusSeconds(continuity.minutesUntilChange * 60L)
        countdownUntil(target, now)
    } else null

    val statusBadgeLabel = when (powerState) {
        SegmentState.ON -> "СВІТЛО Є"
        SegmentState.OFF -> "СВІТЛА НЕМАЄ"
        SegmentState.POSSIBLE -> "МОЖЛИВЕ"
        SegmentState.UNKNOWN -> "НЕМАЄ ДАНИХ"
    }

    val caption = when {
        segment == null || powerState == SegmentState.UNKNOWN -> "Очікування оновлення графіка"
        powerState == SegmentState.OFF -> {
            val startMin = segment.from.toMinutes() ?: 0
            val elapsed = (nowMinuteExact - startMin).coerceAtLeast(0f).toInt()
            if (continuity?.hasNextChange == true) {
                val remaining = (continuity.totalEndMinuteFromTodayStart - nowMinuteExact).coerceAtLeast(0f).toInt()
                "Без світла вже ${formatDuration(elapsed)} · залишилось ${formatDuration(remaining)}"
            } else {
                "Без світла вже ${formatDuration(elapsed)} · до кінця доби"
            }
        }
        powerState == SegmentState.POSSIBLE -> {
            if (continuity?.hasNextChange == true) {
                val remaining = (continuity.totalEndMinuteFromTodayStart - nowMinuteExact).coerceAtLeast(0f).toInt()
                "Імовірна зона відключення · ще ${formatDuration(remaining)}"
            } else {
                "Імовірна зона до кінця доби"
            }
        }
        else -> {
            if (continuity?.hasNextChange == true) {
                val durPart = continuity.nextDurationMinutes?.let { " · триватиме ${formatDuration(it)}" }.orEmpty()
                if (continuity.nextState == SegmentState.POSSIBLE) "Можливе вимкнення$durPart"
                else "Наступне вимкнення$durPart"
            } else if (tomorrowPublished) {
                "Відключень на найближчу добу немає"
            } else {
                "Поточний графік до кінця доби"
            }
        }
    }

    val eventHeadline = when {
        segment == null || powerState == SegmentState.UNKNOWN -> "Графік ще не завантажено"
        powerState == SegmentState.OFF -> {
            if (continuity?.hasNextChange == true) "Увімкнення о ${continuity.nextChangeLabel}"
            else "Дані після 24:00 відсутні"
        }
        powerState == SegmentState.POSSIBLE -> {
            if (continuity?.hasNextChange == true) {
                val prefix = if (continuity.nextState == SegmentState.ON) "Світло є" else "Зміна"
                "$prefix з ${continuity.nextChangeLabel}"
            } else {
                "Дані після 24:00 відсутні"
            }
        }
        else -> {
            if (continuity?.hasNextChange == true) {
                if (continuity.nextState == SegmentState.POSSIBLE) {
                    "Можливе вимкнення о ${continuity.nextChangeLabel}"
                } else {
                    "Вимкнення о ${continuity.nextChangeLabel}"
                }
            } else if (tomorrowPublished) {
                "Світло без обмежень"
            } else {
                "Дані після 24:00 відсутні"
            }
        }
    }

    val periodStartMin = segment?.from?.toMinutes()
    val periodEndMin = continuity?.totalEndMinuteFromTodayStart
    val rawProgress = if (periodStartMin != null && periodEndMin != null && periodEndMin > periodStartMin) {
        ((nowMinuteExact - periodStartMin) / (periodEndMin - periodStartMin)).coerceIn(0f, 1f)
    } else 0f
    val progress by animateFloatAsState(
        targetValue = rawProgress,
        animationSpec = spring(),
        label = "hero_progress"
    )

    val pulseTransition = rememberInfiniteTransition(label = "status_pulse")
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 0.28f,
        targetValue = 0.85f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_alpha"
    )
    val spinTransition = rememberInfiniteTransition(label = "refresh_spin")
    val refreshRotation by spinTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "spin_angle"
    )

    val cardShape = RoundedCornerShape(14.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(PixelColors.CardSolid)
            .drawBehind {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(tint.copy(alpha = 0.24f), Color.Transparent),
                        center = Offset(size.width * 0.88f, size.height * 0.14f),
                        radius = size.width * 0.78f
                    )
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(PixelColors.AccentPrimary.copy(alpha = 0.14f), Color.Transparent),
                        center = Offset(size.width * 0.08f, size.height * 0.92f),
                        radius = size.width * 0.55f
                    )
                )
                val spacing = 9.dp.toPx()
                val side = 1.4.dp.toPx()
                var y = spacing / 2f
                while (y < size.height) {
                    var x = spacing / 2f
                    while (x < size.width) {
                        drawRect(
                            color = Color.White.copy(alpha = 0.045f),
                            topLeft = Offset(x, y),
                            size = Size(side, side)
                        )
                        x += spacing
                    }
                    y += spacing
                }
            }
            .border(
                width = 1.dp,
                brush = Brush.linearGradient(
                    listOf(
                        tint.copy(alpha = 0.65f),
                        PixelColors.Border,
                        tint.copy(alpha = 0.25f)
                    )
                ),
                shape = cardShape
            )
            .padding(18.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val badgeShape = RoundedCornerShape(6.dp)
            Row(
                modifier = Modifier
                    .clip(badgeShape)
                    .background(tint.copy(alpha = 0.16f))
                    .border(1.dp, tint.copy(alpha = 0.5f), badgeShape)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Matrix pixel status indicator
                Box(
                    modifier = Modifier.size(12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (powerState == SegmentState.ON || powerState == SegmentState.OFF) {
                        Box(
                            Modifier
                                .size(12.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(glowTint.copy(alpha = pulseAlpha * 0.45f))
                        )
                    }
                    Box(
                        Modifier
                            .size(7.dp)
                            .clip(RoundedCornerShape(1.5.dp))
                            .background(glowTint)
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = statusBadgeLabel,
                    color = glowTint,
                    fontFamily = Jersey10FontFamily,
                    fontSize = 16.5.sp,
                    letterSpacing = 1.sp
                )
            }

            Spacer(Modifier.weight(1f))

            Text(
                text = formatUpdatedAt(queue?.updatedAt ?: todayRecord?.updatedAt),
                color = PixelColors.TextMuted,
                fontFamily = Jersey10FontFamily,
                fontSize = 12.5.sp,
                letterSpacing = 0.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.width(6.dp))
            val refreshShape = RoundedCornerShape(8.dp)
            IconButton(
                onClick = onRefresh,
                modifier = Modifier
                    .testTag("hero_refresh_button")
                    .size(48.dp)
                    .clip(refreshShape)
                    .background(Color.White.copy(alpha = 0.04f))
                    .border(1.dp, PixelColors.Border, refreshShape),
                enabled = !ui.isRefreshing
            ) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = stringResource(R.string.refresh_cd),
                    tint = if (ui.isRefreshing) PixelColors.AccentLight else PixelColors.TextMuted,
                    modifier = Modifier
                        .size(19.dp)
                        .rotate(if (ui.isRefreshing) refreshRotation else 0f)
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        if (powerState == SegmentState.OFF && continuity?.nextChangeLabel != null) {
            val timeStr = continuity.nextChangeLabel
            val idx = eventHeadline.indexOf(timeStr)
            if (idx >= 0) {
                Text(
                    text = buildAnnotatedString {
                        append(eventHeadline.substring(0, idx))
                        withStyle(
                            SpanStyle(
                                color = PixelColors.PowerOnGlow,
                                fontFamily = DotoFontFamily,
                                fontWeight = FontWeight.ExtraBold
                            )
                        ) {
                            append(timeStr)
                        }
                        append(eventHeadline.substring(idx + timeStr.length))
                    },
                    color = PixelColors.TextMain,
                    fontFamily = Jersey10FontFamily,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.6.sp
                )
            } else {
                Text(
                    text = eventHeadline,
                    color = PixelColors.TextMain,
                    fontFamily = Jersey10FontFamily,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.6.sp
                )
            }
        } else {
            Text(
                text = eventHeadline,
                color = if (powerState == SegmentState.ON && continuity?.hasNextChange == true) glowTint else PixelColors.TextMain,
                fontFamily = Jersey10FontFamily,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.6.sp
            )
        }

        Spacer(Modifier.height(4.dp))
        Text(
            text = caption,
            color = PixelColors.TextMuted,
            fontFamily = Jersey10FontFamily,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.5.sp
        )

        if (timerText != null) {
            Spacer(Modifier.height(14.dp))
            val timerBoxShape = RoundedCornerShape(10.dp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(timerBoxShape)
                    .background(PixelColors.PillDark.copy(alpha = 0.88f))
                    .border(1.dp, tint.copy(alpha = 0.35f), timerBoxShape)
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "ДО НАСТУПНОЇ ЗМІНИ",
                            color = PixelColors.TextMuted,
                            fontFamily = Jersey10FontFamily,
                            fontSize = 14.5.sp,
                            letterSpacing = 1.sp
                        )
                        if (segment != null && continuity != null) {
                            Text(
                                text = "${(progress * 100).toInt()}%",
                                color = glowTint,
                                fontFamily = DotoFontFamily,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.6.sp
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    AnimatedDotoCountdown(
                        timerText = timerText,
                        glowColor = glowTint
                    )
                }
            }
        }

        if (segment != null && continuity != null) {
            Spacer(Modifier.height(14.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val corner = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.08f),
                        cornerRadius = corner
                    )
                    val fillW = (size.width * progress).coerceAtLeast(0f)
                    if (fillW > 0f) {
                        drawRoundRect(
                            brush = Brush.horizontalGradient(
                                listOf(tint.copy(alpha = 0.72f), glowTint)
                            ),
                            size = Size(fillW, size.height),
                            cornerRadius = corner
                        )
                    }
                    for (q in 1..3) {
                        val nx = size.width * (q * 0.25f)
                        drawLine(
                            color = PixelColors.Base.copy(alpha = 0.75f),
                            start = Offset(nx, 0f),
                            end = Offset(nx, size.height),
                            strokeWidth = 2.dp.toPx()
                        )
                    }
                }
            }
            Spacer(Modifier.height(7.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = segment.from,
                    color = PixelColors.TextMuted,
                    fontFamily = DotoFontFamily,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.6.sp
                )
                Text(
                    text = continuity.totalEndLabel,
                    color = PixelColors.TextMuted,
                    fontFamily = DotoFontFamily,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.6.sp
                )
            }
        }
    }
}

@Composable
private fun AnimatedDotoCountdown(
    timerText: String,
    glowColor: Color
) {
    val style = TextStyle(
        color = PixelColors.TextMain,
        fontFamily = DotoFontFamily,
        fontSize = 46.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = 1.sp,
        shadow = Shadow(
            color = glowColor.copy(alpha = 0.55f),
            blurRadius = 20f
        )
    )
    Row(verticalAlignment = Alignment.CenterVertically) {
        timerText.forEachIndexed { index, ch ->
            if (ch == ':') {
                Text(
                    text = ":",
                    style = style.copy(color = glowColor),
                    maxLines = 1
                )
            } else {
                AnimatedContent(
                    targetState = ch,
                    transitionSpec = {
                        (fadeIn(tween(180)) + slideInVertically(tween(180)) { it / 3 }) togetherWith
                            (fadeOut(tween(140)) + slideOutVertically(tween(140)) { -it / 3 })
                    },
                    label = "digit_$index"
                ) { targetChar ->
                    Text(
                        text = targetChar.toString(),
                        style = style,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
fun SidebarQuickCard(
    queue: String,
    onChangeQueue: () -> Unit,
    onRefresh: () -> Unit,
    onShare: () -> Unit
) {
    val cardShape = RoundedCornerShape(14.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(PixelColors.GlassSurface)
            .border(1.dp, PixelColors.GlassBorder, cardShape)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "КЕРУВАННЯ",
                color = PixelColors.AccentLight,
                fontFamily = Jersey10FontFamily,
                fontSize = 15.5.sp,
                letterSpacing = 1.sp
            )
            Text(
                text = "Черга $queue",
                color = PixelColors.TextMain,
                fontFamily = DotoFontFamily,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.6.sp
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            QuickActionButton("Черга", modifier = Modifier.weight(1f), onClick = onChangeQueue)
            QuickActionButton("Оновити", modifier = Modifier.weight(1f), onClick = onRefresh)
            QuickActionButton(
                label = "Поділитися",
                modifier = Modifier.weight(1.15f),
                primary = true,
                icon = {
                    Icon(
                        imageVector = Icons.Default.Share,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(14.dp)
                    )
                },
                onClick = onShare
            )
        }
    }
}

@Composable
private fun QuickActionButton(
    label: String,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    icon: (@Composable () -> Unit)? = null,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(8.dp)
    Row(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(shape)
            .background(
                if (primary) {
                    Brush.horizontalGradient(
                        listOf(PixelColors.AccentPrimary, PixelColors.AccentPrimary.copy(alpha = 0.8f))
                    )
                } else {
                    Brush.horizontalGradient(listOf(PixelColors.CardSolid, PixelColors.CardSolid))
                }
            )
            .border(
                1.dp,
                if (primary) PixelColors.AccentLight.copy(alpha = 0.55f) else PixelColors.Border,
                shape
            )
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            icon()
            Spacer(Modifier.width(5.dp))
        }
        Text(
            text = label,
            color = if (primary) Color.White else PixelColors.TextMain,
            fontFamily = Jersey10FontFamily,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.6.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun countdownUntil(target: Instant, now: Instant): String {
    val seconds = (target.epochSecond - now.epochSecond).coerceAtLeast(0)
    val hours = seconds / 3600
    val minutes = (seconds % 3600) / 60
    val remainder = seconds % 60
    return "%02d:%02d:%02d".format(hours, minutes, remainder)
}
