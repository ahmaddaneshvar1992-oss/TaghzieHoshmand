package ir.taghziehoshmand.app.ui.screens.food

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.material3.Surface
import ir.taghziehoshmand.app.TaghzieApp
import ir.taghziehoshmand.app.ai.SnackSuggester
import ir.taghziehoshmand.app.billing.AiAccessStatus
import ir.taghziehoshmand.app.core.DayUtil
import ir.taghziehoshmand.app.core.Fa
import ir.taghziehoshmand.app.core.IranianFoodQuickHelper
import ir.taghziehoshmand.app.data.model.Food
import ir.taghziehoshmand.app.data.model.MealEntry
import ir.taghziehoshmand.app.data.model.MealType
import ir.taghziehoshmand.app.data.repo.FoodCatalog
import ir.taghziehoshmand.app.ui.components.CurvedHeader
import ir.taghziehoshmand.app.ui.components.EmptyState
import ir.taghziehoshmand.app.ui.components.FaTextField
import ir.taghziehoshmand.app.ui.components.PrimaryButton
import ir.taghziehoshmand.app.ui.components.TrialExpiredPaywallGate
import ir.taghziehoshmand.app.ui.theme.EmeraldBright
import ir.taghziehoshmand.app.ui.theme.Navy
import ir.taghziehoshmand.app.ui.theme.Teal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

