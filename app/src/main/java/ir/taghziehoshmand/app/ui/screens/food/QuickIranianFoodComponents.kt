package ir.taghziehoshmand.app.ui.screens.food

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.taghziehoshmand.app.core.Fa
import ir.taghziehoshmand.app.core.IranianFoodQuickHelper
import ir.taghziehoshmand.app.core.PortionEstimator
import ir.taghziehoshmand.app.data.model.Food
import ir.taghziehoshmand.app.data.model.MealType
import ir.taghziehoshmand.app.data.repo.FoodCatalog
import ir.taghziehoshmand.app.ui.components.FaTextField
import ir.taghziehoshmand.app.ui.components.PrimaryButton
import ir.taghziehoshmand.app.ui.theme.Amber
import ir.taghziehoshmand.app.ui.theme.EmeraldBright
import ir.taghziehoshmand.app.ui.theme.PurpleMacro
import ir.taghziehoshmand.app.ui.theme.Teal
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * کارت جستجوی فوری و ثبت سریع اقلام غذایی رایج ایرانی در صفحه ثبت وعده‌ها:
 * - جستجوی زنده با پشتیبانی از مترادف‌های فارسی
 * - نمایش کالری خودکار هر سهم استاندارد و دکمه ثبت یک‌لمسی
 * - پیشنهاد اقلام رایج ایرانی متناسب با وعده انتخاب‌شده
 */
