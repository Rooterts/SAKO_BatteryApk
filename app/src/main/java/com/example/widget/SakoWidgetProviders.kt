package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.model.BatteryFlowState
import com.example.model.ConnectionState
import com.example.model.WidgetCornerStyle
import com.example.model.WidgetCustomization
import com.example.model.WidgetThemeMode
import com.example.ui.util.Formatters

const val ACTION_REFRESH_WIDGET = "com.example.ACTION_REFRESH_WIDGET"

enum class SakoWidgetKind { MINI, STRIP, COMPACT, WIDE }

abstract class BaseSakoWidgetProvider(private val defaultKind: SakoWidgetKind) : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val snapshot = WidgetSnapshotStore.readSnapshot(context)
        val cfg = WidgetSnapshotStore.readCustomization(context)
        appWidgetIds.forEach { widgetId ->
            appWidgetManager.updateAppWidget(
                widgetId,
                SakoWidgetUpdater.buildResponsiveViews(
                    context = context,
                    manager = appWidgetManager,
                    appWidgetId = widgetId,
                    snapshot = snapshot,
                    cfg = cfg,
                    defaultKind = defaultKind
                )
            )
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        val snapshot = WidgetSnapshotStore.readSnapshot(context)
        val cfg = WidgetSnapshotStore.readCustomization(context)
        appWidgetManager.updateAppWidget(
            appWidgetId,
            SakoWidgetUpdater.buildResponsiveViews(
                context = context,
                manager = appWidgetManager,
                appWidgetId = appWidgetId,
                snapshot = snapshot,
                cfg = cfg,
                defaultKind = defaultKind
            )
        )
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH_WIDGET) {
            SakoWidgetUpdater.updateAll(context)
        }
    }
}

class SakoMiniWidgetProvider : BaseSakoWidgetProvider(SakoWidgetKind.MINI)
class SakoStripWidgetProvider : BaseSakoWidgetProvider(SakoWidgetKind.STRIP)
class SakoCompactWidgetProvider : BaseSakoWidgetProvider(SakoWidgetKind.COMPACT)
class SakoWideWidgetProvider : BaseSakoWidgetProvider(SakoWidgetKind.WIDE)

object SakoWidgetUpdater {

    fun updateAll(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        val snapshot = WidgetSnapshotStore.readSnapshot(context)
        val cfg = WidgetSnapshotStore.readCustomization(context)

        val entries = listOf(
            SakoMiniWidgetProvider::class.java to SakoWidgetKind.MINI,
            SakoStripWidgetProvider::class.java to SakoWidgetKind.STRIP,
            SakoCompactWidgetProvider::class.java to SakoWidgetKind.COMPACT,
            SakoWideWidgetProvider::class.java to SakoWidgetKind.WIDE
        )
        entries.forEach { (cls, kind) ->
            val ids = manager.getAppWidgetIds(ComponentName(context, cls))
            ids.forEach { id ->
                manager.updateAppWidget(
                    id,
                    buildResponsiveViews(context, manager, id, snapshot, cfg, kind)
                )
            }
        }
    }