/** جستجو و افزودن غذا از پایگاه داده (ایرانی + بین‌المللی) */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FoodSearchScreen(nav: NavHostController, mealType: Int, estAreaTenths: Int = 0, estGramsOverride: Int = 0, prefillQuery: String = "") {
    val container = TaghzieApp.container(LocalContext.current)
    val scope = rememberCoroutineScope()
    val today = DayUtil.today()

    val accessStatus by container.billing.accessStatusFlow(today).collectAsState(initial = AiAccessStatus())
    if (!accessStatus.canLogFoodAndWater) {
        TrialExpiredPaywallGate(
            headerTitle = MealType.names.getOrElse(mealType) { "جستجو" } + " — افزودن غذا",
            featureName = "جستجو و ثبت غذا",
            showBack = true,
            onBack = { nav.popBackStack() }
        )
        return
    }
    val estAreaCm2 = estAreaTenths / 10.0

    var query by remember(prefillQuery) { mutableStateOf(prefillQuery) }
    var category by remember { mutableStateOf<String?>(null) }
    var results by remember { mutableStateOf<List<Food>>(emptyList()) }
    var categories by remember { mutableStateOf<List<String>>(emptyList()) }
    var selected by remember { mutableStateOf<Food?>(null) }
    var showSheet by remember { mutableStateOf(false) }
    var showCustomDialog by remember { mutableStateOf(false) }
    var alternatives by remember { mutableStateOf<List<Food>>(emptyList()) }
    var toast by remember { mutableStateOf<String?>(null) }

    val dayKcal by container.mealDao.kcalSum(today).collectAsState(initial = 0.0)
    val profile by container.prefs.profileFlow.collectAsState(initial = null)

    // کل پایگاه داده در حافظه — با تغییر نسخه (غذای شخصی جدید / قلب علاقه‌مندی) دوباره بارگیری می‌شود
    var pool by remember { mutableStateOf<List<Food>?>(null) }
    var poolVersion by remember { mutableStateOf(0) }
    LaunchedEffect(poolVersion) {
        categories = container.foodDao.categories()
        pool = container.foodDao.pool()
    }
    LaunchedEffect(query, category, poolVersion) {
        delay(120)
        val p = pool ?: return@LaunchedEffect
        results = withContext(Dispatchers.Default) {
            IranianFoodQuickHelper.searchFoods(
                pool = p,
                query = query,
                category = category,
                limit = 60
            )
        }
    }

    LaunchedEffect(toast) {
        if (toast != null) {
            delay(2600)
            toast = null
        }
    }

    fun quickInsertMeal(f: Food, grams: Double) {
        scope.launch {
            val snap = IranianFoodQuickHelper.calcNutrition(f, grams)
            container.mealDao.insert(
                MealEntry(
                    dayId = today,
                    mealType = mealType.coerceAtLeast(0),
                    foodId = f.id,
                    name = f.name,
                    grams = snap.grams,
                    kcal = snap.kcal,
                    protein = snap.protein,
                    carb = snap.carb,
                    fat = snap.fat
                )
            )
            container.foodDao.incrementUse(f.id)
            poolVersion++
            toast = "✅ «${f.name}» (${Fa.gram(snap.grams)} گرم • ${Fa.kcal(snap.kcal)} کالری) ثبت شد"
        }
    }

    val quickIranianForMeal = remember(pool, mealType) {
        IranianFoodQuickHelper.commonIranianForMeal(pool ?: emptyList(), mealType.coerceAtLeast(0), limit = 10)
    }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Column(Modifier.fillMaxSize()) {
            CurvedHeader(
                title = MealType.names.getOrElse(mealType) { "جستجو" } + " — افزودن غذا",
                showBack = true,
                onBack = { nav.popBackStack() }
            )

            Column(
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp)
            ) {
                Spacer(Modifier.height(14.dp))

                // جستجو با پشتیبانی از مترادف‌های فارسی
                FaTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = "جستجوی غذای ایرانی... (مثلاً قورمه‌سبزی، سنگک، کباب)",
                    trailing = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (query.isNotEmpty()) {
                                IconButton(
                                    onClick = { query = "" },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Filled.Close, "پاک کردن", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            IconButton(
                                onClick = { nav.navigate("scanner?meal=$mealType") },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Filled.QrCodeScanner, "اسکن بارکد", tint = Teal)
                            }
                        }
                    }
                )

                Spacer(Modifier.height(10.dp))

                // دسته‌بندی‌ها + فیلتر اقلام رایج ایرانی
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        Box(
                            Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(20.dp))
                                .background(if (category == null) Teal else MaterialTheme.colorScheme.surfaceVariant)
                                .clickable { category = null }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("همه", color = if (category == null) Color.White else MaterialTheme.colorScheme.onSurface, fontSize = 12.sp)
                        }
                    }
                    item {
                        val isIr = category == IranianFoodQuickHelper.FILTER_IRANIAN_COMMON
                        Box(
                            Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(20.dp))
                                .background(if (isIr) Teal else MaterialTheme.colorScheme.primaryContainer)
                                .clickable { category = if (isIr) null else IranianFoodQuickHelper.FILTER_IRANIAN_COMMON }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "🇮🇷 رایج ایرانی",
                                color = if (isIr) Color.White else MaterialTheme.colorScheme.onPrimaryContainer,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                        }
                    }
                    items(categories) { c ->
                        Box(
                            Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(20.dp))
                                .background(if (category == c) Teal else MaterialTheme.colorScheme.surfaceVariant)
                                .clickable { category = c }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                (FoodCatalog.categoryIcons[c]?.plus(" ") ?: "") + c,
                                color = if (category == c) Color.White else MaterialTheme.colorScheme.onSurface,
                                fontSize = 12.sp
                            )
                        }
                    }
                }

                AnimatedVisibility(visible = toast != null, enter = fadeIn(), exit = fadeOut()) {
                    toast?.let { msg ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = EmeraldBright.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, EmeraldBright.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp)
                                .clickable { toast = null }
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

                if (query.isBlank() && category == null && quickIranianForMeal.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "⚡ ثبت سریع اقلام رایج ایرانی (${MealType.names.getOrElse(mealType) { "امروز" }}):",
                        style = MaterialTheme.typography.labelMedium,
                        color = Teal,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(6.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(quickIranianForMeal, key = { "q_${it.id}" }) { qf ->
                            val sk = IranianFoodQuickHelper.servingKcal(qf)
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Teal.copy(alpha = 0.1f),
                                border = BorderStroke(1.dp, Teal.copy(alpha = 0.25f)),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { quickInsertMeal(qf, qf.servingGrams.toDouble()) }
                            ) {
                                Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                    Text(qf.name, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                                    Text(
                                        "${Fa.kcal(sk)} کالری • + ثبت",
                                        fontSize = 10.5.sp,
                                        color = Teal,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))

                // غذاهای شخصی و افزودن
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        if (query.isBlank()) "غذاهای پرمصرف و ایرانی" else "نتایج جستجو (${Fa.num(results.size)})",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    TextButton(onClick = { showCustomDialog = true }) {
                        Text("➕ غذای شخصی", color = Teal, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }

                if (results.isEmpty()) {
                    EmptyState("چیزی پیدا نشد. می‌توانید «غذای شخصی» بسازید یا با بارکد محصول را پیدا کنید.", "🔍")
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxSize()) {
                        items(results, key = { it.id }) { f ->
                            FoodRowCard(
                                food = f,
                                selected = selected?.id == f.id,
                                onSelect = { selected = if (selected?.id == f.id) null else f; showSheet = false },
                                onQuickLogPortion = { grams -> quickInsertMeal(f, grams) },
                                onAdd = { selected = f; showSheet = true }
                            )
                        }
                        item { Spacer(Modifier.navigationBarsPadding().height(88.dp)) }
                    }
                }
            }
        }

        // دکمه پایین
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            if (mealType >= 0) {
                PrimaryButton(
                    text = "ثبت مستقیم ${MealType.names[mealType]}",
                    emoji = "✅",
                    modifier = Modifier.testTag("food_search_direct_save_button"),
                    onClick = {
                        scope.launch {
                            selected?.let { f ->
                                val factor = f.servingGrams / 100.0
                                container.mealDao.insert(
                                    MealEntry(
                                        dayId = today, mealType = mealType, foodId = f.id,
                                        name = f.name, grams = f.servingGrams.toDouble(),
                                        kcal = f.kcal100 * factor, protein = f.protein100 * factor,
                                        carb = f.carb100 * factor, fat = f.fat100 * factor
                                    )
                                )
                                container.foodDao.incrementUse(f.id)
                                selected = null
                            }
                            nav.popBackStack()
                        }
                    },
                    enabled = selected != null
                )
            }
        }
    }

    // برگه افزودن با تنظیم مقدار و محاسبه خودکار کالری
    if (showSheet && selected != null) {
        val dailyTarget = profile?.targets()?.targetKcal ?: 2000.0
        QuickPortionCalorieSheet(
            food = selected!!,
            mealType = mealType.coerceAtLeast(0),
            remainingTodayKcal = dailyTarget - dayKcal,
            estAreaCm2 = estAreaCm2,
            estGramsOverride = estGramsOverride,
            onDismiss = { selected = null; showSheet = false; alternatives = emptyList() },
            onAdd = { f, grams ->
                quickInsertMeal(f, grams)
                selected = null
                showSheet = false
                alternatives = emptyList()
            },
            onToggleFavorite = { f ->
                scope.launch {
                    container.foodDao.setFavorite(f.id, !f.favorite)
                    selected = f.copy(favorite = !f.favorite)
                    poolVersion++
                }
            },
            onAlternatives = { f ->
                scope.launch {
                    alternatives = SnackSuggester.lowerCalorieAlternatives(container.foodDao.pool(), f)
                }
            },
            alternatives = alternatives,
            onPickAlternative = { f ->
                selected = f
                alternatives = emptyList()
            }
        )
    }

    // گفتگوی غذای شخصی
    if (showCustomDialog) {
        CustomFoodDialog(
            onDismiss = { showCustomDialog = false },
            onSave = { f ->
                scope.launch {
                    container.foodDao.insert(f.copy(isCustom = true))
                    poolVersion++
                    showCustomDialog = false
                }
            }
        )
    }
}

