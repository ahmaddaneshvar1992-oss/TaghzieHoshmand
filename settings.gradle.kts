// تنظیمات مخازن پروژه «تغذیه هوشمند»
// روی GitHub Actions (متغیر CI=true) فقط مخازن رسمی google/mavenCentral استفاده می‌شوند —
// میرورهای چینی در CI باعث خطای HTTP 616 و شکست دانلود وابستگی‌ها می‌شدند.
// در بیلد محلی میرورها به‌عنوان پشتیبان حفظ شده‌اند.
pluginManagement {
    repositories {
        google()
        if (System.getenv("CI") != "true") {
            // ۱۳.۸: میرور تِنسنت قبل از mavenCentral — آی‌پی سندباکس روی مرکز محدودیت نرخ (۴۲۹) دارد
            maven("https://mirrors.cloud.tencent.com/nexus/repository/maven-public/")
        }
        mavenCentral()
        gradlePluginPortal()
        if (System.getenv("CI") != "true") {
            maven("https://repo.huaweicloud.com/repository/maven/")
        }
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        if (System.getenv("CI") != "true") {
            // ۱۳.۸: میرور تِنسنت قبل از mavenCentral — محدودیت نرخ ۴۲۹ مرکز در سندباکس
            maven("https://mirrors.cloud.tencent.com/nexus/repository/maven-public/")
        }
        mavenCentral()
        maven("https://jitpack.io")
        if (System.getenv("CI") != "true") {
            maven("https://repo.huaweicloud.com/repository/maven/")
        }
    }
}
rootProject.name = "TaghzieHoshmand"
include(":app")
