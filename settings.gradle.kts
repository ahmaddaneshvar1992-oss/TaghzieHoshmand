// تنظیمات مخازن پروژه «تغذیه هوشمند»
// روی GitHub Actions (متغیر CI=true) فقط مخازن رسمی google/mavenCentral استفاده می‌شوند —
// میرورهای چینی در CI باعث خطای HTTP 616 و شکست دانلود وابستگی‌ها می‌شدند.
// در بیلد محلی میرورها به‌عنوان پشتیبان حفظ شده‌اند.
pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
        if (System.getenv("CI") != "true") {
            maven("https://mirrors.cloud.tencent.com/nexus/repository/maven-public/")
            maven("https://repo.huaweicloud.com/repository/maven/")
        }
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven("https://jitpack.io")
        if (System.getenv("CI") != "true") {
            maven("https://mirrors.cloud.tencent.com/nexus/repository/maven-public/")
            maven("https://repo.huaweicloud.com/repository/maven/")
        }
    }
}
rootProject.name = "TaghzieHoshmand"
include(":app")
