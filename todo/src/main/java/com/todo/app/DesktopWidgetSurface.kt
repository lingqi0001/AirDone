package com.todo.app

import android.appwidget.AppWidgetManager
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.widget.RemoteViews
import java.time.Instant

internal enum class DesktopWidgetTier(val widthDp: Int, val heightDp: Int) {
    Small(160, 160),
    Medium(340, 160),
    Large(340, 320),
}

internal fun desktopWidgetDimensions(manager: AppWidgetManager, id: Int): Pair<Int, Int> {
    val opts: Bundle = manager.getAppWidgetOptions(id)
    val minW = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
    val maxW = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 0)
    val minH = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0)
    val maxH = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0)
    val w = (if (minW > 0) minW else maxW).coerceAtLeast(160)
    val h = (if (minH > 0) minH else maxH).coerceAtLeast(160)
    return w to h
}

internal fun desktopWidgetTier(manager: AppWidgetManager, id: Int): DesktopWidgetTier {
    val (w, h) = desktopWidgetDimensions(manager, id)
    return when {
        h >= 220 -> DesktopWidgetTier.Large
        w >= 195 -> DesktopWidgetTier.Medium
        else -> DesktopWidgetTier.Small
    }
}

/**
 * Publishes S, M, and L RemoteViews together via Android 12+ SizeF mapping so launchers
 * like Xiaomi HyperOS that resize without firing APPWIDGET_UPDATE_OPTIONS still switch
 * layouts cleanly on every drag.
 */
internal fun updateResponsiveAppWidget(
    manager: AppWidgetManager,
    id: Int,
    tiers: List<DesktopWidgetTier> = listOf(DesktopWidgetTier.Small, DesktopWidgetTier.Medium, DesktopWidgetTier.Large),
    builder: (DesktopWidgetTier) -> RemoteViews,
) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && tiers.size > 1) {
        val map = linkedMapOf<SizeF, RemoteViews>()
        if (DesktopWidgetTier.Small in tiers) {
            map[SizeF(140f, 140f)] = builder(DesktopWidgetTier.Small)
        }
        if (DesktopWidgetTier.Medium in tiers) {
            map[SizeF(220f, 140f)] = builder(DesktopWidgetTier.Medium)
        }
        if (DesktopWidgetTier.Large in tiers) {
            map[SizeF(220f, 220f)] = builder(DesktopWidgetTier.Large)
        }
        manager.updateAppWidget(id, RemoteViews(map))
    } else {
        val tier = desktopWidgetTier(manager, id).let { if (it in tiers) it else tiers.last() }
        manager.updateAppWidget(id, builder(tier))
    }
}
