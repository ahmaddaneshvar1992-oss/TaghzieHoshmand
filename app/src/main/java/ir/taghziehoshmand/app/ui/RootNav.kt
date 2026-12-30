package ir.taghziehoshmand.app.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import ir.taghziehoshmand.app.TaghzieApp
import ir.taghziehoshmand.app.ui.screens.ai.AiChatScreen
import ir.taghziehoshmand.app.ui.screens.auth.AuthMode
import ir.taghziehoshmand.app.ui.screens.auth.AuthScreen
import ir.taghziehoshmand.app.ui.screens.auth.LockScreen
import ir.taghziehoshmand.app.ui.screens.auth.PhoneRegistrationScreen
import ir.taghziehoshmand.app.ui.screens.barcode.BarcodeScannerScreen
import ir.taghziehoshmand.app.ui.screens.dashboard.DashboardScreen
import ir.taghziehoshmand.app.ui.screens.exercise.ExerciseScreen
import ir.taghziehoshmand.app.ui.screens.food.FoodSearchScreen
import ir.taghziehoshmand.app.ui.screens.food.MealLogScreen
import ir.taghziehoshmand.app.ui.screens.gallery.PhotoGalleryScreen
import ir.taghziehoshmand.app.ui.screens.mealplan.MealPlanScreen
import ir.taghziehoshmand.app.ui.screens.onboarding.OnboardingScreen
import ir.taghziehoshmand.app.ui.screens.profile.BodyProfileScreen
import ir.taghziehoshmand.app.ui.screens.profile.IdealWeightGoalScreen
import ir.taghziehoshmand.app.ui.screens.progress.ProgressScreen
import ir.taghziehoshmand.app.ui.screens.reminders.RemindersScreen
import ir.taghziehoshmand.app.ui.screens.settings.SettingsScreen
import ir.taghziehoshmand.app.ui.screens.water.WaterScreen
import ir.taghziehoshmand.app.ui.theme.Emerald
import ir.taghziehoshmand.app.ui.theme.EmeraldBright
import ir.taghziehoshmand.app.ui.theme.EmeraldDeep
import ir.taghziehoshmand.app.ui.theme.EmeraldSoft
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

object Routes {
    const val HOME = "home"
    const val FOOD = "food"
    const val AI = "ai"
    const val PROGRESS = "progress"
    const val PROFILE = "profile"
    val TABS = listOf(HOME, FOOD, AI, PROGRESS, PROFILE)
}

