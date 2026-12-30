package ir.taghziehoshmand.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.taghziehoshmand.app.core.Fa
import ir.taghziehoshmand.app.ui.theme.EmeraldBright
import ir.taghziehoshmand.app.ui.theme.EmeraldDeep
import ir.taghziehoshmand.app.ui.theme.Teal
import ir.taghziehoshmand.app.ui.theme.isAppDark
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * انتخابگر چرخشی مدرن (Wheel Picker) با افکت خط‌کش زمردی، اسنپ دقیق و ویبره لمسی.
 * امکان لمسِ دکمه ویرایش دقیق هم برای وارد کردن عدد دلخواه وجود دارد.
 */
@Composable
fun MetricWheelCard(
    title: String,
    unit: String,
    emoji: String,
    values: List<Double>,
    selectedValue: Double,
    onValueChange: (Double) -> Unit,
    formatValue: (Double) -> String = { v ->
        if (abs(v - v.roundToInt()) < 0.05) Fa.num(v.roundToInt()) else Fa.d(v, 1)
    },
    allowDecimalInput: Boolean = false,
    modifier: Modifier = Modifier,
    wheelHeight: Dp = 132.dp,
    testTagPrefix: String = "wheel"
) {
    val isDark = isAppDark()
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    val itemHeight = 44.dp
    val initialIdx = remember(values) {
        values.indices.minByOrNull { abs(values[it] - selectedValue) } ?: 0
    }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialIdx)
    val snapBehavior = rememberSnapFlingBehavior(lazyListState = listState)

    val centerIndex by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val visible = info.visibleItemsInfo
            if (visible.isEmpty()) initialIdx
            else {
                val vpCenter = (info.viewportStartOffset + info.viewportEndOffset) / 2
                visible.minByOrNull { abs((it.offset + it.size / 2) - vpCenter) }?.index ?: initialIdx
            }
        }
    }

    var lastNotifiedIdx by remember { mutableStateOf(initialIdx) }
    LaunchedEffect(centerIndex) {
        if (centerIndex in values.indices && centerIndex != lastNotifiedIdx) {
            lastNotifiedIdx = centerIndex
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onValueChange(values[centerIndex])
        }
    }

    // همگام‌سازی بیرونی (مثلاً از دیالوگ ورود دقیق)
    LaunchedEffect(selectedValue) {
        val targetIdx = values.indices.minByOrNull { abs(values[it] - selectedValue) } ?: return@LaunchedEffect
        if (targetIdx != centerIndex && !listState.isScrollInProgress) {
            lastNotifiedIdx = targetIdx
            listState.scrollToItem(targetIdx)
        }
    }

    var showManualDialog by remember { mutableStateOf(false) }

    val cardBg = if (isDark) Color(0xFF0E251E) else Color(0xFFF6FBF8)
    val lensBg = if (isDark) Teal.copy(alpha = 0.22f) else EmeraldBright.copy(alpha = 0.12f)
    val accentColor = if (isDark) Color(0xFF34D399) else EmeraldDeep

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = cardBg,
        border = BorderStroke(1.dp, Teal.copy(alpha = if (isDark) 0.35f else 0.22f)),
        shadowElevation = 1.dp,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(emoji, fontSize = 14.sp)
                    Spacer(Modifier.width(5.dp))
                    Text(
                        title,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Teal.copy(alpha = 0.12f),
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { showManualDialog = true }
                        .testTag("${testTagPrefix}_manual_btn")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Filled.Edit,
                            contentDescription = "ورود عددی $title",
                            tint = accentColor,
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(Modifier.width(3.dp))
                        Text(
                            unit,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = accentColor
                        )
                    }
                }
            }

            Spacer(Modifier.height(6.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(wheelHeight)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .testTag("${testTagPrefix}_wheel")
            ) {
                // خط‌کش ظریف طرفین برای حس ابزار دقیق
                Canvas(Modifier.fillMaxSize()) {
                    val midY = size.height / 2f
                    val tickColor = Teal.copy(alpha = 0.35f)
                    for (offsetStep in -3..3) {
                        val y = midY + offsetStep * 18f
                        val len = if (offsetStep == 0) 14f else 7f
                        drawLine(tickColor, Offset(8f, y), Offset(8f + len, y), strokeWidth = 2f)
                        drawLine(tickColor, Offset(size.width - 8f, y), Offset(size.width - 8f - len, y), strokeWidth = 2f)
                    }
                }

                // لنز برجسته روی مقدار انتخاب‌شده در مرکز
                Surface(
                    shape = RoundedCornerShape(13.dp),
                    color = lensBg,
                    border = BorderStroke(1.5.dp, accentColor.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp)
                        .height(itemHeight)
                ) {}

                LazyColumn(
                    state = listState,
                    flingBehavior = snapBehavior,
                    contentPadding = PaddingValues(vertical = (wheelHeight - itemHeight) / 2),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(values.size) { index ->
                        val dist = abs(index - centerIndex)
                        val isCenter = dist == 0
                        val itemAlpha = when (dist) {
                            0 -> 1f
                            1 -> 0.55f
                            else -> 0.25f
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(itemHeight)
                                .clickable {
                                    scope.launch { listState.animateScrollToItem(index) }
                                }
                                .alpha(itemAlpha),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = formatValue(values[index]),
                                    fontSize = if (isCenter) 22.sp else 16.sp,
                                    fontWeight = if (isCenter) FontWeight.ExtraBold else FontWeight.Medium,
                                    color = if (isCenter) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                                if (isCenter) {
                                    Spacer(Modifier.width(5.dp))
                                    Text(
                                        text = unit,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = accentColor.copy(alpha = 0.8f)
                                    )
                                }
                            }
                        }
                    }
                }

                // محوشدگی بالا و پایین برای عمق سه‌بعدی
                val fadeSurface = MaterialTheme.colorScheme.surface
                Box(
                    Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .height(30.dp)
                        .background(Brush.verticalGradient(listOf(fadeSurface, fadeSurface.copy(alpha = 0f))))
                )
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(30.dp)
                        .background(Brush.verticalGradient(listOf(fadeSurface.copy(alpha = 0f), fadeSurface)))
                )
            }
        }
    }

    if (showManualDialog) {
        val minV = values.first()
        val maxV = values.last()
        var text by remember {
            mutableStateOf(
                if (abs(selectedValue - selectedValue.roundToInt()) < 0.05) selectedValue.roundToInt().toString()
                else selectedValue.toString()
            )
        }
        AlertDialog(
            onDismissRequest = { showManualDialog = false },
            title = { Text("ورود دقیق $title") },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { raw ->
                        text = raw.filter { c -> c.isDigit() || (allowDecimalInput && c == '.') }.take(6)
                    },
                    label = { Text("$title ($unit)") },
                    singleLine = true,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                        keyboardType = if (allowDecimalInput) KeyboardType.Decimal else KeyboardType.Number
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val parsed = text.toDoubleOrNull()
                        if (parsed != null && parsed in minV..maxV) {
                            onValueChange(parsed)
                            val targetIdx = values.indices.minByOrNull { abs(values[it] - parsed) } ?: 0
                            scope.launch { listState.animateScrollToItem(targetIdx) }
                        }
                        showManualDialog = false
                    }
                ) { Text("تأیید", color = Teal, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showManualDialog = false }) { Text("انصراف") }
            }
        )
    }
}

