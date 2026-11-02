# Room opens the generated database and entity constructors by reflection under R8 full mode.
-keep class com.akoshreyu.seiri.data.db.** { *; }
-keep class * extends androidx.room.RoomDatabase { <init>(); }
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao class * { *; }
-dontwarn androidx.room.paging.**