/** ناوبری ریشه با تصمیم‌گیری شروع: ثبت‌نام / قفل / خانه — pendingTarget برای deep-link نوتیفیکیشن */
@Composable
fun RootNav(
    pendingTarget: String? = null,
    pendingSeq: Long = 0L,
    onPendingConsumed: () -> Unit = {}
) {
    val context = LocalContext.current
    val container = TaghzieApp.container(context)
    val nav = rememberNavController()

    val scope = rememberCoroutineScope()

    val startRoute by produceState<String?>(null) {
        val onboarded = container.prefs.onboardedFlow.first()
        val profile = container.prefs.profileFlow.first()
        val introSeen = container.prefs.introSeenFlow.first()
        val phone = container.prefs.phoneNumberFlow.first()
        val pin = container.prefs.pinFlow.first()
        value = when {
            !introSeen && (!onboarded || profile == null) -> "intro"
            phone.isBlank() -> "phoneRegister"
            !onboarded || profile == null -> "onboarding"
            pin != null -> "lock"
            else -> Routes.HOME
        }
    }

    if (startRoute == null) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background))
        return
    }

    val currentRoute = nav.currentBackStackEntryAsState().value?.destination?.route
    LaunchedEffect(currentRoute, pendingTarget, pendingSeq) {
        val target = pendingTarget
        if (!target.isNullOrBlank() &&
            currentRoute != null &&
            currentRoute !in setOf("intro", "phoneRegister", "auth", "lock", "onboarding")
        ) {
            onPendingConsumed()
            when (target) {
                "water" -> if (currentRoute != "water") {
                    nav.navigate("water") {
                        popUpTo(Routes.HOME) { saveState = false }
                        launchSingleTop = true
                    }
                }
                "food" -> if (currentRoute != Routes.FOOD) {
                    nav.navigate(Routes.FOOD) {
                        popUpTo(Routes.HOME) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                }
                "progress" -> if (currentRoute != Routes.PROGRESS) {
                    nav.navigate(Routes.PROGRESS) {
                        popUpTo(Routes.HOME) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                }
                "reminders" -> if (currentRoute != "reminders") {
                    nav.navigate("reminders") {
                        popUpTo(Routes.HOME) { saveState = false }
                        launchSingleTop = true
                    }
                }
            }
        }
    }

    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val sign = if (isRtl) -1 else 1
    NavHost(
        navController = nav,
        startDestination = startRoute!!,
        enterTransition = {
            val isTabSwitch = initialState.destination.route in Routes.TABS &&
                targetState.destination.route in Routes.TABS
            if (isTabSwitch) {
                fadeIn(tween(90, easing = FastOutSlowInEasing))
            } else {
                fadeIn(tween(150, easing = FastOutSlowInEasing)) +
                    slideInHorizontally(tween(160, easing = FastOutSlowInEasing)) { sign * minOf(it / 10, 48) }
            }
        },
        exitTransition = {
            val isTabSwitch = initialState.destination.route in Routes.TABS &&
                targetState.destination.route in Routes.TABS
            if (isTabSwitch) {
                fadeOut(tween(70, easing = FastOutSlowInEasing))
            } else {
                fadeOut(tween(120, easing = FastOutSlowInEasing))
            }
        },
        popEnterTransition = {
            val isTabSwitch = initialState.destination.route in Routes.TABS &&
                targetState.destination.route in Routes.TABS
            if (isTabSwitch) {
                fadeIn(tween(90, easing = FastOutSlowInEasing))
            } else {
                fadeIn(tween(140, easing = FastOutSlowInEasing)) +
                    slideInHorizontally(tween(150, easing = FastOutSlowInEasing)) { -sign * minOf(it / 10, 48) }
            }
        },
        popExitTransition = {
            val isTabSwitch = initialState.destination.route in Routes.TABS &&
                targetState.destination.route in Routes.TABS
            if (isTabSwitch) {
                fadeOut(tween(70, easing = FastOutSlowInEasing))
            } else {
                fadeOut(tween(120, easing = FastOutSlowInEasing)) +
                    slideOutHorizontally(tween(140, easing = FastOutSlowInEasing)) { sign * minOf(it / 10, 48) }
            }
        }
    ) {
        composable("intro") {
            ir.taghziehoshmand.app.ui.screens.onboarding.IntroScreen(
                onStart = {
                    scope.launch {
                        val phone = container.prefs.phoneNumberFlow.first()
                        val nextRoute = if (phone.isBlank()) "phoneRegister" else "onboarding"
                        nav.navigate(nextRoute) { popUpTo("intro") { inclusive = true } }
                    }
                }
            )
        }
        composable("phoneRegister") {
            PhoneRegistrationScreen(
                onRegistered = {
                    scope.launch {
                        val onboarded = container.prefs.onboardedFlow.first()
                        val profile = container.prefs.profileFlow.first()
                        val pin = container.prefs.pinFlow.first()
                        val nextRoute = when {
                            !onboarded || profile == null -> "onboarding"
                            pin != null -> "lock"
                            else -> Routes.HOME
                        }
                        nav.navigate(nextRoute) { popUpTo("phoneRegister") { inclusive = true } }
                    }
                }
            )
        }
        composable("auth") {
            AuthScreen(
                mode = AuthMode.REGISTER,
                onDone = { nav.navigate("onboarding") { popUpTo("auth") { inclusive = true } } }
            )
        }
        composable("lock") {
            LockScreen(onUnlock = { nav.navigate(Routes.HOME) { popUpTo("lock") { inclusive = true } } })
        }
        composable("onboarding") {
            OnboardingScreen(
                initialName = "",
                onDone = { nav.navigate(Routes.HOME) { popUpTo(0) { inclusive = true } } }
            )
        }

        composable(Routes.HOME) {
            MainScaffold(nav, currentTab = Routes.HOME) { DashboardScreen(nav) }
        }
        composable(Routes.FOOD) {
            MainScaffold(nav, currentTab = Routes.FOOD) { MealLogScreen(nav) }
        }
        composable(Routes.AI) {
            MainScaffold(nav, currentTab = Routes.AI) { AiChatScreen(nav) }
        }
        composable(Routes.PROGRESS) {
            MainScaffold(nav, currentTab = Routes.PROGRESS) { ProgressScreen(nav) }
        }
        composable(Routes.PROFILE) {
            MainScaffold(nav, currentTab = Routes.PROFILE) { BodyProfileScreen(nav) }
        }

        composable(
            "foodSearch?meal={meal}&area={area}&grams={grams}&q={q}",
            arguments = listOf(
                navArgument("meal") { type = NavType.IntType; defaultValue = 0 },
                navArgument("area") { type = NavType.IntType; defaultValue = 0 },
                navArgument("grams") { type = NavType.IntType; defaultValue = 0 },
                navArgument("q") { type = NavType.StringType; defaultValue = "" }
            )
        ) { entry ->
            FoodSearchScreen(
                nav,
                mealType = entry.arguments?.getInt("meal") ?: 0,
                estAreaTenths = entry.arguments?.getInt("area") ?: 0,
                estGramsOverride = entry.arguments?.getInt("grams") ?: 0,
                prefillQuery = entry.arguments?.getString("q") ?: ""
            )
        }
        composable("water") {
            MainScaffold(nav, currentTab = "") { WaterScreen(nav) }
        }
        composable("idealWeight") {
            MainScaffold(nav, currentTab = "") { IdealWeightGoalScreen(nav) }
        }
        composable("exercise") { ExerciseScreen(nav) }
        composable("plan") { MealPlanScreen(nav) }
        composable("gallery") { PhotoGalleryScreen(nav) }
        composable("settings") { SettingsScreen(nav) }
        composable("reminders") { RemindersScreen(nav) }
        composable(
            "scanner?meal={meal}",
            arguments = listOf(navArgument("meal") { type = NavType.IntType; defaultValue = 0 })
        ) { entry ->
            BarcodeScannerScreen(nav, mealType = entry.arguments?.getInt("meal") ?: 0)
        }
    }
}

/** اسکلت صفحه‌های اصلی با نوار پایین سفید روشن و کپسول نعنایی (مطابق طرح مرجع) */
@Composable
fun MainScaffold(nav: NavHostController, currentTab: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Box(Modifier.fillMaxWidth().weight(1f)) { content() }
        BottomBar(nav, currentTab)
    }
}

