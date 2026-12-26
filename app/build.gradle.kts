import java.util.Base64

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("com.google.devtools.ksp")
    id("com.google.gms.google-services")
}

// ===== امضای ثابت نسخه‌ها (رفع مشکل «حذف و نصب مجدد پس از هر آپدیت» — نسخه ۱.۵.۲) =====
// کلید از taghzie-key.b64 رمزگشایی و در پوشه build ذخیره می‌شود؛ هر بیلد محلی و CI
// با همین یک کلید امضا می‌شود، بنابراین آپدیت‌ها مستقیم روی نسخه قبلی نصب می‌شوند.
val keystoreFile = file("build/taghzie.keystore")
val keystoreB64 = file("taghzie-key.b64")
if (!keystoreFile.exists() && keystoreB64.exists()) {
    keystoreFile.parentFile.mkdirs()
    keystoreFile.writeBytes(Base64.getMimeDecoder().decode(keystoreB64.readText()))
}

android {
    namespace = "ir.taghziehoshmand.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "ir.taghziehoshmand.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 31
        versionName = "1.13.3"
        resourceConfigurations += listOf("fa")
        vectorDrawables { useSupportLibrary = true }
        // کتابخانهٔ اجرای مدل هوشمند (شامل x86/x86_64 برای اجرای شبیه‌ساز)
        ndk { abiFilters += listOf("armeabi-v7a", "arm64-v8a", "x86", "x86_64") }

        val envFile = rootProject.file(".env")
        val envProps = mutableMapOf<String, String>()
        if (envFile.exists()) {
            envFile.readLines().forEach { line ->
                val trimmed = line.trim()
                if (trimmed.isNotEmpty() && !trimmed.startsWith("#") && trimmed.contains("=")) {
                    val idx = trimmed.indexOf('=')
                    val k = trimmed.substring(0, idx).trim()
                    val v = trimmed.substring(idx + 1).trim().trim('"', '\'')
                    envProps[k] = v
                }
            }
        }
        // نسخهٔ ۱.۱۱.۱: کلید پیش‌فرض GLM به‌صورت ثابت داخل برنامه تنظیم شده است —
        // اولویت: فایل .env ← متغیر محیطی ← کلید پیش‌فرض زیر.
        // اگر کلید جدیدی می‌خواهید فقط همین رشته را عوض کنید (AiEngine خودش از BuildConfig می‌خواند).
        val zaiKeyDefault = "4983087041b8482dbb6ffd51bda6e89d.VaB9XJ69RiXkmQ1J"
        val rawZaiKey = (envProps["ZAI_API_KEY"] ?: System.getenv("ZAI_API_KEY") ?: zaiKeyDefault)
            .takeIf { it.isNotBlank() && it != "YOUR_ZAI_API_KEY" }
            ?: zaiKeyDefault
        val escapedZaiKey = rawZaiKey.replace("\\", "\\\\").replace("\"", "\\\"")
        buildConfigField("String", "ZAI_API_KEY", "\"$escapedZaiKey\"")
    }

    // نسخهٔ ۱.۱۳.۳: تفکیک ABI برای کاهش حجم انتشار در کافه‌بازار —
    // خروجی‌ها: universal (همهٔ گوشی‌ها) + arm64-v8a (سبک، گوشی‌های جدید) + armeabi-v7a (گوشی‌های قدیمی)
    splits {
        abi {
            isEnable = true
            reset()
            include("armeabi-v7a", "arm64-v8a")
            isUniversalApk = true
        }
    }

    signingConfigs {
        create("debugConfig") {
            storeFile = file("${rootDir}/debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        create("appKey") {
            storeFile = keystoreFile
            storePassword = "TaghzieUpdate2026"
            keyAlias = "taghzie"
            keyPassword = "TaghzieUpdate2026"
            storeType = "PKCS12"
        }
    }

    buildTypes {
        debug { signingConfig = signingConfigs.getByName("debugConfig") }
        release {
            // نسخهٔ ۱.۹: بیلد Release واقعی — R8 + فشرده‌سازی منابع (رفع debuggable و dex ۳۵ مگابایتی)
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("appKey")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    packaging {
        resources.excludes += setOf("META-INF/AL2.0", "META-INF/LGPL2.1", "META-INF/LICENSE*", "META-INF/NOTICE*")
        jniLibs {
            useLegacyPackaging = true
            excludes += setOf("lib/armeabi/**", "lib/mips/**", "lib/mips64/**")
        }
    }
}

// حذف کتابخانه‌های شبیه‌ساز (x86/x86_64) فقط در خروجی انتشار (Release) برای کاهش چشمگیر حجم کافه‌بازار
// در نسخهٔ Debug حفظ می‌شوند تا شبیه‌ساز همچنان بدون مشکل اجرا شود.
androidComponents {
    onVariants(selector().withBuildType("release")) { variant ->
        variant.packaging.jniLibs.excludes.addAll(
            listOf("lib/x86/**", "lib/x86_64/**")
        )
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.09.02")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.6")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.6")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.6")
    implementation("androidx.activity:activity-compose:1.9.2")

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.navigation:navigation-compose:2.8.0")

    // پایگاه داده آفلاین
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")

    // تنظیمات کاربر
    implementation("androidx.datastore:datastore-preferences:1.1.1")

    // پرداخت درون‌برنامه‌ای کافه‌بازار (Poolakey)
    implementation("com.github.cafebazaar.Poolakey:poolakey:2.2.0")

    // یادآورها و کارهای پس‌زمینه
    implementation("androidx.work:work-runtime-ktx:2.9.1")

    // بارگذاری تصاویر
    implementation("io.coil-kt:coil-compose:2.7.0")

    // JSON
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.2")

    // دوربین و اسکن بارکد
    implementation("androidx.camera:camera-core:1.3.4")
    implementation("androidx.camera:camera-camera2:1.3.4")
    implementation("androidx.camera:camera-lifecycle:1.3.4")
    implementation("androidx.camera:camera-view:1.3.4")
    implementation("com.google.mlkit:barcode-scanning:17.3.0")
    implementation("com.google.guava:guava:33.3.1-android")

    // همگام‌سازی با Health Connect (جایگزین مدرن Google Fit)
    implementation("androidx.health.connect:connect-client:1.1.0-alpha07")

    // قفل اثر انگشت (BiometricPrompt) — نسخه ۱.۵.۱
    implementation("androidx.biometric:biometric:1.1.0")

    // موتور تشخیص گفتار کاملاً آفلاین فارسی (Vosk — مدل اختیاری سبک ~۵۳ مگابایت) — نسخهٔ ۱.۵.۳، مدل سبک از ۱.۱۲.۱
    implementation("com.alphacephei:vosk-android:0.3.47")
    implementation("net.java.dev.jna:jna:5.13.0@aar")

    // App Check + Firestore + Google Auth — firebase-ai در ۱.۱۳.۳ حذف شد (کد بلااستفاده؛ کاهش حجم)
    implementation(platform("com.google.firebase:firebase-bom:34.12.0"))
    implementation("com.google.firebase:firebase-appcheck-recaptcha:19.2.1")
    implementation("com.google.firebase:firebase-appcheck-debug")
    implementation("com.google.firebase:firebase-firestore")
    implementation("com.google.firebase:firebase-auth")

    // ورود با حساب گوگل (Jetpack Credential Manager)
    implementation("androidx.credentials:credentials:1.3.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.3.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")

    debugImplementation("androidx.compose.ui:ui-tooling")
}