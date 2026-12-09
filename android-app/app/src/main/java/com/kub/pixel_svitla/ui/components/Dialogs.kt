package com.kub.pixel_svitla.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kub.pixel_svitla.data.NotificationPreferences
import com.kub.pixel_svitla.data.ScheduleRepository
import com.kub.pixel_svitla.ui.theme.DotoFontFamily
import com.kub.pixel_svitla.ui.theme.Jersey10FontFamily
import com.kub.pixel_svitla.ui.theme.PixelColors

@Composable
private fun PixelSheetDragHandle() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp, bottom = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .width(44.dp)
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(PixelColors.SheetHandle)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueueSelectionDialog(
    selectedQueue: String,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val sheetShape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = sheetShape,
        containerColor = PixelColors.SheetBg,
        contentColor = PixelColors.TextMain,
        scrimColor = Color.Black.copy(alpha = 0.72f),
        contentWindowInsets = { WindowInsets(0) },
        dragHandle = { PixelSheetDragHandle() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, PixelColors.GlassBorder, sheetShape)
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "ХМЕЛЬНИЦЬКОБЛЕНЕРГО",
                        color = PixelColors.AccentLight,
                        fontFamily = Jersey10FontFamily,
                        fontSize = 15.5.sp,
                        letterSpacing = 1.sp
                    )
                    Text(
                        text = "Вибір черги",
                        color = PixelColors.TextMain,
                        fontFamily = Jersey10FontFamily,
                        fontSize = 23.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.6.sp
                    )
                }
                val closeShape = RoundedCornerShape(10.dp)
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(closeShape)
                        .background(PixelColors.PillDark)
                        .border(1.dp, PixelColors.Border, closeShape)
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Закрити", tint = PixelColors.TextMuted)
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                ScheduleRepository.QUEUE_IDS.chunked(2).forEach { rowQueues ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        rowQueues.forEach { queue ->
                            val selected = queue == selectedQueue
                            val optionShape = RoundedCornerShape(10.dp)
                            val borderColor by animateColorAsState(
                                targetValue = if (selected) PixelColors.AccentLight else PixelColors.Border,
                                animationSpec = tween(200),
                                label = "q_border_$queue"
                            )
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("queue_option_$queue")
                                    .clip(optionShape)
                                    .background(
                                        if (selected) {
                                            Brush.linearGradient(
                                                listOf(
                                                    PixelColors.AccentPrimary.copy(alpha = 0.38f),
                                                    PixelColors.AccentPrimary.copy(alpha = 0.16f)
                                                )
                                            )
                                        } else {
                                            Brush.linearGradient(listOf(PixelColors.PillDark, PixelColors.PillDark))
                                        }
                                    )
                                    .border(1.dp, borderColor, optionShape)
                                    .clickable(role = Role.Button) { onSelect(queue) }
                                    .padding(horizontal = 14.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                                ) {
                                    Text(
                                        text = "Черга",
                                        color = if (selected) PixelColors.AccentLight else PixelColors.TextMuted,
                                        fontFamily = Jersey10FontFamily,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium,
                                        letterSpacing = 0.6.sp
                                    )
                                    Text(
                                        text = queue,
                                        color = PixelColors.TextMain,
                                        fontFamily = DotoFontFamily,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 20.sp,
                                        letterSpacing = 0.6.sp
                                    )
                                }
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        tint = PixelColors.AccentLight,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationSettingsDialog(
    preferences: NotificationPreferences,
    lastSyncTimeText: String,
    onDismiss: () -> Unit,
    onChange: (Boolean, Boolean, Boolean) -> Unit,
    onForceSync: () -> Unit,
    onTest: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val sheetShape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = sheetShape,
        containerColor = PixelColors.SheetBg,
        contentColor = PixelColors.TextMain,
        scrimColor = Color.Black.copy(alpha = 0.72f),
        contentWindowInsets = { WindowInsets(0) },
        dragHandle = { PixelSheetDragHandle() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, PixelColors.GlassBorder, sheetShape)
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "СИСТЕМА ТА СПОВІЩЕННЯ",
                        color = PixelColors.AccentLight,
                        fontFamily = Jersey10FontFamily,
                        fontSize = 15.5.sp,
                        letterSpacing = 1.sp
                    )
                    Text(
                        text = "Налаштування",
                        color = PixelColors.TextMain,
                        fontFamily = Jersey10FontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 23.sp,
                        letterSpacing = 0.6.sp
                    )
                }
                val closeShape = RoundedCornerShape(10.dp)
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(closeShape)
                        .background(PixelColors.PillDark)
                        .border(1.dp, PixelColors.Border, closeShape)
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Закрити", tint = PixelColors.TextMuted)
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                NotificationSettingRow(
                    icon = Icons.Default.DateRange,
                    iconTint = PixelColors.AccentLight,
                    title = "Зміни графіка та розклад на завтра",
                    subtitle = "Публікація розкладу на наступний день і правки",
                    checked = preferences.scheduleChanges
                ) {
                    onChange(it, preferences.powerEvents, preferences.outageReminder)
                }
                NotificationSettingRow(
                    icon = Icons.Default.Bolt,
                    iconTint = PixelColors.PowerOnGlow,
                    title = "Вимкнення та ввімкнення світла",
                    subtitle = "Сповіщення в момент початку або завершення відключення",
                    checked = preferences.powerEvents
                ) {
                    onChange(preferences.scheduleChanges, it, preferences.outageReminder)
                }
                NotificationSettingRow(
                    icon = Icons.Default.Notifications,
                    iconTint = PixelColors.PowerOffGlow,
                    title = "Попередження за 15 хв до вимкнення",
                    subtitle = "Нагадування перед найближчим плановим відключенням",
                    checked = preferences.outageReminder
                ) {
                    onChange(preferences.scheduleChanges, preferences.powerEvents, it)
                }

                Text(
                    text = "Фонове оновлення графіка виконується Android у межах системного інтервалу (від 15 хв).",
                    color = PixelColors.TextMuted,
                    fontFamily = Jersey10FontFamily,
                    fontSize = 12.5.sp,
                    letterSpacing = 0.5.sp
                )

                val diagShape = RoundedCornerShape(10.dp)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(diagShape)
                        .background(PixelColors.PillDark)
                        .border(1.dp, PixelColors.Border, diagShape)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    DiagnosticsRow("Джерело даних", "Хмельницькобленерго · Pixel-Svitlo")
                    DiagnosticsRow("Остання синхронізація", lastSyncTimeText, dotoValue = true)
                    DiagnosticsRow("Версія додатка", "1.1.0", dotoValue = true)
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PixelDialogButton(
                    label = "Оновити зараз",
                    primary = false,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("settings_force_sync_button"),
                    onClick = onForceSync
                )
                PixelDialogButton(
                    label = "Тест сповіщення",
                    primary = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("settings_test_notify_button"),
                    onClick = onTest
                )
            }
        }
    }
}