@Composable
private fun BottomBar(nav: NavHostController, currentTab: String) {
    data class Item(
        val route: String,
        val label: String,
        val activeIcon: ImageVector,
        val inactiveIcon: ImageVector
    )

    val items = listOf(
        Item(Routes.HOME, "خانه", Icons.Filled.Home, Icons.Outlined.Home),
        Item(Routes.FOOD, "غذا", Icons.Filled.Restaurant, Icons.Outlined.Restaurant),
        Item(Routes.AI, "مربی AI", Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome),
        Item(Routes.PROGRESS, "آمار", Icons.Filled.BarChart, Icons.Outlined.BarChart),
        Item(Routes.PROFILE, "پروفایل", Icons.Filled.Person, Icons.Outlined.Person)
    )

    val bottomPad = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 14.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp)
                .padding(bottom = bottomPad),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items.forEach { item ->
                val selected = currentTab == item.route
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(18.dp))
                        .background(if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                        .clickable {
                            if (item.route == Routes.HOME) {
                                val popped = nav.popBackStack(Routes.HOME, inclusive = false)
                                if (!popped) {
                                    nav.navigate(Routes.HOME) {
                                        popUpTo(0) { inclusive = true }
                                        launchSingleTop = true
                                    }
                                }
                            } else {
                                nav.navigate(item.route) {
                                    popUpTo(Routes.HOME) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            }
                        }
                        .padding(vertical = 6.dp)
                        .testTag("nav_tab_${item.route}"),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        if (selected) {
                            Box(
                                Modifier
                                    .width(24.dp)
                                    .height(3.dp)
                                    .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(2.dp))
                            )
                            Spacer(Modifier.height(4.dp))
                        } else {
                            Spacer(Modifier.height(4.dp))
                        }
                        Icon(
                            if (selected) item.activeIcon else item.inactiveIcon,
                            contentDescription = item.label,
                            tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            item.label,
                            fontSize = 10.5.sp,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
