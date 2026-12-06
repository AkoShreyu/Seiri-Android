# Keep Room's generated BridgeDatabase, entities, and DAOs under R8 full mode.
-keep class com.akoshreyu.seiri.bridge.db.** { *; }
-keep class * extends androidx.room.RoomDatabase { <init>(); }
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao class * { *; }

# Keep WorkManager worker constructed by SeiriWorkerFactory.
-keep class com.akoshreyu.seiri.bridge.BridgeJobWorker { *; }

# Keep @Serializable DTOs and serializers used by BridgeProtocol.
-keepattributes *Annotation*, InnerClasses
-keepclassmembers class com.akoshreyu.seiri.bridge.** {
    *** Companion;
}
-keep class com.akoshreyu.seiri.bridge.**$$serializer { *; }