@Composable
fun QuickIranianFoodSearchCard(
    pool: List<Food>,
    selectedMeal: Int,
    lastLoggedFeedback: String?,
    onQuickAdd: (Food, Double) -> Unit,
    onOpenPortionSheet: (Food) -> Unit,
    onOpenFullSearch: (String) -> Unit,
    onOpenScanner: () -> Unit,
    onDismissFeedback: () -> Unit
) {
    var query by remember { mutableStateOf("") }

    val iranianCommon = remember(pool, selectedMeal) {
        IranianFoodQuickHelper.commonIranianForMeal(pool, selectedMeal, limit = 12)
    }

    val searchMatches = remember(pool, query) {
        if (query.isBlank()) emptyList()
        else IranianFoodQuickHelper.searchFoods(pool, query, limit = 8)
    }

    LaunchedEffect(lastLoggedFeedback) {
        if (lastLoggedFeedback != null) {
            delay(2800)
            onDismissFeedback()
        }
    }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, Teal.copy(alpha = 0.28f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Teal.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text("🇮🇷", fontSize = 18.sp)
                }
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        "جستجو و ثبت سریع غذای ایرانی",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        "با محاسبه خودکار کالری برای ${MealType.names[selectedMeal]}",
                        style = MaterialTheme.typography.bodySmall,
                        color = Teal
                    )
                }
                TextButton(
                    onClick = { onOpenFullSearch(query) },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Text("همه غذاها ←", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Teal)
                }
            }

            Spacer(Modifier.height(10.dp))

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = {
                    Text(
                        "جستجو... (مثلاً قورمه‌سبزی، سنگک، تخم‌مرغ)",
                        fontSize = 12.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Teal,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
                ),
                leadingIcon = {
                    Icon(Icons.Filled.Search, contentDescription = "جستجو", tint = Teal)
                },
                trailingIcon = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (query.isNotEmpty()) {
                            IconButton(
                                onClick = { query = "" },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("meal_quick_search_clear")
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = "پاک کردن", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        IconButton(
                            onClick = onOpenScanner,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Filled.QrCodeScanner, contentDescription = "اسکن بارکد", tint = Teal)
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("meal_quick_search_input")
            )

            AnimatedVisibility(visible = lastLoggedFeedback != null, enter = fadeIn(), exit = fadeOut()) {
                lastLoggedFeedback?.let { msg ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = EmeraldBright.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, EmeraldBright.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                            .clickable { onDismissFeedback() }
                    ) {
                        Text(
                            msg,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            if (query.isBlank()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Bolt, contentDescription = null, tint = Amber, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        "اقلام رایج برای ${MealType.names[selectedMeal]} (ثبت با یک لمس):",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.height(8.dp))

                if (iranianCommon.isEmpty()) {
                    Text(
                        "در حال بارگذاری اقلام غذایی ایرانی…",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(iranianCommon, key = { it.id }) { food ->
                            val servingKcal = IranianFoodQuickHelper.servingKcal(food)
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.38f)),
                                modifier = Modifier
                                    .width(166.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { onOpenPortionSheet(food) }
                                    .testTag("iranian_quick_chip_${food.id}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            food.name,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            "${Fa.kcal(servingKcal)} کالری",
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Teal,
                                            maxLines = 1
                                        )
                                        Text(
                                            food.servingLabel,
                                            fontSize = 10.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(Modifier.width(4.dp))
                                    Box(
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(Teal)
                                            .clickable {
                                                onQuickAdd(food, food.servingGrams.toDouble())
                                            }
                                            .testTag("iranian_quick_add_${food.id}"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            Icons.Filled.Add,
                                            contentDescription = "ثبت سریع ${food.name}",
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                if (searchMatches.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            "نتیجه‌ای برای «$query» پیدا نشد.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TextButton(onClick = { onOpenFullSearch(query) }) {
                            Text("جستجوی پیشرفته یا ساخت غذای شخصی ←", color = Teal, fontWeight = FontWeight.Bold)
                        }
                    }
                } else {
                    Text(
                        "${Fa.num(searchMatches.size)} نتیجه یافت شد — با ضربه روی سهم، کالری خودکار ثبت می‌شود:",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(6.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        searchMatches.forEach { food ->
                            InlineSearchResultItem(
                                food = food,
                                onQuickAdd = { grams -> onQuickAdd(food, grams) },
                                onOpenPortionSheet = { onOpenPortionSheet(food) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InlineSearchResultItem(
    food: Food,
    onQuickAdd: (Double) -> Unit,
    onOpenPortionSheet: () -> Unit
) {
    val srvGrams = food.servingGrams.coerceAtLeast(10).toDouble()
    val halfGrams = (srvGrams * 0.5)
    val oneHalfGrams = (srvGrams * 1.5)
    val srvKcal = IranianFoodQuickHelper.servingKcal(food)

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable { onOpenPortionSheet() }
            .testTag("inline_search_result_${food.id}")
    ) {
        Column(Modifier.padding(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(FoodCatalog.categoryIcons[food.category] ?: "🍽", fontSize = 20.sp)
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        food.name,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "${food.servingLabel} = ${Fa.kcal(srvKcal)} کالری (${Fa.kcal(food.kcal100)} / ۱۰۰g)",
                        fontSize = 11.sp,
                        color = Teal,
                        fontWeight = FontWeight.Medium
                    )
                }
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(Teal)
                        .clickable { onQuickAdd(srvGrams) }
                        .testTag("inline_search_add_${food.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.Add, contentDescription = "ثبت ${food.name}", tint = Color.White, modifier = Modifier.size(18.dp))
                }
            }

            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    "۰.۵× (${Fa.kcal(IranianFoodQuickHelper.calcNutrition(food, halfGrams).kcal)})" to halfGrams,
                    "۱× (${Fa.kcal(srvKcal)})" to srvGrams,
                    "۱.۵× (${Fa.kcal(IranianFoodQuickHelper.calcNutrition(food, oneHalfGrams).kcal)})" to oneHalfGrams
                ).forEach { (label, g) ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Teal.copy(alpha = 0.12f),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onQuickAdd(g) }
                    ) {
                        Text(
                            label,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Teal,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onOpenPortionSheet() }
                ) {
                    Text(
                        "مقدار دلخواه ✏️",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}

/**
 * شیت محاسبه خودکار کالری و ثبت غذا:
 * - محاسبه لحظه‌ای کالری، پروتئین، کربوهیدرات و چربی بر اساس گرم یا ضریب سهم ایرانی
 * - دکمه‌های +/- گام‌به‌گام (نصف سهم) و پیش‌تنظیم‌های بشقاب/قاشق/لیوان/کف‌دست
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun QuickPortionCalorieSheet(
    food: Food,
    mealType: Int,
    remainingTodayKcal: Double? = null,
    estAreaCm2: Double = 0.0,
    estGramsOverride: Int = 0,
    onDismiss: () -> Unit,
    onAdd: (Food, Double) -> Unit,
    onToggleFavorite: (Food) -> Unit,
    onAlternatives: ((Food) -> Unit)? = null,
    alternatives: List<Food> = emptyList(),
    onPickAlternative: ((Food) -> Unit)? = null
) {
    val photoGrams = when {
        estGramsOverride > 0 -> estGramsOverride.toDouble()
        estAreaCm2 > 0.0 -> PortionEstimator.gramsFor(estAreaCm2, food.category).toDouble()
        else -> 0.0
    }
    var grams by remember(food.id) {
        val init = if (photoGrams > 0.0) photoGrams else food.servingGrams.toDouble()
        mutableStateOf(init.roundToInt().toString())
    }

    val g = grams.toDoubleOrNull() ?: 0.0
    val snap = IranianFoodQuickHelper.calcNutrition(food, g)
    val portionStep = (food.servingGrams.coerceAtLeast(20) * 0.5).roundToInt().coerceAtLeast(10)
    val presets = remember(food.id) { IranianFoodQuickHelper.buildPortionPresets(food) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(FoodCatalog.categoryIcons[food.category] ?: "🍽", fontSize = 24.sp)
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        food.name,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        "${MealType.names[mealType]} • ${Fa.kcal(food.kcal100)} کالری در ۱۰۰ گرم",
                        style = MaterialTheme.typography.bodySmall,
                        color = Teal
                    )
                }
                IconButton(
                    onClick = { onToggleFavorite(food) },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        if (food.favorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        "علاقه‌مندی",
                        tint = if (food.favorite) Color(0xFFEF4444) else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            // کارت محاسبه لحظه‌ای کالری و ماکرو
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = Teal.copy(alpha = 0.11f),
                border = BorderStroke(1.dp, Teal.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("کالری محاسبه‌شده", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                "${Fa.kcal(snap.kcal)} کیلوکالری",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = Teal
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface
                        ) {
                            Text(
                                "${Fa.gram(g)} گرم",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        MacroPill("پروتئین", snap.protein, Teal, Modifier.weight(1f))
                        MacroPill("کربوهیدرات", snap.carb, Amber, Modifier.weight(1f))
                        MacroPill("چربی", snap.fat, PurpleMacro, Modifier.weight(1f))
                    }

                    if (remainingTodayKcal != null) {
                        val after = remainingTodayKcal - snap.kcal
                        Spacer(Modifier.height(8.dp))
                        HorizontalDivider(color = Teal.copy(alpha = 0.2f))
                        Spacer(Modifier.height(6.dp))
                        Text(
                            if (after >= 0) "پس از ثبت این سهم، ${Fa.kcal(after)} کالری از هدف امروز باقی می‌ماند."
                            else "توجه: با این سهم حدود ${Fa.kcal(-after)} کالری از هدف امروز بیشتر می‌شود.",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (after >= 0) MaterialTheme.colorScheme.onSurfaceVariant else Amber
                        )
                    }
                }
            }

            if (photoGrams > 0.0) {
                Spacer(Modifier.height(8.dp))
                Text(
                    "📷 تخمین از عکس شما: حدود ${Fa.num(photoGrams.toInt())} گرم (در صورت نیاز اصلاح کنید)",
                    style = MaterialTheme.typography.bodySmall,
                    color = Teal
                )
            }

            Spacer(Modifier.height(12.dp))

            // ورودی گرم + استپر سریع +/-
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .heightIn(min = 50.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            val next = (g - portionStep).coerceAtLeast(10.0)
                            grams = next.roundToInt().toString()
                        }
                        .testTag("portion_minus_button")
                ) {
                    Box(Modifier.padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.Remove, contentDescription = "کاهش مقدار", tint = MaterialTheme.colorScheme.onSurface)
                    }
                }

                Box(Modifier.weight(1f)) {
                    FaTextField(
                        value = grams,
                        onValueChange = { grams = it.filter { c -> c.isDigit() || c == '.' }.take(6) },
                        label = "مقدار (گرم) • ${food.servingLabel}",
                        keyboardType = KeyboardType.Number
                    )
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Teal.copy(alpha = 0.16f),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .heightIn(min = 50.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            val next = (g + portionStep).coerceAtMost(3000.0)
                            grams = next.roundToInt().toString()
                        }
                        .testTag("portion_plus_button")
                ) {
                    Box(Modifier.padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.Add, contentDescription = "افزایش مقدار", tint = Teal)
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            Text(
                "انتخاب سریع سهم ایرانی (با کالری خودکار):",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(8.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                presets.forEach { preset ->
                    val isActive = kotlin.math.abs(g - preset.grams) < 2.0
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isActive) Teal else Teal.copy(alpha = 0.12f),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { grams = preset.grams.roundToInt().toString() }
                    ) {
                        Column(
                            Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                preset.label,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isActive) Color.White else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                "${Fa.gram(preset.grams)}g • ${Fa.kcal(preset.kcal)} کالری",
                                fontSize = 10.5.sp,
                                color = if (isActive) Color.White.copy(alpha = 0.9f) else Teal
                            )
                        }
                    }
                }
            }

            if (onAlternatives != null) {
                Spacer(Modifier.height(10.dp))
                TextButton(onClick = { onAlternatives(food) }) {
                    Text("🍏 پیشنهاد جایگزین کم‌کالری‌تر", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                }
                if (alternatives.isNotEmpty() && onPickAlternative != null) {
                    Text("جایگزین‌های کم‌کالری‌تر:", style = MaterialTheme.typography.titleSmall)
                    alternatives.forEach { alt ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .clickable { onPickAlternative(alt) }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("•", color = Teal)
                            Spacer(Modifier.width(6.dp))
                            Text(alt.name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            Text("${Fa.kcal(alt.kcal100)} کالری/۱۰۰گرم", color = Teal, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            PrimaryButton(
                text = "ثبت ${Fa.kcal(snap.kcal)} کالری در ${MealType.names[mealType]}",
                emoji = "✅",
                enabled = g > 0,
                modifier = Modifier.testTag("portion_sheet_confirm_button"),
                onClick = { onAdd(food, g) }
            )
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun MacroPill(label: String, grams: Double, accent: Color, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = modifier
    ) {
        Column(
            Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(label, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                "${Fa.d(grams)} گرم",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = accent
            )
        }
    }
}
