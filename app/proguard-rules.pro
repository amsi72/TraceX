-keep class com.jcraft.jsch.** { *; }
-dontwarn com.jcraft.jsch.**

-keep class org.apache.commons.net.** { *; }
-dontwarn org.apache.commons.net.**

-keep class org.osmdroid.** { *; }
-dontwarn org.osmdroid.**

-keep class com.tracex.app.data.db.** { *; }
-keepclassmembers class * extends androidx.room.RoomDatabase { *; }

-dontwarn javax.naming.**
-dontwarn org.ietf.jgss.**
-dontwarn java.lang.management.**
