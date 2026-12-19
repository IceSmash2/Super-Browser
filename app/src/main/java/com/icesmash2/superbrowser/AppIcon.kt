package com.icesmash2.superbrowser

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

/** The home-screen icons. Only one launcher entry is turned on at a time. */
enum class AppIcon(val label: String, val aliasClass: String, val previewRes: Int) {
    GRID("Color Tiles", "com.icesmash2.superbrowser.LauncherGrid", R.mipmap.ic_launcher),
    TABS("Stacked Tabs", "com.icesmash2.superbrowser.LauncherTabs", R.mipmap.ic_launcher_tabs),
    LINE("Front of the Line", "com.icesmash2.superbrowser.LauncherLine", R.mipmap.ic_launcher_line);

    companion object {
        fun current(context: Context): AppIcon {
            val pm = context.packageManager
            return entries.firstOrNull { isOn(pm, context, it) } ?: GRID
        }

        fun select(context: Context, icon: AppIcon) {
            val pm = context.packageManager
            // Turn the new icon on before turning the others off, so the app always has a launcher entry.
            pm.setComponentEnabledSetting(
                ComponentName(context, icon.aliasClass),
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP
            )
            entries.filter { it != icon }.forEach {
                pm.setComponentEnabledSetting(
                    ComponentName(context, it.aliasClass),
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    PackageManager.DONT_KILL_APP
                )
            }
        }

        private fun isOn(pm: PackageManager, context: Context, icon: AppIcon): Boolean {
            return when (pm.getComponentEnabledSetting(ComponentName(context, icon.aliasClass))) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED -> false
                else -> icon == GRID // manifest default
            }
        }
    }
}
