package ir.taghziehoshmand.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier

/**
 * نمایش فوری محتوا بدون تأخیر و پرش.
 */
@Composable
fun rememberEntranceVisible(): Boolean = true

/**
 * کانتینر سبک برای بخش‌های صفحه؛ بدون تأخیر پله‌ای تا پیمایش و جابه‌جایی صفحات سریع باشد.
 */
@Composable
fun StaggeredFadeSlide(
    visible: Boolean,
    index: Int = 0,
    stepDelayMs: Int = 0,
    maxStaggerSteps: Int = 0,
    durationMs: Int = 140,
    slideDivisor: Int = 12,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    if (visible) {
        androidx.compose.foundation.layout.Box(modifier = modifier) {
            content()
        }
    }
}

/**
 * انیمیشن باز و بسته شدن نرم (Fade + Vertical Slide + Expand/Shrink)
 * برای بنرهای شرطی، پیام‌های فرم، خطاها و اعلان‌های ذخیره.
 */
@Composable
fun AnimatedFormSection(
    visible: Boolean,
    modifier: Modifier = Modifier,
    durationMs: Int = 150,
    content: @Composable () -> Unit
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(durationMs, easing = FastOutSlowInEasing)) +
            expandVertically(
                animationSpec = tween(durationMs, easing = FastOutSlowInEasing)
            ),
        exit = fadeOut(tween(110, easing = FastOutSlowInEasing)) +
            shrinkVertically(tween(120, easing = FastOutSlowInEasing)),
        modifier = modifier
    ) {
        content()
    }
}

/**
 * انیمیشن سریع و روان برای مراحل فرم‌ها و زبانه‌ها.
 */
fun directionalFadeSlideSpec(
    forward: Boolean,
    isRtl: Boolean = true,
    durationMs: Int = 160
): ContentTransform {
    val enterSign = when {
        forward && isRtl -> -1
        forward && !isRtl -> 1
        !forward && isRtl -> 1
        else -> -1
    }
    val exitSign = -enterSign

    val enter = fadeIn(tween(durationMs, easing = FastOutSlowInEasing)) +
        slideInHorizontally(tween(durationMs, easing = FastOutSlowInEasing)) { w ->
            enterSign * minOf(w / 10, 32).coerceAtLeast(12)
        }
    val exit = fadeOut(tween((durationMs * 0.7f).toInt(), easing = FastOutSlowInEasing))
    return ContentTransform(
        targetContentEnter = enter,
        initialContentExit = exit,
        sizeTransform = SizeTransform(clip = false)
    )
}

/**
 * انیمیشن سریع تغییر متن یا پیام.
 */
fun softContentFadeSlideSpec(durationMs: Int = 150): ContentTransform {
    val enter = fadeIn(tween(durationMs, easing = FastOutSlowInEasing))
    val exit = fadeOut(tween(110, easing = FastOutSlowInEasing))
    return ContentTransform(
        targetContentEnter = enter,
        initialContentExit = exit,
        sizeTransform = SizeTransform(clip = false)
    )
}
