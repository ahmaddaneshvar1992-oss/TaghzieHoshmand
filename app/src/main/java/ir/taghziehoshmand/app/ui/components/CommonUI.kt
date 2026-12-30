package ir.taghziehoshmand.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.taghziehoshmand.app.ui.theme.BgDark
import ir.taghziehoshmand.app.ui.theme.Emerald
import ir.taghziehoshmand.app.ui.theme.EmeraldDeep
import ir.taghziehoshmand.app.ui.theme.EmeraldMint
import ir.taghziehoshmand.app.ui.theme.EmeraldSoft
import ir.taghziehoshmand.app.ui.theme.MintWashMid
import ir.taghziehoshmand.app.ui.theme.MintWashTop
import ir.taghziehoshmand.app.ui.theme.Teal
import ir.taghziehoshmand.app.ui.theme.TealDark

import ir.taghziehoshmand.app.ui.theme.isAppDark

/** پس‌زمینه ملایم نعنایی-سفید (در حالت روشن) و زمردی عمیق (در حالت تیره) */
@Composable
fun MintWashBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val isDark = isAppDark()
    val brush = if (isDark) {
        Brush.verticalGradient(listOf(Color(0xFF071913), Color(0xFF0A2018), BgDark))
    } else {
        Brush.verticalGradient(listOf(MintWashTop, MintWashMid, Color(0xFFFFFFFF)))
    }
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(brush),
        content = content
    )
}

/** هدر سبز زمردی گرادیان با انحنای پایین و پشتیبانی ایمن از StatusBar */
@Composable
fun CurvedHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    showBack: Boolean = false,
    onBack: () -> Unit = {},
    trailing: (@Composable () -> Unit)? = null
) {
    val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val headerHeight = topInset + if (subtitle != null) 108.dp else 88.dp

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(headerHeight)
    ) {
        Canvas(modifier = Modifier.fillMaxWidth().height(headerHeight)) {
            val path = Path().apply {
                moveTo(0f, 0f)
                lineTo(0f, size.height - 34f)
                quadraticTo(size.width / 2f, size.height + 24f, size.width, size.height - 34f)
                lineTo(size.width, 0f)
                close()
            }
            drawPath(
                path = path,
                brush = Brush.verticalGradient(
                    colors = listOf(EmeraldDeep, Emerald)
                )
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = topInset + 10.dp, start = 10.dp, end = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (showBack) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(44.dp)
                        .minimumInteractiveComponentSize()
                        .background(Color.White.copy(alpha = 0.16f), CircleShape)
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "بازگشت",
                        tint = Color.White
                    )
                }
            } else {
                Spacer(Modifier.width(44.dp))
            }
            Spacer(Modifier.weight(1f))
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.weight(4f, fill = false)
            ) {
                Text(
                    title,
                    color = Color.White,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (subtitle != null) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        subtitle,
                        color = Color(0xFFCDEEE2),
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            if (trailing != null) {
                Box(
                    Modifier.size(44.dp).minimumInteractiveComponentSize(),
                    contentAlignment = Alignment.Center
                ) { trailing() }
            } else {
                Spacer(Modifier.width(44.dp))
            }
        }
    }
}

/** کاراکتر جوانه سبز بامزه برای کارت‌های انگیزشی (مشابه طرح مرجع) */
@Composable
fun SproutMascot(modifier: Modifier = Modifier) {
    val isDark = isAppDark()
    val haloColors = if (isDark) {
        listOf(Color(0xFF144233), Color(0xFF0D2E23))
    } else {
        listOf(Color(0xFFCFF5DF), Color(0xFFE7FAEE))
    }
    Box(
        modifier = modifier
            .size(64.dp)
            .clip(CircleShape)
            .background(Brush.radialGradient(haloColors)),
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.size(44.dp)) {
            val w = size.width
            val h = size.height
            // ساقه و برگ‌های کوچک زیر
            drawLine(
                color = Color(0xFF15803D),
                start = Offset(w * 0.5f, h * 0.68f),
                end = Offset(w * 0.5f, h * 0.94f),
                strokeWidth = 5f,
                cap = StrokeCap.Round
            )
            val leftLeaf = Path().apply {
                moveTo(w * 0.5f, h * 0.84f)
                quadraticTo(w * 0.16f, h * 0.72f, w * 0.22f, h * 0.92f)
                quadraticTo(w * 0.38f, h * 0.96f, w * 0.5f, h * 0.86f)
                close()
            }
            val rightLeaf = Path().apply {
                moveTo(w * 0.5f, h * 0.84f)
                quadraticTo(w * 0.84f, h * 0.72f, w * 0.78f, h * 0.92f)
                quadraticTo(w * 0.62f, h * 0.96f, w * 0.5f, h * 0.86f)
                close()
            }
            drawPath(leftLeaf, color = Color(0xFF22C55E))
            drawPath(rightLeaf, color = Color(0xFF16A34A))

            // سر جوانه قطره‌ای‌شکل
            val head = Path().apply {
                moveTo(w * 0.5f, h * 0.08f)
                cubicTo(w * 0.86f, h * 0.32f, w * 0.84f, h * 0.74f, w * 0.5f, h * 0.74f)
                cubicTo(w * 0.16f, h * 0.74f, w * 0.14f, h * 0.32f, w * 0.5f, h * 0.08f)
                close()
            }
            drawPath(
                head,
                brush = Brush.verticalGradient(listOf(Color(0xFFBBF7D0), Color(0xFF6EE7B7)))
            )
            drawPath(head, color = Color(0xFF22C55E), style = Stroke(width = 2.5f))

            // چشم‌ها و لبخند
            drawCircle(color = Color(0xFF14532D), radius = 3.6f, center = Offset(w * 0.40f, h * 0.48f))
            drawCircle(color = Color(0xFF14532D), radius = 3.6f, center = Offset(w * 0.60f, h * 0.48f))
            drawCircle(color = Color(0x66FB7185), radius = 4.2f, center = Offset(w * 0.33f, h * 0.55f))
            drawCircle(color = Color(0x66FB7185), radius = 4.2f, center = Offset(w * 0.67f, h * 0.55f))
            drawArc(
                color = Color(0xFF14532D),
                startAngle = 20f,
                sweepAngle = 140f,
                useCenter = false,
                topLeft = Offset(w * 0.43f, h * 0.51f),
                size = Size(w * 0.14f, h * 0.10f),
                style = Stroke(width = 2.5f, cap = StrokeCap.Round)
            )
        }
    }
}

