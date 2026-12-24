-keep class com.jcraft.jsch.** { *; }
-dontwarn com.jcraft.jsch.**

-keep class org.apache.commons.net.** { *; }
-dontwarn org.apache.commons.net.**

-keep class org.osmdroid.** { *; }
-dontwarn org.osmdroid.**

-keep class com.tracex.app.data.db.** { *; }
-keepclassmembers class * extends androidx.room.RoomDatabase { *; }

-keep class okhttp3.** { *; }
-keep interface okhttp3.** { *; }
-dontwarn okhttp3.**
-dontwarn okio.**

-keep class coil3.** { *; }
-keep class coil.** { *; }
-dontwarn coil.**

-dontwarn javax.naming.**
-dontwarn org.ietf.jgss.**
-dontwarn java.lang.management.**
-dontwarn org.bouncycastle.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**

-keep class rikka.shizuku.** { *; }
-dontwarn rikka.shizuku.**
-keep class moe.shizuku.** { *; }
-dontwarn moe.shizuku.**
-keep class com.tracex.app.shizuku.** { *; }
-keepclassmembers class com.tracex.app.shizuku.ShizukuNeighborUserService {
    public <init>();
    public <init>(android.content.Context);
}
