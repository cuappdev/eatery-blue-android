package com.cornellappdev.android.eatery.util

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import com.cornellappdev.android.eatery.MainActivity
import com.cornellappdev.android.eatery.R
import androidx.core.content.edit

enum class AppIcon {
    //App Icon Sheet
    DEFAULT, BLUE, RED, GREEN, YELLOW, ORANGE
}

val iconMap = hashMapOf(
    AppIcon.DEFAULT to Pair(
        "com.cornellappdev.android.eatery.MainActivityDefault",
        R.drawable.ic_default_off
    ),
    AppIcon.BLUE to Pair(
        "com.cornellappdev.android.eatery.MainActivityBlue",
        R.drawable.ic_blue_off
    ),
    AppIcon.RED to Pair(
        "com.cornellappdev.android.eatery.MainActivityRed",
        R.drawable.ic_red_off
    ),
    AppIcon.GREEN to Pair(
        "com.cornellappdev.android.eatery.MainActivityGreen",
        R.drawable.ic_green_off
    ),
    AppIcon.YELLOW to Pair(
        "com.cornellappdev.android.eatery.MainActivityYellow",
        R.drawable.ic_yellow_off
    ),
    AppIcon.ORANGE to Pair(
        "com.cornellappdev.android.eatery.MainActivityOrange",
        R.drawable.ic_orange_off
    ),
)

private const val ICON_PREFS = "app_icon"
private const val PENDING_ICON_KEY = "pending_icon"

private fun iconPrefs(context: Context) =
    context.getSharedPreferences(ICON_PREFS, Context.MODE_PRIVATE)

private fun pendingIcon(context: Context): AppIcon? =
    iconPrefs(context).getString(PENDING_ICON_KEY, null)
        ?.let { name -> AppIcon.entries.firstOrNull { it.name == name } }

/**
 * Changes the app's icon. The change is saved here and applied by [applyPendingIcon] once the app
 * is in the background, because disabling the alias the app was launched through closes its task.
 */
fun changeIcon(context: Context, icon: AppIcon) {
    iconPrefs(context).edit { putString(PENDING_ICON_KEY, icon.name) }
}

/**
 * Applies the icon chosen with [changeIcon], if any. Call only while the app isn't visible.
 */
fun applyPendingIcon(context: Context) {
    val icon = pendingIcon(context) ?: return
    iconPrefs(context).edit { remove(PENDING_ICON_KEY) }
    if (icon != enabledIcon(context)) setEnabledIcon(context, icon)
}

private fun setEnabledIcon(context: Context, icon: AppIcon) {
    // Disable all other app icons
    for (key in iconMap.keys) {
        context.packageManager.setComponentEnabledSetting(
            ComponentName(context, iconMap[key]!!.first),
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            PackageManager.DONT_KILL_APP
        )
    }

    // Enable the icon passed in
    context.packageManager.setComponentEnabledSetting(
        ComponentName(context, iconMap[icon]!!.first),
        PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
        PackageManager.DONT_KILL_APP
    )
}

/**
 * Gets the AppIcon the app is set to use, including a change not yet applied.
 */
fun currentIcon(context: Context): AppIcon = pendingIcon(context) ?: enabledIcon(context)

private fun enabledIcon(context: Context): AppIcon {
    for (key in iconMap.keys) {
        if (context.packageManager.getComponentEnabledSetting(
                ComponentName(
                    context,
                    iconMap[key]!!.first
                )
            ) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        ) return key
    }
    return AppIcon.DEFAULT
}

/**
 * Undoes the state left behind when the default icon's alias was named `.MainActivity`.
 * Back then, choosing a non-default icon disabled the real MainActivity, so the app could
 * no longer open. This re-enables MainActivity and makes sure only one launcher icon shows.
 */
fun repairIconComponents(context: Context) {
    val pm = context.packageManager
    val mainActivity = ComponentName(context, MainActivity::class.java)
    if (pm.getComponentEnabledSetting(mainActivity) != PackageManager.COMPONENT_ENABLED_STATE_DEFAULT) {
        pm.setComponentEnabledSetting(
            mainActivity,
            PackageManager.COMPONENT_ENABLED_STATE_DEFAULT,
            PackageManager.DONT_KILL_APP
        )
    }

    // The new default alias is enabled in the manifest, so hide it if the user picked another icon.
    val otherIconChosen = iconMap.any { (icon, entry) ->
        icon != AppIcon.DEFAULT && pm.getComponentEnabledSetting(
            ComponentName(context, entry.first)
        ) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED
    }
    val defaultAlias = iconMap[AppIcon.DEFAULT]?.first
    if (otherIconChosen && defaultAlias != null) {
        pm.setComponentEnabledSetting(
            ComponentName(context, defaultAlias),
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            PackageManager.DONT_KILL_APP
        )
    }
}

/**
 * Receiving MY_PACKAGE_REPLACED starts the app process after an update, so the icon state is
 * repaired even when the app can't be opened from the launcher.
 */
class AppIconRepairReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        repairIconComponents(context)
    }
}