    fun requestPinWidget(context: Context, kind: SakoWidgetKind): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        val manager = AppWidgetManager.getInstance(context)
        if (!manager.isRequestPinAppWidgetSupported) return false
        val cls = when (kind) {
            SakoWidgetKind.MINI -> SakoMiniWidgetProvider::class.java
            SakoWidgetKind.STRIP -> SakoStripWidgetProvider::class.java
            SakoWidgetKind.COMPACT -> SakoCompactWidgetProvider::class.java
            SakoWidgetKind.WIDE -> SakoWideWidgetProvider::class.java
        }
        return manager.requestPinAppWidget(ComponentName(context, cls), null, null)
    }

    /**
     * Backward-compatible overload for existing callers.
     */
    fun requestPinWidget(context: Context, wide: Boolean): Boolean =
        requestPinWidget(context, if (wide) SakoWidgetKind.WIDE else SakoWidgetKind.COMPACT)

    internal fun buildResponsiveViews(
        context: Context,
        manager: AppWidgetManager,
        appWidgetId: Int,
        snapshot: WidgetSnapshot,
        cfg: WidgetCustomization,
        defaultKind: SakoWidgetKind
    ): RemoteViews {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val viewMapping = mapOf(
                SizeF(110f, 48f) to buildMiniViews(context, snapshot, cfg),
                SizeF(110f, 110f) to buildCompactViews(context, snapshot, cfg),
                SizeF(230f, 48f) to buildStripViews(context, snapshot, cfg),
                SizeF(230f, 110f) to buildWideViews(context, snapshot, cfg)
            )
            return RemoteViews(viewMapping)
        }

        val options = manager.getAppWidgetOptions(appWidgetId)
        val minW = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
        val minH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0)
        val resolved = when {
            minW <= 0 || minH <= 0 -> defaultKind
            minW >= 220 && minH >= 100 -> SakoWidgetKind.WIDE
            minW >= 200 -> SakoWidgetKind.STRIP
            minH >= 100 -> SakoWidgetKind.COMPACT
            else -> SakoWidgetKind.MINI
        }
        return when (resolved) {
            SakoWidgetKind.MINI -> buildMiniViews(context, snapshot, cfg)
            SakoWidgetKind.STRIP -> buildStripViews(context, snapshot, cfg)
            SakoWidgetKind.COMPACT -> buildCompactViews(context, snapshot, cfg)
            SakoWidgetKind.WIDE -> buildWideViews(context, snapshot, cfg)
        }
    }

    private fun resolveDark(s: WidgetSnapshot, cfg: WidgetCustomization): Boolean = when (cfg.themeMode) {
        WidgetThemeMode.FOLLOW_APP -> s.useDarkTheme
        WidgetThemeMode.LIGHT -> false
        WidgetThemeMode.DARK -> true
        WidgetThemeMode.GLASS -> s.useDarkTheme
    }

    private fun resolveBackgroundRes(s: WidgetSnapshot, cfg: WidgetCustomization): Int {
        val isDark = resolveDark(s, cfg)
        return if (cfg.themeMode == WidgetThemeMode.GLASS) {
            if (isDark) R.drawable.widget_bg_glass_dark else R.drawable.widget_bg_glass_light
        } else {
            when (cfg.cornerStyle) {
                WidgetCornerStyle.ROUNDED -> if (isDark) R.drawable.widget_bg_dark else R.drawable.widget_bg_light
                WidgetCornerStyle.COMPACT -> if (isDark) R.drawable.widget_bg_compact_dark else R.drawable.widget_bg_compact_light
                WidgetCornerStyle.FLAT -> if (isDark) R.drawable.widget_bg_flat_dark else R.drawable.widget_bg_flat_light
            }
        }
    }

    internal fun buildMiniViews(context: Context, s: WidgetSnapshot, cfg: WidgetCustomization): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_sako_mini)
        applyBaseStyling(context, views, s, cfg, requestCodeBase = 300)

        views.setTextViewText(R.id.widget_soc, "${s.socPercent}%")
        val rightLabel = when {
            cfg.showPower -> Formatters.formatSignedPower(s.powerWatts)
            cfg.showVoltageCurrent -> "${"%.1f".format(s.voltageV)}V"
            else -> shortSource(s.connectionState)
        }
        views.setTextViewText(R.id.widget_status, rightLabel)
        views.setProgressBar(R.id.widget_progress, 100, s.socPercent, false)
        return views
    }

    internal fun buildStripViews(context: Context, s: WidgetSnapshot, cfg: WidgetCustomization): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_sako_strip)
        applyBaseStyling(context, views, s, cfg, requestCodeBase = 400)

        views.setTextViewText(R.id.widget_title, s.deviceName)
        views.setTextViewText(R.id.widget_soc, "${s.socPercent}%")
        views.setProgressBar(R.id.widget_progress, 100, s.socPercent, false)
        val statusVal = if (cfg.showPower) Formatters.formatSignedPower(s.powerWatts) else shortStatus(s)
        views.setTextViewText(R.id.widget_status, statusVal)

        val footerParts = buildList {
            if (cfg.showVoltageCurrent) {
                val sign = if (s.currentA > 0.05f) "+" else ""
                add("${"%.1f".format(s.voltageV)}V · $sign${"%.1f".format(s.currentA)}A")
            }
            if (cfg.showTemp) add(Formatters.formatTemp(s.tempCelsius, s.useFahrenheit))
            if (cfg.showDelta) add("Δ${s.deltaMv}mV")
            if (cfg.showSourceBadge) add(shortSource(s.connectionState))
        }
        views.setTextViewText(R.id.widget_footer, footerParts.joinToString(" · "))
        views.setViewVisibility(R.id.widget_footer, if (footerParts.isEmpty()) View.GONE else View.VISIBLE)
        return views
    }

    internal fun buildCompactViews(context: Context, s: WidgetSnapshot, cfg: WidgetCustomization): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_sako_compact)
        applyBaseStyling(context, views, s, cfg, requestCodeBase = 100)

        val statusParts = buildList {
            add(shortStatus(s))
            if (cfg.showPower) add(Formatters.formatSignedPower(s.powerWatts))
        }
        val footerParts = buildList {
            if (cfg.showVoltageCurrent) add("${"%.1f".format(s.voltageV)}V")
            if (cfg.showTemp) add(Formatters.formatTemp(s.tempCelsius, s.useFahrenheit))
            if (cfg.showSourceBadge) add(shortSource(s.connectionState))
        }

        views.setTextViewText(R.id.widget_title, s.deviceName)
        views.setTextViewText(R.id.widget_soc, "${s.socPercent}%")
        views.setTextViewText(R.id.widget_status, statusParts.joinToString(" · "))
        views.setProgressBar(R.id.widget_progress, 100, s.socPercent, false)
        views.setTextViewText(R.id.widget_footer, footerParts.joinToString(" · "))
        views.setViewVisibility(R.id.widget_footer, if (footerParts.isEmpty()) View.GONE else View.VISIBLE)
        return views
    }

    internal fun buildWideViews(context: Context, s: WidgetSnapshot, cfg: WidgetCustomization): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_sako_wide)
        applyBaseStyling(context, views, s, cfg, requestCodeBase = 200, isWide = true)

        val statusLabel = shortStatus(s)
        val etaPart = if (cfg.showEta) s.etaMinutes?.let { " · ${Formatters.formatDuration(it)}" } ?: "" else ""
        val sourceBadge = when (s.connectionState) {
            ConnectionState.CONNECTED -> "BLE EN VIVO"
            ConnectionState.CONNECTING -> "RECONECTANDO"
            ConnectionState.SCANNING -> "BUSCANDO"
            ConnectionState.SIMULATION -> "SIMULACIÓN"
            ConnectionState.DISCONNECTED -> "OFFLINE"
        }
        val currentPrefix = if (s.currentA > 0.05f) "+" else ""

        views.setTextViewText(R.id.widget_title, s.deviceName)
        views.setTextViewText(R.id.widget_soc, "${s.socPercent}%")
        views.setProgressBar(R.id.widget_progress, 100, s.socPercent, false)
        views.setTextViewText(R.id.widget_status, "$statusLabel$etaPart")

        views.setTextViewText(R.id.widget_source_badge, sourceBadge)
        views.setViewVisibility(R.id.widget_source_badge, if (cfg.showSourceBadge) View.VISIBLE else View.INVISIBLE)

        views.setTextViewText(R.id.widget_power, Formatters.formatSignedPower(s.powerWatts))
        views.setViewVisibility(R.id.widget_power, if (cfg.showPower) View.VISIBLE else View.GONE)

        views.setTextViewText(
            R.id.widget_voltage_current,
            "${"%.1f".format(s.voltageV)} V · $currentPrefix${"%.1f".format(s.currentA)} A"
        )
        views.setViewVisibility(R.id.widget_voltage_current, if (cfg.showVoltageCurrent) View.VISIBLE else View.GONE)

        val tempDeltaParts = buildList {
            if (cfg.showTemp) add(Formatters.formatTemp(s.tempCelsius, s.useFahrenheit))
            if (cfg.showDelta) add("Δ ${s.deltaMv} mV")
        }
        views.setTextViewText(R.id.widget_temp_delta, tempDeltaParts.joinToString(" · "))
        views.setViewVisibility(R.id.widget_temp_delta, if (tempDeltaParts.isEmpty()) View.GONE else View.VISIBLE)

        views.setTextViewText(R.id.widget_updated, "Act. ${Formatters.formatShortTime(s.updatedAtMs)}")
        views.setViewVisibility(R.id.widget_updated, if (cfg.showUpdated) View.VISIBLE else View.GONE)
        return views
    }

    private fun shortStatus(s: WidgetSnapshot): String = when {
        s.hasAlert -> "Alerta BMS"
        s.isBalancing -> "Balanceando"
        s.flowState == BatteryFlowState.CHARGING -> "Cargando"
        s.flowState == BatteryFlowState.DISCHARGING -> "Descargando"
        else -> "En reposo"
    }

    private fun shortSource(state: ConnectionState): String = when (state) {
        ConnectionState.CONNECTED -> "BLE"
        ConnectionState.CONNECTING -> "Recon…"
        ConnectionState.SCANNING -> "Busc…"
        ConnectionState.SIMULATION -> "Sim"
        ConnectionState.DISCONNECTED -> "Offline"
    }

    private fun applyBaseStyling(
        context: Context,
        views: RemoteViews,
        s: WidgetSnapshot,
        cfg: WidgetCustomization,
        requestCodeBase: Int,
        isWide: Boolean = false
    ) {
        val isDark = resolveDark(s, cfg)
        val bgRes = resolveBackgroundRes(s, cfg)
        val primaryInk = if (isDark) Color.parseColor("#FFFFFF") else Color.parseColor("#111113")
        val secondaryInk = if (isDark) Color.parseColor("#AEAEB2") else Color.parseColor("#6C6C70")
        val dividerColor = if (isDark) Color.parseColor("#38383A") else Color.parseColor("#E5E5EA")

        val accentColor = when {
            s.hasAlert -> Color.parseColor("#FF453A")
            s.socPercent <= 20 || s.isBalancing -> Color.parseColor("#FF9F0A")
            s.flowState == BatteryFlowState.DISCHARGING -> Color.parseColor("#0A84FF")
            else -> Color.parseColor("#30D158")
        }

        views.setInt(R.id.widget_root, "setBackgroundResource", bgRes)
        views.setTextColor(R.id.widget_soc, primaryInk)
        views.setTextColor(R.id.widget_status, accentColor)
        views.setInt(R.id.widget_bolt_icon, "setColorFilter", accentColor)
        views.setInt(R.id.widget_refresh_btn, "setColorFilter", secondaryInk)

        if (requestCodeBase != 300) {
            views.setTextColor(R.id.widget_title, primaryInk)
        }
        if (isWide) {
            views.setInt(R.id.widget_divider, "setBackgroundColor", dividerColor)
            views.setTextColor(R.id.widget_power, primaryInk)
            views.setTextColor(R.id.widget_source_badge, secondaryInk)
            views.setTextColor(R.id.widget_voltage_current, secondaryInk)
            views.setTextColor(R.id.widget_temp_delta, secondaryInk)
            views.setTextColor(R.id.widget_updated, secondaryInk)
        } else if (requestCodeBase != 300) {
            views.setTextColor(R.id.widget_footer, secondaryInk)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val tint = android.content.res.ColorStateList.valueOf(accentColor)
            views.setColorStateList(R.id.widget_progress, "setProgressTintList", tint)
            views.setBoolean(R.id.widget_root, "setClipToOutline", true)
        }

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            context,
            requestCodeBase + 1,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.widget_root, openPending)

        val refreshCls = when (requestCodeBase) {
            300 -> SakoMiniWidgetProvider::class.java
            400 -> SakoStripWidgetProvider::class.java
            200 -> SakoWideWidgetProvider::class.java
            else -> SakoCompactWidgetProvider::class.java
        }
        val refreshIntent = Intent(context, refreshCls).apply {
            action = ACTION_REFRESH_WIDGET
        }
        val refreshPending = PendingIntent.getBroadcast(
            context,
            requestCodeBase + 2,
            refreshIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.widget_refresh_btn, refreshPending)
    }
}
