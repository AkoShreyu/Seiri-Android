# Keep Room's generated database, entities, and FTS table. R8 full mode
# otherwise drops constructors that Room looks up while opening the index.
-keep class com.akoshreyu.seiri.data.db.** { *; }
-keep class * extends androidx.room.RoomDatabase { <init>(); }
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao class * { *; }
-dontwarn androidx.room.paging.**

# Navigation type-safe routes are @Serializable.
-keep class com.akoshreyu.seiri.ui.**$$serializer { *; }
-keepclassmembers class com.akoshreyu.seiri.ui.*Route { *; }
-keepclassmembers class com.akoshreyu.seiri.ui.*Route$* { *; }

# WorkManager stores this class name. The factory constructs it.
-keep class com.akoshreyu.seiri.data.FileJobWorker { *; }

# ML Kit / Google Play Services unbundled barcode scanner.
-keep class com.google.mlkit.** { *; }
-keep class com.google.android.gms.common.moduleinstall.** { *; }
-dontwarn com.google.mlkit.**
