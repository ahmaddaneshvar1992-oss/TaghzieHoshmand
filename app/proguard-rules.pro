# --- قواعد R8 (نسخهٔ ۱.۹) ---
# موتور Vosk — بارگذاری JNI با نام کلاس‌ها
-keep class org.vosk.** { *; }
-dontwarn org.vosk.**
# JNA (وابستگی Vosk)
-keep class com.sun.jna.** { *; }
-dontwarn com.sun.jna.**
# kotlinx-serialization — سریال‌سازی BackupData/Settings/UserProfile
-keepclassmembers @kotlinx.serialization.Serializable class ** {
    *** Companion;
}
-keepclasseswithmembers class ** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class ir.taghziehoshmand.app.**$$serializer { *; }
-keepclassmembers class ir.taghziehoshmand.app.** {
    *** Companion;
}
-dontwarn kotlinx.serialization.**
