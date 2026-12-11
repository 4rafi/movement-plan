# Manifest components. The widget class name must stay exact so an update
# from v1.0.6 does not drop a widget that is already on the home screen.
-keep class com.rafi.movementplan.TodayWidgetProvider { <init>(); }
-keep class com.rafi.movementplan.MainActivity { <init>(); }
-keep class com.rafi.movementplan.MovementPlanApp { <init>(); }

-keep class com.rafi.movementplan.widget.TodayWidget { <init>(); }
-keep class * extends androidx.glance.appwidget.GlanceAppWidget { <init>(); }
-keep class * extends androidx.glance.appwidget.GlanceAppWidgetReceiver { <init>(); }

# Room's generated implementation is loaded by name.
-keep class com.rafi.movementplan.data.db.AppDatabase_Impl { *; }
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Entity class * { *; }
-keepclassmembers class * {
    @androidx.room.* <methods>;
}

# Filament looks up JNI classes by name. R8 must not strip or rename them.
-keep class com.google.android.filament.** { *; }
-keep class com.google.android.filament.utils.** { *; }
-keepclasseswithmembernames,includedescriptorclasses class * {
    native <methods>;
}
-dontwarn com.google.android.filament.**
