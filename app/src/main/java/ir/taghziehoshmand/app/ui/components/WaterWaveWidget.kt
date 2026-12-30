package ir.taghziehoshmand.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.taghziehoshmand.app.core.Fa
import ir.taghziehoshmand.app.ui.theme.BlueWater
import ir.taghziehoshmand.app.ui.theme.EmeraldBright
import ir.taghziehoshmand.app.ui.theme.Teal
import ir.taghziehoshmand.app.ui.theme.TealGlow
import ir.taghziehoshmand.app.ui.theme.isAppDark
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

private val AquaLight = Color(0xFF38BDF8)
private val AquaDeep = Color(0xFF0284C7)
private val AquaCrest = Color(0xFFBAE6FD)

private data class BubbleSpec(
    val xFraction: Float,
    val phaseOffset: Float,
    val speedScale: Float,
    val radiusDp: Float,
    val swayAmplitude: Float
)

private val DefaultBubbles = listOf(
    BubbleSpec(0.18f, 0.05f, 1.0f, 3.2f, 5f),
    BubbleSpec(0.32f, 0.42f, 1.25f, 2.4f, 4f),
    BubbleSpec(0.47f, 0.78f, 0.9f, 4.0f, 6f),
    BubbleSpec(0.64f, 0.22f, 1.15f, 2.8f, 5f),
    BubbleSpec(0.79f, 0.61f, 1.05f, 3.4f, 4f),
    BubbleSpec(0.55f, 0.91f, 1.35f, 2.1f, 3.5f)
)

/**
 * مخزن کروی آب با انیمیشن موج دو‌لایه، حباب‌های صعودی، موج ضربه‌ای هنگام ثبت لیوان
 * و بازخورد لمسی (Haptic + Tap Slosh).
 */
