@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package ir.taghziehoshmand.app.ui.components

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import ir.taghziehoshmand.app.R
import ir.taghziehoshmand.app.TaghzieApp
import ir.taghziehoshmand.app.ai.AiEngine
import ir.taghziehoshmand.app.ai.AnalyzedFoodItem
import ir.taghziehoshmand.app.core.DayUtil
import ir.taghziehoshmand.app.core.Fa
import ir.taghziehoshmand.app.core.ImageDecodeUtil
import ir.taghziehoshmand.app.core.PortionEstimator
import ir.taghziehoshmand.app.data.model.FoodSource
import ir.taghziehoshmand.app.data.model.MealEntry
import ir.taghziehoshmand.app.data.model.MealType
import ir.taghziehoshmand.app.ui.theme.Amber
import ir.taghziehoshmand.app.ui.theme.EmeraldDeep
import ir.taghziehoshmand.app.ui.theme.Teal
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.roundToInt

data class EditablePhotoFood(
    val item: AnalyzedFoodItem,
    val selected: Boolean = true
)

@Stable
class PhotoCalorieController(
    private val context: Context,
    private val scope: CoroutineScope,
    initialMealType: Int,
    private val onLaunchCameraAction: () -> Unit,
    private val onLaunchGalleryAction: () -> Unit
) {
    var showSheet by mutableStateOf(false)
    var selectedMealType by mutableIntStateOf(initialMealType)
    var bitmap by mutableStateOf<Bitmap?>(null)
    var userHint by mutableStateOf("")
    var isAnalyzing by mutableStateOf(false)
    var estimate by mutableStateOf<AiEngine.PhotoEstimate?>(null)
    var editableItems by mutableStateOf<List<EditablePhotoFood>>(emptyList())
    var errorMessage by mutableStateOf<String?>(null)
    var showUpgradeSheet by mutableStateOf(false)
    var upgradeHeadline by mutableStateOf<String?>(null)

    fun setMealType(mealType: Int) {
        selectedMealType = mealType.coerceIn(0, MealType.names.lastIndex)
    }

    private fun showTrialExpiredPaywall() {
        showSheet = false
        upgradeHeadline = "🔒 دوره تست ۲ روزه به پایان رسید؛ برای ثبت غذا و تخمین کالری با عکس، اشتراک تهیه کنید."
        showUpgradeSheet = true
    }

    fun openEmptySheet(mealType: Int? = null) {
        mealType?.let { setMealType(it) }
        scope.launch {
            val access = TaghzieApp.container(context).billing.currentAccessStatus(DayUtil.today())
            if (!access.canLogFoodAndWater) {
                showTrialExpiredPaywall()
            } else {
                showSheet = true
            }
        }
    }

    fun startCamera(mealType: Int? = null) {
        mealType?.let { setMealType(it) }
        scope.launch {
            val access = TaghzieApp.container(context).billing.currentAccessStatus(DayUtil.today())
            if (!access.canLogFoodAndWater) {
                showTrialExpiredPaywall()
            } else {
                onLaunchCameraAction()
            }
        }
    }

    fun startGallery(mealType: Int? = null) {
        mealType?.let { setMealType(it) }
        scope.launch {
            val access = TaghzieApp.container(context).billing.currentAccessStatus(DayUtil.today())
            if (!access.canLogFoodAndWater) {
                showTrialExpiredPaywall()
            } else {
                onLaunchGalleryAction()
            }
        }
    }

    fun dismiss() {
        showSheet = false
    }

    fun handlePickedUri(uri: Uri) {
        scope.launch {
            showSheet = true
            isAnalyzing = true
            errorMessage = null
            val decoded = ImageDecodeUtil.decodeOrientedBitmap(context, uri, 1024)
            if (decoded == null) {
                isAnalyzing = false
                errorMessage = "تصویر قابل خواندن نبود؛ لطفاً عکس دیگری انتخاب کنید."
                return@launch
            }
            bitmap = decoded
            userHint = ""
            analyzeBitmap(decoded, "")
        }
    }

    fun reanalyzeWithHint() {
        val bmp = bitmap ?: return
        scope.launch {
            analyzeBitmap(bmp, userHint)
        }
    }

    private suspend fun analyzeBitmap(bmp: Bitmap, hint: String) {
        val container = TaghzieApp.container(context)
        val today = DayUtil.today()
        val settings = container.prefs.settingsFlow.first()
        val cloudLikely = settings.aiConsent != "offline" && container.connectivity.now()
        if (cloudLikely) {
            val access = container.billing.currentAccessStatus(today)
            if (!access.canUseAi) {
                isAnalyzing = false
                upgradeHeadline = "⏳ سهمیه رایگان امروز تکمیل شد؛ برای تخمین کالری نامحدود با عکس غذا به پلاس ارتقا دهید."
                showUpgradeSheet = true
                return
            }
        }

        isAnalyzing = true
        errorMessage = null
        val res = container.ai.analyzePhotoForCalories(bmp, hint)
        isAnalyzing = false
        estimate = res
        editableItems = res.analysis.items.map { EditablePhotoFood(it, selected = true) }
        if (res.analysis.fromCloud && res.analysis.items.isNotEmpty()) {
            container.billing.consumeAiCreditIfNeeded(today)
        }
    }

    fun toggleItem(index: Int) {
        editableItems = editableItems.mapIndexed { i, e ->
            if (i == index) e.copy(selected = !e.selected) else e
        }
    }

    fun adjustGrams(index: Int, delta: Int) {
        editableItems = editableItems.mapIndexed { i, e ->
            if (i == index) {
                val target = (e.item.grams + delta).coerceIn(10, 3000)
                e.copy(item = e.item.scaledTo(target))
            } else e
        }
    }

    fun saveSelectedToMeal(onSaved: (Int) -> Unit) {
        val chosen = editableItems.filter { it.selected }.map { it.item }
        if (chosen.isEmpty()) return
        val container = TaghzieApp.container(context)
        val today = DayUtil.today()
        scope.launch {
            if (!container.billing.currentAccessStatus(today).canLogFoodAndWater) {
                showTrialExpiredPaywall()
                return@launch
            }
            chosen.forEach { f ->
                container.mealDao.insert(
                    MealEntry(
                        dayId = today,
                        mealType = selectedMealType,
                        foodId = null,
                        name = f.name,
                        grams = f.grams.toDouble(),
                        kcal = f.kcal.toDouble(),
                        protein = f.protein,
                        carb = f.carb,
                        fat = f.fat,
                        source = FoodSource.AI_PHOTO
                    )
                )
            }
            showSheet = false
            Toast.makeText(
                context,
                "${Fa.num(chosen.size)} مورد در ${MealType.names[selectedMealType]} ثبت شد ✅",
                Toast.LENGTH_SHORT
            ).show()
            onSaved(chosen.size)
        }
    }
}

