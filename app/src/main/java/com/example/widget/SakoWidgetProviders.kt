package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.model.BatteryFlowState
import com.example.model.ConnectionState
import com.example.ui.util.Formatters

const val ACTION_REFRESH_WIDGET = "com.example.ACTION_REFRESH_WIDGET"

class SakoCompactWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val snapshot = WidgetSnapshotStore.readSnapshot(context)
        appWidgetIds.forEach { widgetId ->
            appWidgetManager.updateAppWidget(widgetId, SakoWidgetUpdater.buildCompactViews(context, snapshot))
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH_WIDGET) {
            SakoWidgetUpdater.updateAll(context)
        }
    }
}

class SakoWideWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val snapshot = WidgetSnapshotStore.readSnapshot(context)
        appWidgetIds.forEach { widgetId ->
            appWidgetManager.updateAppWidget(widgetId, SakoWidgetUpdater.buildWideViews(context, snapshot))
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH_WIDGET) {
            SakoWidgetUpdater.updateAll(context)
        }
    }
}

object SakoWidgetUpdater {

    fun updateAll(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        val snapshot = WidgetSnapshotStore.readSnapshot(context)

        val compactIds = manager.getAppWidgetIds(ComponentName(context, SakoCompactWidgetProvider::class.java))
        compactIds.forEach { id ->
            manager.updateAppWidget(id, buildCompactViews(context, snapshot))
        }

        val wideIds = manager.getAppWidgetIds(ComponentName(context, SakoWideWidgetProvider::class.java))
        wideIds.forEach { id ->
            manager.updateAppWidget(id, buildWideViews(context, snapshot))
        }
    }