@Composable
fun WaterWaveOrb(
    totalMl: Int,
    goalMl: Int,
    splashEventId: Int,
    lastAddedMl: Int,
    modifier: Modifier = Modifier,
    size: Dp = 232.dp
) {
    val isDark = isAppDark()
    val haptic = LocalHapticFeedback.current
    var tapSloshId by remember { mutableIntStateOf(0) }

    val rawProgress = (totalMl.toFloat() / goalMl.coerceAtLeast(1)).coerceIn(0f, 1f)
    val pct = ((totalMl * 100f) / goalMl.coerceAtLeast(1)).roundToInt().coerceIn(0, 999)
    val goalReached = totalMl >= goalMl && goalMl > 0

    val animatedFill by animateFloatAsState(
        targetValue = rawProgress,
        animationSpec = spring(
            dampingRatio = 0.66f,
            stiffness = 130f
        ),
        label = "waterOrbFill"
    )

    val infinite = rememberInfiniteTransition(label = "waterOrbWaves")
    val frontPhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "frontWavePhase"
    )
    val backPhase by infinite.animateFloat(
        initialValue = (2f * PI).toFloat(),
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "backWavePhase"
    )
    val bubbleTime by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "bubbleTime"
    )

    val surgeAnim = remember { Animatable(0f) }
    val rippleAnim = remember { Animatable(0f) }
    val orbScale = remember { Animatable(1f) }
    val deltaBadgeAnim = remember { Animatable(0f) }

    LaunchedEffect(splashEventId, tapSloshId) {
        if (splashEventId == 0 && tapSloshId == 0) return@LaunchedEffect
        launch {
            surgeAnim.snapTo(1f)
            surgeAnim.animateTo(0f, tween(durationMillis = 1200, easing = FastOutSlowInEasing))
        }
        launch {
            rippleAnim.snapTo(0f)
            rippleAnim.animateTo(1f, tween(durationMillis = 820, easing = FastOutSlowInEasing))
        }
        launch {
            orbScale.snapTo(1.045f)
            orbScale.animateTo(
                1f,
                spring(dampingRatio = 0.48f, stiffness = 340f)
            )
        }
        if (splashEventId > 0 && lastAddedMl > 0) {
            launch {
                deltaBadgeAnim.snapTo(0f)
                deltaBadgeAnim.animateTo(1f, tween(durationMillis = 1350, easing = FastOutSlowInEasing))
            }
        }
    }

    val surfaceColor = MaterialTheme.colorScheme.surface
    val trackColor = MaterialTheme.colorScheme.outline.copy(alpha = if (isDark) 0.35f else 0.28f)
    val waterGradTop = if (goalReached) TealGlow else AquaLight
    val waterGradMid = if (goalReached) Teal else BlueWater
    val waterGradBottom = if (goalReached) EmeraldBright else AquaDeep

    Box(
        modifier = modifier
            .size(size + 28.dp),
        contentAlignment = Alignment.Center
    ) {
        // هاله بیرونی هنگام ثبت آب
        Canvas(modifier = Modifier.fillMaxSize()) {
            val ripple = rippleAnim.value
            if (ripple > 0f && ripple < 1f) {
                val baseR = (size.toPx() / 2f)
                val expand1 = baseR + (14.dp.toPx() * ripple)
                drawCircle(
                    color = (if (goalReached) TealGlow else AquaLight).copy(alpha = (1f - ripple) * 0.45f),
                    radius = expand1,
                    style = Stroke(width = (4.dp.toPx() * (1f - ripple)).coerceAtLeast(1f))
                )
                if (ripple > 0.18f) {
                    val r2 = ((ripple - 0.18f) / 0.82f).coerceIn(0f, 1f)
                    val expand2 = baseR + (18.dp.toPx() * r2)
                    drawCircle(
                        color = AquaCrest.copy(alpha = (1f - r2) * 0.32f),
                        radius = expand2,
                        style = Stroke(width = (2.5.dp.toPx() * (1f - r2)).coerceAtLeast(0.8f))
                    )
                }
            }
        }

        // مخزن کروی با موج زنده
        Box(
            modifier = Modifier
                .size(size)
                .scale(orbScale.value)
                .clip(CircleShape)
                .background(surfaceColor)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    tapSloshId++
                }
                .testTag("water_wave_orb"),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = this.size.width
                val h = this.size.height
                val strokeW = 10.dp.toPx()
                val innerInset = strokeW + 4.dp.toPx()
                val innerCirclePath = Path().apply {
                    addOval(
                        androidx.compose.ui.geometry.Rect(
                            left = innerInset,
                            top = innerInset,
                            right = w - innerInset,
                            bottom = h - innerInset
                        )
                    )
                }

                // زمینه داخلی مخزن
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = if (isDark) {
                            listOf(Color(0xFF0E2936), Color(0xFF081A22))
                        } else {
                            listOf(Color(0xFFF0F9FF), Color(0xFFE0F2FE))
                        }
                    ),
                    radius = (w / 2f) - innerInset
                )

                val effectiveFill = animatedFill.coerceIn(0f, 1f)
                val surge = surgeAnim.value
                val baseAmp = if (effectiveFill <= 0.01f) 3.dp.toPx() else 6.5.dp.toPx()
                val dynamicAmp = baseAmp + (surge * 11.dp.toPx())

                // ارتفاع سطح آب از پایین به بالا
                val waterTopY = (h - innerInset) - ((h - innerInset * 2f) * effectiveFill)

                clipPath(innerCirclePath) {
                    if (effectiveFill > 0.005f || surge > 0.05f) {
                        val safeTopY = waterTopY.coerceIn(innerInset - dynamicAmp, h - innerInset + dynamicAmp)

                        // موج عقبی (عمق سه‌بعدی)
                        val backPath = Path().apply {
                            moveTo(0f, h)
                            lineTo(0f, safeTopY)
                            var x = 0f
                            val step = 6f
                            while (x <= w + step) {
                                val nx = x / w
                                val y = safeTopY +
                                    sin((nx * 2.2 * PI + backPhase).toDouble()).toFloat() * (dynamicAmp * 0.78f) +
                                    sin((nx * 4.0 * PI - frontPhase).toDouble()).toFloat() * (surge * 3.5.dp.toPx())
                                lineTo(x, y)
                                x += step
                            }
                            lineTo(w, h)
                            close()
                        }
                        drawPath(
                            path = backPath,
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    waterGradTop.copy(alpha = 0.42f),
                                    waterGradMid.copy(alpha = 0.48f)
                                ),
                                startY = safeTopY - dynamicAmp,
                                endY = h
                            )
                        )

                        // موج جلویی اصلی
                        val frontPath = Path().apply {
                            moveTo(0f, h)
                            lineTo(0f, safeTopY)
                            var x = 0f
                            val step = 5f
                            while (x <= w + step) {
                                val nx = x / w
                                val y = safeTopY +
                                    sin((nx * 2.5 * PI + frontPhase).toDouble()).toFloat() * dynamicAmp +
                                    sin((nx * 5.0 * PI + backPhase).toDouble()).toFloat() * (surge * 4.dp.toPx())
                                lineTo(x, y)
                                x += step
                            }
                            lineTo(w, h)
                            close()
                        }
                        drawPath(
                            path = frontPath,
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    waterGradTop.copy(alpha = 0.90f),
                                    waterGradMid.copy(alpha = 0.94f),
                                    waterGradBottom
                                ),
                                startY = safeTopY - dynamicAmp,
                                endY = h
                            )
                        )

                        // خط درخشان تاج موج
                        val crestPath = Path().apply {
                            var x = 0f
                            val step = 5f
                            var started = false
                            while (x <= w + step) {
                                val nx = x / w
                                val y = safeTopY +
                                    sin((nx * 2.5 * PI + frontPhase).toDouble()).toFloat() * dynamicAmp +
                                    sin((nx * 5.0 * PI + backPhase).toDouble()).toFloat() * (surge * 4.dp.toPx())
                                if (!started) {
                                    moveTo(x, y)
                                    started = true
                                } else {
                                    lineTo(x, y)
                                }
                                x += step
                            }
                        }
                        drawPath(
                            path = crestPath,
                            color = Color.White.copy(alpha = 0.55f + surge * 0.25f),
                            style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round)
                        )

                        // حباب‌های صعودی داخل آب
                        val waterHeightPx = (h - innerInset - safeTopY).coerceAtLeast(0f)
                        if (waterHeightPx > 18.dp.toPx()) {
                            DefaultBubbles.forEach { b ->
                                val progress = (bubbleTime * b.speedScale + b.phaseOffset) % 1f
                                val by = (h - innerInset) - progress * (waterHeightPx - 8.dp.toPx())
                                val sway = sin((progress * 3.0 * PI + b.phaseOffset * 6.0)).toFloat() * b.swayAmplitude.dp.toPx()
                                val bx = w * b.xFraction + sway
                                val alpha = (1f - progress) * (0.48f + surge * 0.35f)
                                if (by > safeTopY + 4.dp.toPx()) {
                                    drawCircle(
                                        color = Color.White.copy(alpha = alpha.coerceIn(0f, 0.85f)),
                                        radius = b.radiusDp.dp.toPx() * (1f + surge * 0.3f),
                                        center = Offset(bx, by)
                                    )
                                }
                            }
                        }

                        // موج ضربه‌ای افقی روی سطح آب هنگام ثبت لیوان
                        if (surge > 0.05f) {
                            drawOval(
                                color = Color.White.copy(alpha = surge * 0.45f),
                                topLeft = Offset(w * 0.24f, safeTopY - 4.dp.toPx()),
                                size = Size(w * 0.52f, 8.dp.toPx()),
                                style = Stroke(width = 2.dp.toPx())
                            )
                        }
                    }

                    // انعکاس شیشه‌ای ظریف گوشه بالا-چپ
                    drawArc(
                        color = Color.White.copy(alpha = if (isDark) 0.14f else 0.45f),
                        startAngle = 205f,
                        sweepAngle = 62f,
                        useCenter = false,
                        topLeft = Offset(innerInset + 10.dp.toPx(), innerInset + 10.dp.toPx()),
                        size = Size(w - (innerInset + 10.dp.toPx()) * 2f, h - (innerInset + 10.dp.toPx()) * 2f),
                        style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
                    )
                }

                // رینگ پیشرفت بیرونی
                val ringRectOffset = strokeW / 2f
                val ringSize = Size(w - strokeW, h - strokeW)
                drawArc(
                    color = trackColor,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = Offset(ringRectOffset, ringRectOffset),
                    size = ringSize,
                    style = Stroke(width = strokeW, cap = StrokeCap.Round)
                )
                if (effectiveFill > 0.005f) {
                    drawArc(
                        brush = Brush.sweepGradient(
                            colors = if (goalReached) listOf(Teal, TealGlow, EmeraldBright, Teal)
                            else listOf(AquaLight, BlueWater, TealGlow, AquaLight)
                        ),
                        startAngle = -90f,
                        sweepAngle = 360f * effectiveFill,
                        useCenter = false,
                        topLeft = Offset(ringRectOffset, ringRectOffset),
                        size = ringSize,
                        style = Stroke(width = strokeW, cap = StrokeCap.Round)
                    )
                }
            }

            // کپسول اطلاعات خوانا در مرکز مخزن
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = if (isDark) 0.80f else 0.84f),
                border = BorderStroke(1.dp, (if (goalReached) Teal else BlueWater).copy(alpha = 0.25f)),
                shadowElevation = 2.dp
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(if (goalReached) "🎉" else "💧", fontSize = 22.sp)
                    Text(
                        Fa.num(totalMl),
                        fontSize = 24.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        "از ${Fa.num(goalMl)} میلی‌لیتر",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        if (goalReached) "${Fa.num(pct)}٪ • کامل شد" else "${Fa.num(pct)}٪",
                        fontSize = 12.sp,
                        color = if (goalReached) Teal else BlueWater,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // بج شناور «+۲۵۰ میلی‌لیتر 💧» هنگام افزودن آب
        val badgeProgress = deltaBadgeAnim.value
        if (badgeProgress > 0f && badgeProgress < 1f && lastAddedMl > 0) {
            val alpha = when {
                badgeProgress < 0.18f -> badgeProgress / 0.18f
                badgeProgress > 0.72f -> (1f - badgeProgress) / 0.28f
                else -> 1f
            }.coerceIn(0f, 1f)
            Surface(
                shape = RoundedCornerShape(50),
                color = if (goalReached) EmeraldBright else BlueWater,
                shadowElevation = 6.dp,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .offset { IntOffset(0, (44.dp.toPx() * (1f - badgeProgress)).roundToInt()) }
                    .graphicsLayer { this.alpha = alpha }
            ) {
                Text(
                    text = "+${Fa.num(lastAddedMl)} ml 💧",
                    color = Color.White,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                )
            }
        }
    }
}