@Composable
fun rememberPhotoCalorieController(
    defaultMealType: Int = MealType.LUNCH
): PhotoCalorieController {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    var controllerRef by remember { mutableStateOf<PhotoCalorieController?>(null) }

    val takePictureLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCameraUri
        pendingCameraUri = null
        if (success && uri != null) {
            controllerRef?.handlePickedUri(uri)
        }
    }

    fun launchCameraNow() {
        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        val file = File(dir, "food_scan_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(
            context,
            "ir.taghziehoshmand.app.fileprovider",
            file
        )
        pendingCameraUri = uri
        takePictureLauncher.launch(uri)
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchCameraNow()
        } else {
            Toast.makeText(
                context,
                "برای عکاسی از غذا، مجوز دوربین را تأیید کنید یا از گالری انتخاب کنید.",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            controllerRef?.handlePickedUri(uri)
        }
    }

    val controller = remember {
        PhotoCalorieController(
            context = context,
            scope = scope,
            initialMealType = defaultMealType,
            onLaunchCameraAction = {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.CAMERA
                ) == PackageManager.PERMISSION_GRANTED
                if (granted) launchCameraNow()
                else cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
            },
            onLaunchGalleryAction = {
                galleryLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            }
        )
    }
    controllerRef = controller
    return controller
}