/** کارت آماری سفید با حاشیه ظریف نعنایی */
@Composable
fun InfoStatCard(
    label: String,
    value: String,
    emoji: String,
    modifier: Modifier = Modifier,
    note: String? = null,
    onClick: (() -> Unit)? = null
) {
    Card(
        modifier = modifier
            .heightIn(min = 110.dp)
            .clip(RoundedCornerShape(22.dp))
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier.padding(10.dp).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                Text(
                    value,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Spacer(Modifier.width(6.dp))
                Text(emoji, fontSize = 20.sp)
            }
            if (note != null) {
                Spacer(Modifier.height(2.dp))
                Text(
                    note,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/** کارت اقدام سریع داشبورد */
@Composable
fun QuickActionCard(
    label: String,
    emoji: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .heightIn(min = 96.dp)
            .clip(RoundedCornerShape(20.dp))
            .clickable { onClick() },
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text(emoji, fontSize = 20.sp)
            }
            Spacer(Modifier.height(6.dp))
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** فیلد ورودی استاندارد برنامه */
@Composable
fun FaTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Text,
    trailing: (@Composable () -> Unit)? = null,
    singleLine: Boolean = true,
    minLines: Int = 1
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        modifier = modifier.fillMaxWidth(),
        textStyle = LocalTextStyle.current.copy(textDirection = TextDirection.Content),
        keyboardOptions = KeyboardOptions(
            keyboardType = keyboardType,
            hintLocales = if (keyboardType == KeyboardType.Text) LocaleList("fa") else LocaleList.Empty
        ),
        trailingIcon = trailing,
        singleLine = singleLine,
        minLines = minLines,
        shape = RoundedCornerShape(16.dp),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surface,
            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
            focusedIndicatorColor = Teal,
            unfocusedIndicatorColor = MaterialTheme.colorScheme.outline
        )
    )
}

/** عنوان بخش با خط زمردی زیر آن */
@Composable
fun SectionTitle(title: String, modifier: Modifier = Modifier, trailing: (@Composable () -> Unit)? = null) {
    Row(
        modifier = modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground)
            Box(
                Modifier
                    .padding(top = 4.dp)
                    .width(56.dp)
                    .height(3.dp)
                    .background(Brush.horizontalGradient(listOf(EmeraldMint, Teal.copy(alpha = 0.25f))), RoundedCornerShape(2.dp))
            )
        }
        trailing?.invoke()
    }
}

/** حالت خالی */
@Composable
fun EmptyState(text: String, emoji: String = "🍽", modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth().padding(vertical = 24.dp, horizontal = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier
                .size(68.dp)
                .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(22.dp)),
            contentAlignment = Alignment.Center
        ) {
            Text(emoji, fontSize = 34.sp)
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

/** دکمه کپسولی/گرد اصلی برنامه با گرادیان سبز زمردی */
@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    emoji: String? = null,
    container: Color = Emerald
) {
    val endColor = if (container == Emerald || container == Teal) TealDark else container.copy(alpha = 0.85f)
    val shape = RoundedCornerShape(24.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .heightIn(min = 52.dp)
            .then(
                if (enabled) Modifier.shadow(elevation = 4.dp, shape = shape, ambientColor = container, spotColor = container)
                else Modifier
            )
            .clip(shape)
            .background(
                brush = Brush.horizontalGradient(
                    colors = if (enabled) listOf(container, endColor)
                    else listOf(container.copy(alpha = 0.4f), container.copy(alpha = 0.35f))
                ),
                shape = shape
            )
            .clickable(enabled = enabled) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            if (emoji != null) {
                Text(emoji, fontSize = 18.sp)
                Spacer(Modifier.width(6.dp))
            }
            Text(
                text,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 14.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
        }
    }
}