/**
 * ویجت تعاملی مصرف آب در داشبورد خانه:
 * دارای پس‌زمینه موج‌دار زنده متناسب با پیشرفت امروز، نمایشگر لیوان‌ها و دکمه ثبت سریع «+ ۱ لیوان».
 */
@Composable
fun DashboardWaterWaveCard(
    totalMl: Int,
    goalMl: Int,
    onQuickAddGlass: () -> Unit,
    onOpenWaterScreen: () -> Unit,
    modifier: Modifier = Modifier,
    locked: Boolean = false
) {
    val isDark = isAppDark()
    val haptic = LocalHapticFeedback.current
    var splashId by remember { mutableIntStateOf(0) }

    val safeGoal = goalMl.coerceAtLeast(1)
    val rawProgress = (totalMl.toFloat() / safeGoal).coerceIn(0f, 1f)
    val pct = ((totalMl * 100f) / safeGoal).roundToInt().coerceIn(0, 999)
    val goalReached = totalMl >= safeGoal
    val glassesDone = (totalMl / 250).coerceAtLeast(0)
    val glassesGoal = ((safeGoal + 249) / 250).coerceIn(1, 14)

    val animFill by animateFloatAsState(
        targetValue = rawProgress,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 140f),
        label = "dashWaterFill"
    )

    val infinite = rememberInfiniteTransition(label = "dashWaterWave")
    val phase1 by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(2900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "dashPhase1"
    )
    val phase2 by infinite.animateFloat(
        initialValue = (2f * PI).toFloat(),
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(4100, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "dashPhase2"
    )

    val surgeAnim = remember { Animatable(0f) }
    val rippleAnim = remember { Animatable(0f) }
    val plusFloatAnim = remember { Animatable(0f) }
    val btnInteraction = remember { MutableInteractionSource() }
    val btnPressed by btnInteraction.collectIsPressedAsState()
    val btnScale by animateFloatAsState(
        targetValue = if (btnPressed) 0.92f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 450f),
        label = "dashWaterBtnScale"
    )

    LaunchedEffect(splashId) {
        if (splashId == 0) return@LaunchedEffect
        launch {
            surgeAnim.snapTo(1f)
            surgeAnim.animateTo(0f, tween(1100, easing = FastOutSlowInEasing))
        }
        launch {
            rippleAnim.snapTo(0f)
            rippleAnim.animateTo(1f, tween(760, easing = FastOutSlowInEasing))
        }
        launch {
            plusFloatAnim.snapTo(0f)
            plusFloatAnim.animateTo(1f, tween(1150, easing = FastOutSlowInEasing))
        }
    }

    val accent = if (goalReached) Teal else BlueWater

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 3.dp,
        border = BorderStroke(1.dp, accent.copy(alpha = if (isDark) 0.42f else 0.28f)),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .clickable { onOpenWaterScreen() }
            .testTag("dashboard_water_wave_widget")
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            // پس‌زمینه موج زنده در انتهای کارت
            Canvas(modifier = Modifier.matchParentSize()) {
                val w = size.width
                val h = size.height
                val surge = surgeAnim.value
                val amp = 4.5.dp.toPx() + surge * 9.dp.toPx()
                // ارتفاع آب از پایین کارت (حداقل کمی موج تزئینی در پایین دیده شود)
                val fillBand = (0.14f + animFill * 0.78f).coerceIn(0.14f, 0.94f)
                val surfaceY = h * (1f - fillBand)

                val backWave = Path().apply {
                    moveTo(0f, h)
                    var x = 0f
                    val step = 8f
                    while (x <= w + step) {
                        val nx = x / w
                        val y = surfaceY + sin((nx * 2.4 * PI + phase2).toDouble()).toFloat() * (amp * 0.8f)
                        lineTo(x, y)
                        x += step
                    }
                    lineTo(w, h)
                    close()
                }
                drawPath(
                    path = backWave,
                    color = AquaLight.copy(alpha = if (isDark) 0.14f else 0.12f)
                )

                val frontWave = Path().apply {
                    moveTo(0f, h)
                    var x = 0f
                    val step = 7f
                    while (x <= w + step) {
                        val nx = x / w
                        val y = surfaceY + sin((nx * 2.8 * PI + phase1).toDouble()).toFloat() * amp
                        lineTo(x, y)
                        x += step
                    }
                    lineTo(w, h)
                    close()
                }
                drawPath(
                    path = frontWave,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            accent.copy(alpha = if (isDark) 0.26f else 0.18f),
                            AquaDeep.copy(alpha = if (isDark) 0.30f else 0.22f)
                        ),
                        startY = surfaceY,
                        endY = h
                    )
                )

                val ripple = rippleAnim.value
                if (ripple > 0f && ripple < 1f) {
                    drawCircle(
                        color = AquaLight.copy(alpha = (1f - ripple) * 0.35f),
                        radius = 22.dp.toPx() + 95.dp.toPx() * ripple,
                        center = Offset(w * 0.18f, h * 0.5f),
                        style = Stroke(width = 3.dp.toPx() * (1f - ripple))
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // آیکون دایره‌ای با بج درصد
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                if (goalReached) listOf(Teal, EmeraldBright)
                                else listOf(AquaLight, BlueWater)
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Filled.WaterDrop,
                        contentDescription = "مصرف آب",
                        tint = Color.White,
                        modifier = Modifier.size(26.dp)
                    )
                }

                Spacer(Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "مصرف آب امروز",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.width(6.dp))
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = accent.copy(alpha = 0.16f)
                        ) {
                            Text(
                                "${Fa.num(pct)}٪",
                                color = accent,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }

                    Spacer(Modifier.height(3.dp))
                    Text(
                        "${Fa.num(totalMl)} از ${Fa.num(safeGoal)} میلی‌لیتر • ${Fa.num(glassesDone)} لیوان",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(Modifier.height(7.dp))
                    // ردیف قطرات کوچک وضعیت لیوان‌ها (حداکثر ۸ قطره)
                    val dotsCount = glassesGoal.coerceAtMost(8)
                    val filledDots = ((rawProgress * dotsCount).roundToInt()).coerceIn(0, dotsCount)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        repeat(dotsCount) { idx ->
                            val active = idx < filledDots
                            Box(
                                modifier = Modifier
                                    .width(16.dp)
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(
                                        if (active) accent else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                                    )
                            )
                        }
                    }
                }

                Spacer(Modifier.width(8.dp))

                // دکمه ثبت سریع یک لیوان آب مستقیم روی ویجت (یا دکمه قفل پس از پایان مهلت ۲ روزه)
                Box(contentAlignment = Alignment.Center) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (locked) Color(0xFFDC2626) else accent,
                        shadowElevation = 3.dp,
                        modifier = Modifier
                            .scale(btnScale)
                            .heightIn(min = 48.dp)
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable(
                                interactionSource = btnInteraction,
                                indication = null
                            ) {
                                if (locked) {
                                    onQuickAddGlass()
                                } else {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    splashId++
                                    onQuickAddGlass()
                                }
                            }
                            .testTag("dashboard_water_quick_add")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                if (locked) Icons.Filled.Lock else Icons.Filled.Add,
                                contentDescription = if (locked) "ثبت آب نیازمند خرید اشتراک است" else "افزودن یک لیوان آب",
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                if (locked) "خرید" else "لیوان 💧",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    val pf = plusFloatAnim.value
                    if (pf > 0f && pf < 1f) {
                        val alpha = if (pf < 0.25f) pf / 0.25f else (1f - pf) / 0.75f
                        Text(
                            "+۲۵۰ ml",
                            color = accent,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier
                                .offset { IntOffset(0, (-28.dp.toPx() * pf - 16.dp.toPx()).roundToInt()) }
                                .graphicsLayer { this.alpha = alpha.coerceIn(0f, 1f) }
                        )
                    }
                }
            }
        }
    }
}

/**
 * پس‌زمینه موج ملایم قابل استفاده روی کاشی کوچک آب در داشبورد.
 */
@Composable
fun MiniWaterWaveBackdrop(
    progress: Float,
    modifier: Modifier = Modifier
) {
    val animFill by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 150f),
        label = "miniWaterFill"
    )
    val infinite = rememberInfiniteTransition(label = "miniWaterWave")
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(2800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "miniWavePhase"
    )

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val band = (0.16f + animFill * 0.55f).coerceIn(0.16f, 0.72f)
        val topY = h * (1f - band)
        val amp = 4.dp.toPx()
        val path = Path().apply {
            moveTo(0f, h)
            var x = 0f
            val step = 8f
            while (x <= w + step) {
                val nx = x / w
                val y = topY + sin((nx * 2.2 * PI + phase).toDouble()).toFloat() * amp
                lineTo(x, y)
                x += step
            }
            lineTo(w, h)
            close()
        }
        drawPath(
            path = path,
            color = BlueWater.copy(alpha = 0.14f)
        )
    }
}