@Composable
private fun DiagnosticsRow(
    label: String,
    value: String,
    dotoValue: Boolean = false
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = PixelColors.TextMuted,
            fontFamily = Jersey10FontFamily,
            fontSize = 12.5.sp,
            letterSpacing = 0.5.sp
        )
        Text(
            text = value,
            color = PixelColors.TextMain,
            fontFamily = if (dotoValue) DotoFontFamily else Jersey10FontFamily,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.5.sp
        )
    }
}

@Composable
private fun PixelDialogButton(
    label: String,
    primary: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val buttonShape = RoundedCornerShape(9.dp)
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(buttonShape)
            .background(
                if (primary) {
                    Brush.horizontalGradient(
                        listOf(PixelColors.AccentPrimary, PixelColors.AccentPrimary.copy(alpha = 0.82f))
                    )
                } else {
                    Brush.horizontalGradient(listOf(PixelColors.PillDark, PixelColors.PillDark))
                }
            )
            .border(
                1.dp,
                if (primary) PixelColors.AccentLight.copy(alpha = 0.55f) else PixelColors.Border,
                buttonShape
            )
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 13.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (primary) Color.White else PixelColors.AccentLight,
            fontFamily = Jersey10FontFamily,
            fontSize = 14.5.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.6.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun NotificationSettingRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val rowShape = RoundedCornerShape(10.dp)
    val rowBorder by animateColorAsState(
        targetValue = if (checked) PixelColors.BorderStrong else PixelColors.Border,
        animationSpec = tween(200),
        label = "setting_row_border"
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(rowShape)
            .background(PixelColors.PillDark)
            .border(1.dp, rowBorder, rowShape)
            .clickable(role = Role.Switch) { onCheckedChange(!checked) }
            .padding(horizontal = 13.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(11.dp)
    ) {
        val iconBoxShape = RoundedCornerShape(8.dp)
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(iconBoxShape)
                .background(iconTint.copy(alpha = 0.14f))
                .border(1.dp, iconTint.copy(alpha = 0.32f), iconBoxShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(19.dp))
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                color = PixelColors.TextMain,
                fontFamily = Jersey10FontFamily,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.5.sp
            )
            Text(
                text = subtitle,
                color = PixelColors.TextMuted,
                fontFamily = Jersey10FontFamily,
                fontSize = 12.5.sp,
                letterSpacing = 0.5.sp
            )
        }
        Spacer(Modifier.width(4.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = PixelColors.AccentPrimary,
                checkedBorderColor = PixelColors.AccentPrimary,
                uncheckedThumbColor = PixelColors.TextMuted,
                uncheckedTrackColor = PixelColors.CardHover,
                uncheckedBorderColor = PixelColors.Border
            )
        )
    }
}