/** کاشی لمسی نمایش سن/قد/وزن که با لمس آن انتخابگر چرخشی باز می‌شود */
@Composable
fun WheelMetricTile(
    label: String,
    valueText: String,
    unit: String,
    emoji: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
        border = BorderStroke(1.dp, Teal.copy(alpha = 0.28f)),
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable { onClick() }
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                "$emoji $label",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    valueText,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    unit,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 2.dp)
                )
            }
        }
    }
}

/** دیالوگ انتخابگر چرخشی برای ویرایش سریع سن، قد و وزن در پروفایل */
@Composable
fun MetricWheelPickerDialog(
    title: String,
    unit: String,
    emoji: String,
    values: List<Double>,
    initialValue: Double,
    formatValue: (Double) -> String,
    allowDecimalInput: Boolean,
    onConfirm: (Double) -> Unit,
    onDismiss: () -> Unit
) {
    var current by remember(initialValue) { mutableStateOf(initialValue) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("$emoji انتخاب $title") },
        text = {
            MetricWheelCard(
                title = title,
                unit = unit,
                emoji = emoji,
                values = values,
                selectedValue = current,
                onValueChange = { current = it },
                formatValue = formatValue,
                allowDecimalInput = allowDecimalInput,
                wheelHeight = 160.dp,
                testTagPrefix = "dialog_$title"
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(current) }) {
                Text("تأیید", color = Teal, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("انصراف") }
        }
    )
}
