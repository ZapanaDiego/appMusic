# ProGuard / R8 rules for EpicMusicPlayer
-keep class com.diego.epicmusic.domain.model.** { *; }
-keep class com.diego.epicmusic.data.local.** { *; }
-keep class com.diego.epicmusic.service.** { *; }
-dontwarn javax.annotation.**
-dontwarn org.checkerframework.**