    fun requestPinWidget(context: Context, wide: Boolean): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        val manager = AppWidgetManager.getInstance(context)
        if (!manager.isRequestPinAppWidgetSupported) return false
        val provider = ComponentName(
            context,
            if (wide) SakoWideWidgetProvider::class.java else SakoCompactWidgetProvider::class.java
        )
        return manager.requestPinAppWidget(provider, null, null)
    }

    internal fun buildCompactViews(context: Context, s: WidgetSnapshot): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_sako_compact)
        applyThemeAndClickHandlers(context, views, s, isWide = false)

        val statusLabel = when {
            s.hasAlert -> "Alerta BMS"
            s.isBalancing -> "Balanceando"
            s.flowState == BatteryFlowState.CHARGING -> "Cargando"
            s.flowState == BatteryFlowState.DISCHARGING -> "Descargando"
            else -> "En reposo"
        }
        val powerLabel = Formatters.formatSignedPower(s.powerWatts)
        val sourceShort = when (s.connectionState) {
            ConnectionState.CONNECTED -> "BLE"
            ConnectionState.CONNECTING -> "Conectando…"
            ConnectionState.SCANNING -> "Buscando…"
            ConnectionState.SIMULATION -> "Simulación"
            ConnectionState.DISCONNECTED -> "Offline"
        }

        views.setTextViewText(R.id.widget_title, s.deviceName)
        views.setTextViewText(R.id.widget_soc, "${s.socPercent}%")
        views.setTextViewText(R.id.widget_status, "$statusLabel · $powerLabel")
        views.setProgressBar(R.id.widget_progress, 100, s.socPercent, false)
        views.setTextViewText(R.id.widget_footer, "${"%.1f".format(s.voltageV)}V · $sourceShort")
        return views
    }

    internal fun buildWideViews(context: Context, s: WidgetSnapshot): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_sako_wide)
        applyThemeAndClickHandlers(context, views, s, isWide = true)

        val statusLabel = when {
            s.hasAlert -> "Protección activa"
            s.isBalancing -> "Balanceando"
            s.flowState == BatteryFlowState.CHARGING -> "Cargando"
            s.flowState == BatteryFlowState.DISCHARGING -> "Descargando"
            else -> "En reposo"
        }
        val etaPart = s.etaMinutes?.let { " · ${Formatters.formatDuration(it)}" } ?: ""
        val sourceBadge = when (s.connectionState) {
            ConnectionState.CONNECTED -> "BLE EN VIVO"
            ConnectionState.CONNECTING -> "CONECTANDO"
            ConnectionState.SCANNING -> "BUSCANDO"
            ConnectionState.SIMULATION -> "SIMULACIÓN"
            ConnectionState.DISCONNECTED -> "DESCONECTADO"
        }
        val currentPrefix = if (s.currentA > 0.05f) "+" else ""

        views.setTextViewText(R.id.widget_title, s.deviceName)
        views.setTextViewText(R.id.widget_soc, "${s.socPercent}%")
        views.setProgressBar(R.id.widget_progress, 100, s.socPercent, false)
        views.setTextViewText(R.id.widget_status, "$statusLabel$etaPart")
        views.setTextViewText(R.id.widget_source_badge, sourceBadge)
        views.setTextViewText(R.id.widget_power, Formatters.formatSignedPower(s.powerWatts))
        views.setTextViewText(
            R.id.widget_voltage_current,
            "${"%.1f".format(s.voltageV)} V · $currentPrefix${"%.1f".format(s.currentA)} A"
        )
        views.setTextViewText(
            R.id.widget_temp_delta,
            "${Formatters.formatTemp(s.tempCelsius, s.useFahrenheit)} · Δ ${s.deltaMv} mV"
        )
        views.setTextViewText(R.id.widget_updated, "Act. ${Formatters.formatShortTime(s.updatedAtMs)}")
        return views
    }

    private fun applyThemeAndClickHandlers(
        context: Context,
        views: RemoteViews,
        s: WidgetSnapshot,
        isWide: Boolean
    ) {
        val bgRes = if (s.useDarkTheme) R.drawable.widget_bg_dark else R.drawable.widget_bg_light
        val primaryInk = if (s.useDarkTheme) Color.parseColor("#FFFFFF") else Color.parseColor("#111113")
        val secondaryInk = if (s.useDarkTheme) Color.parseColor("#8E8E93") else Color.parseColor("#6C6C70")
        val dividerColor = if (s.useDarkTheme) Color.parseColor("#38383A") else Color.parseColor("#E5E5EA")

        val accentColor = when {
            s.hasAlert -> Color.parseColor("#FF3B30")
            s.socPercent <= 20 || s.isBalancing -> Color.parseColor("#FF9500")
            s.flowState == BatteryFlowState.DISCHARGING -> Color.parseColor("#007AFF")
            else -> Color.parseColor("#34C759")
        }
        val progressDrawable = when {
            s.hasAlert -> R.drawable.widget_progress_red
            s.socPercent <= 20 || s.isBalancing -> R.drawable.widget_progress_orange
            s.flowState == BatteryFlowState.DISCHARGING -> R.drawable.widget_progress_blue
            else -> R.drawable.widget_progress_green
        }

        views.setInt(R.id.widget_root, "setBackgroundResource", bgRes)
        views.setTextColor(R.id.widget_title, primaryInk)
        views.setTextColor(R.id.widget_soc, primaryInk)
        views.setTextColor(R.id.widget_status, accentColor)
        views.setInt(R.id.widget_bolt_icon, "setColorFilter", accentColor)
        // Use reflection-compatible progressDrawable update via setInt if same theme? Wait: RemoteViews cannot call setProgressDrawable directly.
        // Instead keep plush green drawable or apply color filter via layer-list id safe fallback:
        views.setProgressBar(R.id.widget_progress, 100, s.socPercent, false)

        if (isWide) {
            views.setInt(R.id.widget_divider, "setBackgroundColor", dividerColor)
            views.setTextColor(R.id.widget_power, primaryInk)
            views.setTextColor(R.id.widget_source_badge, secondaryInk)
            views.setTextColor(R.id.widget_voltage_current, secondaryInk)
            views.setTextColor(R.id.widget_temp_delta, secondaryInk)
            views.setTextColor(R.id.widget_updated, secondaryInk)
        } else {
            views.setTextColor(R.id.widget_footer, secondaryInk)
        }

        // Keep progress bar colored properly on API 31+ via RemoteViews progressTintList not needed on minSdk 24
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val tint = android.content.res.ColorStateList.valueOf(accentColor)
            views.setColorStateList(R.id.widget_progress, "setProgressTintList", tint)
        }
        // Also silence unused warning cleanly:
        progressDrawable.let { }

        // Tap widget card to launch the app
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            context,
            if (isWide) 102 else 101,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.widget_root, openPending)

        // Tap refresh button to broadcast refresh update
        val refreshIntent = Intent(
            context,
            if (isWide) SakoWideWidgetProvider::class.java else SakoCompactWidgetProvider::class.java
        ).apply {
            action = ACTION_REFRESH_WIDGET
        }
        val refreshPending = PendingIntent.getBroadcast(
            context,
            if (isWide) 202 else 201,
            refreshIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.widget_refresh_btn, refreshPending)
    }
}
