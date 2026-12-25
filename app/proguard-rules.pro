# ProGuard / R8 optimization rules for SAKO Energy

# Preserve enum names used with valueOf() in DataStore, Room, and SharedPreferences
-keepclassmembers enum com.example.model.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
    public static final <fields>;
}

# Preserve Room entities & database classes
-keep class com.example.data.local.** { *; }

# Preserve AppWidgetProviders instantiated by Android launcher
-keep public class com.example.widget.** extends android.appwidget.AppWidgetProvider {
    public <init>();
    public void onUpdate(...);
    public void onReceive(...);
    public void onAppWidgetOptionsChanged(...);
}

# Preserve BluetoothGatt hidden refresh() method invoked safely via reflection
-keepclassmembers class android.bluetooth.BluetoothGatt {
    public boolean refresh();
}