@Composable
fun PhotoCalorieSheet(
    controller: PhotoCalorieController,
    onOpenFoodSearch: (mealType: Int, areaTenths: Int, grams: Int, query: String) -> Unit,
    onLogged: (Int) -> Unit = {}
) {
    val context = LocalContext.current

    if (controller.showUpgradeSheet) {
        BazaarPremiumBottomSheet(
            quotaHeadline = controller.upgradeHeadline,
            onDismiss = { controller.showUpgradeSheet = false },
            onToast = { msg -> Toast.makeText(context, msg, Toast.LENGTH_LONG).show() }
        )
    }

    if (!controller.showSheet) return

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = { controller.dismiss() },
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Filled.AutoAwesome,
                    contentDescription = null,
                    tint = Teal,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    "تخمین کالری با عکس غذا",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(Modifier.height(10.dp))

            val bmp = controller.bitmap
            if (bmp == null) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Image(
                            painter = painterResource(R.drawable.img_photo_scan_1797010832737),
                            contentDescription = "تخمین کالری با عکس غذا",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(145.dp)
                                .clip(RoundedCornerShape(16.dp))
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            "از بشقاب غذا عکس بگیرید یا از گالری انتخاب کنید تا GLM-4.6V-Flash اجزای غذا، وزن تقریبی، کالری و ماکروها را تخمین بزند (در حالت آفلاین حجم بشقاب برآورد می‌شود).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = { controller.startCamera() },
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldDeep),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("photo_sheet_camera_button")
                            ) {
                                Icon(Icons.Filled.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("دوربین", fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = { controller.startGallery() },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("photo_sheet_gallery_button")
                            ) {
                                Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("گالری", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "تصویر غذا",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(92.dp)
                            .clip(RoundedCornerShape(16.dp))
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(
                            onClick = { controller.startCamera() },
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 42.dp)
                        ) {
                            Icon(Icons.Filled.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("عکس جدید با دوربین", fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = { controller.startGallery() },
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 42.dp)
                        ) {
                            Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("انتخاب از گالری", fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FaTextField(
                        value = controller.userHint,
                        onValueChange = { controller.userHint = it },
                        label = "توضیح کمکی (اختیاری، مثلاً: کته با ۲ قاشق روغن)",
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = { controller.reanalyzeWithHint() },
                        enabled = !controller.isAnalyzing,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Teal),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                        modifier = Modifier.heightIn(min = 52.dp)
                    ) {
                        Text("تحلیل", fontWeight = FontWeight.Bold)
                    }
                }
            }

            if (controller.isAnalyzing) {
                Spacer(Modifier.height(18.dp))
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(
                            color = Teal,
                            strokeWidth = 3.dp,
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                "در حال تحلیل تصویر غذا با GLM-4.6V-Flash…",
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                "تشخیص نوع غذا، وزن تقریبی و کالری",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                            )
                        }
                    }
                }
            }

            controller.errorMessage?.let { err ->
                Spacer(Modifier.height(12.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        err,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            val est = controller.estimate
            if (!controller.isAnalyzing && est != null) {
                Spacer(Modifier.height(14.dp))

                // انتخاب وعده برای ثبت
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    MealType.names.forEachIndexed { i, label ->
                        val selected = controller.selectedMealType == i
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (selected) Teal else MaterialTheme.colorScheme.surfaceVariant)
                                .clickable { controller.setMealType(i) }
                                .padding(vertical = 8.dp, horizontal = 4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                label,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, Teal.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                est.analysis.dishSummary,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            val confLabel = when (est.analysis.confidence.lowercase()) {
                                "high" -> "دقت بالا"
                                "low" -> "تخمینی"
                                else -> "متوسط"
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (est.analysis.fromCloud) Teal.copy(alpha = 0.14f) else Amber.copy(alpha = 0.18f)
                            ) {
                                Text(
                                    if (est.analysis.fromCloud) "GLM-4.6V-Flash • $confLabel" else "آفلاین",
                                    color = if (est.analysis.fromCloud) Teal else Amber,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                        if (est.analysis.tip.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "💡 ${est.analysis.tip}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (!est.note.isNullOrBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                est.note,
                                style = MaterialTheme.typography.bodySmall,
                                color = Amber
                            )
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                if (controller.editableItems.isNotEmpty()) {
                    controller.editableItems.forEachIndexed { idx, row ->
                        val item = row.item
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = if (row.selected) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                            ),
                            border = BorderStroke(
                                1.dp,
                                if (row.selected) Teal.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                            ),
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                        ) {
                            Column(Modifier.padding(12.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = { controller.toggleItem(idx) },
                                        modifier = Modifier.size(36.dp).minimumInteractiveComponentSize()
                                    ) {
                                        Icon(
                                            if (row.selected) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                                            contentDescription = "انتخاب غذا",
                                            tint = if (row.selected) Teal else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Spacer(Modifier.width(6.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            item.name,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        val sub = buildString {
                                            if (item.portionLabel.isNotBlank()) append(item.portionLabel).append(" • ")
                                            append("${Fa.num(item.grams)} گرم • پ ${Fa.d(item.protein)} ک ${Fa.d(item.carb)} چ ${Fa.d(item.fat)}")
                                        }
                                        Text(
                                            sub,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            "${Fa.num(item.kcal)}",
                                            fontWeight = FontWeight.ExtraBold,
                                            color = Teal,
                                            fontSize = 16.sp
                                        )
                                        Text(
                                            "کالری",
                                            fontSize = 10.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                Spacer(Modifier.height(6.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "تنظیم وزن:",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .clickable { controller.adjustGrams(idx, -25) }
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(Icons.Filled.Remove, contentDescription = "کاهش ۲۵ گرم", modifier = Modifier.size(16.dp))
                                        }
                                    }
                                    Text(
                                        "${Fa.num(item.grams)} گرم",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.5.sp,
                                        modifier = Modifier.padding(horizontal = 10.dp)
                                    )
                                    Surface(
                                        shape = CircleShape,
                                        color = Teal.copy(alpha = 0.16f),
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .clickable { controller.adjustGrams(idx, 25) }
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(Icons.Filled.Add, contentDescription = "افزایش ۲۵ گرم", tint = Teal, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    val selectedItems = controller.editableItems.filter { it.selected }.map { it.item }
                    val sumKcal = selectedItems.sumOf { it.kcal }
                    val sumP = selectedItems.sumOf { it.protein }
                    val sumC = selectedItems.sumOf { it.carb }
                    val sumF = selectedItems.sumOf { it.fat }

                    Spacer(Modifier.height(10.dp))

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "جمع انتخاب‌شده:",
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.weight(1f)
                            )
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    "${Fa.num(sumKcal)} کیلوکالری",
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontSize = 15.sp
                                )
                                Text(
                                    "پ ${Fa.d(sumP)} • ک ${Fa.d(sumC)} • چ ${Fa.d(sumF)} گرم",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    PrimaryButton(
                        text = "ثبت در ${MealType.names[controller.selectedMealType]}",
                        emoji = "✅",
                        enabled = selectedItems.isNotEmpty(),
                        modifier = Modifier.testTag("photo_sheet_save_button"),
                        onClick = { controller.saveSelectedToMeal(onLogged) }
                    )
                }

                Spacer(Modifier.height(8.dp))

                val areaTenths = (est.plateAreaCm2 * 10.0).roundToInt().coerceAtLeast(0)
                val firstItem = controller.editableItems.firstOrNull()?.item
                val estGrams = firstItem?.grams
                    ?: if (est.plateAreaCm2 > 5.0) PortionEstimator.gramsFor(est.plateAreaCm2, "غذاهای ایرانی") else 0
                val searchQuery = firstItem?.name.orEmpty()

                OutlinedButton(
                    onClick = {
                        controller.dismiss()
                        onOpenFoodSearch(controller.selectedMealType, areaTenths, estGrams, searchQuery)
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("photo_sheet_search_button")
                ) {
                    Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("جستجو و انتخاب دقیق از بانک غذا", fontWeight = FontWeight.Bold)
                }
            }

            Spacer(Modifier.height(12.dp))
            TextButton(
                onClick = { controller.dismiss() },
                modifier = Modifier.align(Alignment.CenterHorizontally)
            ) {
                Text("بستن")
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}