/** کارت ردیف غذا — نمایش کالری سهم استاندارد + انتخاب سهم‌های سریع + دکمه ＋ برای محاسبه دقیق */
@Composable
fun FoodRowCard(
    food: Food,
    selected: Boolean = false,
    onSelect: () -> Unit = {},
    onQuickLogPortion: (Double) -> Unit = {},
    onAdd: () -> Unit
) {
    val srvGrams = food.servingGrams.coerceAtLeast(10).toDouble()
    val srvKcal = IranianFoodQuickHelper.servingKcal(food)
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) Teal.copy(alpha = 0.08f) else MaterialTheme.colorScheme.surface
        ),
        border = if (selected) BorderStroke(2.dp, Teal) else null,
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth().clickable { onSelect() }
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(48.dp)
                        .background(Teal.copy(alpha = 0.12f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(FoodCatalog.categoryIcons[food.category] ?: "🍽", fontSize = 22.sp)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            food.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (food.isCustom) {
                            Text(" شخصی", fontSize = 10.sp, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 4.dp))
                        }
                        if (food.barcode != null) {
                            Text(" 📷", fontSize = 11.sp)
                        }
                    }
                    Text(
                        "${Fa.kcal(srvKcal)} کالری (${food.servingLabel})",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                        color = Teal
                    )
                    Text(
                        "${Fa.kcal(food.kcal100)} در ۱۰۰g • پ ${Fa.d(food.protein100)} ک ${Fa.d(food.carb100)} چ ${Fa.d(food.fat100)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier
                        .size(48.dp)
                        .minimumInteractiveComponentSize()
                        .clip(CircleShape)
                        .background(Teal)
                        .clickable { onAdd() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.Add, "تنظیم مقدار و افزودن", tint = Color.White)
                }
            }

            if (selected) {
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        "۰.۵× (${Fa.kcal(srvKcal * 0.5)})" to srvGrams * 0.5,
                        "۱× (${Fa.kcal(srvKcal)})" to srvGrams,
                        "۱.۵× (${Fa.kcal(srvKcal * 1.5)})" to srvGrams * 1.5
                    ).forEach { (label, g) ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Teal.copy(alpha = 0.14f),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onQuickLogPortion(g) }
                        ) {
                            Text(
                                "ثبت $label",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Teal,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

/** گفتگوی ساخت غذای شخصی */
@Composable
private fun CustomFoodDialog(onDismiss: () -> Unit, onSave: (Food) -> Unit) {
    var name by remember { mutableStateOf("") }
    var kcal by remember { mutableStateOf("") }
    var protein by remember { mutableStateOf("") }
    var carb by remember { mutableStateOf("") }
    var fat by remember { mutableStateOf("") }
    var serving by remember { mutableStateOf("100") }
    val kcalV = kcal.toDoubleOrNull() ?: 0.0
    val pV = protein.toDoubleOrNull() ?: 0.0
    val cV = carb.toDoubleOrNull() ?: 0.0
    val fV = fat.toDoubleOrNull() ?: 0.0

    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("غذای شخصی جدید") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                FaTextField(name, { name = it }, "نام غذا")
                Spacer(Modifier.height(8.dp))
                FaTextField(
                    value = kcal,
                    onValueChange = { kcal = it.filter { ch -> ch.isDigit() || ch == '.' }.take(6) },
                    label = "کالری در ۱۰۰ گرم",
                    keyboardType = KeyboardType.Number
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FaTextField(protein, { protein = it.filter { ch -> ch.isDigit() || ch == '.' }.take(5) }, "پروتئین (گرم)", Modifier.weight(1f), KeyboardType.Number)
                    FaTextField(carb, { carb = it.filter { ch -> ch.isDigit() || ch == '.' }.take(5) }, "کربوهیدرات", Modifier.weight(1f), KeyboardType.Number)
                    FaTextField(fat, { fat = it.filter { ch -> ch.isDigit() || ch == '.' }.take(5) }, "چربی", Modifier.weight(1f), KeyboardType.Number)
                }
                Spacer(Modifier.height(8.dp))
                FaTextField(
                    value = serving,
                    onValueChange = { serving = it.filter { ch -> ch.isDigit() }.take(4) },
                    label = "سهم معمول (گرم)",
                    keyboardType = KeyboardType.Number
                )
                val calc = pV * 4 + cV * 4 + fV * 9
                if (kcalV > 0 && calc > 0 && abs(calc - kcalV) / kcalV > 0.3) {
                    Spacer(Modifier.height(6.dp))
                    Text("⚠️ کالری با ماکروها نمی‌خواند؛ تقریباً باید ${Fa.kcal(calc)} باشد.", color = Color(0xFFF59E0B), fontSize = 11.sp)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { if (name.isNotBlank() && kcalV > 0) onSave(Food(name = name.trim(), category = "غذاهای ایرانی", kcal100 = kcalV, protein100 = pV, carb100 = cV, fat100 = fV, servingGrams = serving.toIntOrNull() ?: 100, servingLabel = "سهم شخصی (${Fa.num(serving)} گرم)", isCustom = true)) },
                enabled = name.isNotBlank() && kcalV > 0
            ) { Text("ذخیره", color = Teal, fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("انصراف") } }
    )
}
