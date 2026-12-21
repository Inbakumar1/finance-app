package com.inbakumar.finance.app.ui

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat

/**
 * Phone settings that keep Aagaaru working in the background (sheet rows 16 and 19). vivo's
 * OriginOS stops apps it isn't told to keep, so the SMS read and the Ilakya file can run late.
 */
object DeviceSetup {
    /** True when Android lets Aagaaru run without battery limits. */
    fun batteryUnrestricted(context: Context): Boolean =
        context.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(context.packageName) == true

    /** Asks Android to let Aagaaru run without battery limits; Don answers in the system dialog. */
    @android.annotation.SuppressLint("BatteryLife")
    fun askBatteryUnrestricted(context: Context): Boolean = start(
        context,
        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + context.packageName)),
    ) || start(context, Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))

    /** True on vivo and iQOO phones, which have their own auto-start list. */
    val isVivo: Boolean get() = Build.MANUFACTURER.equals("vivo", ignoreCase = true) || Build.BRAND.equals("iqoo", ignoreCase = true)

    /**
     * Opens vivo's auto-start (background start-up) list, where Don switches Aagaaru on.
     * The page has moved between OriginOS versions, so each known place is tried, then the app's own page.
     */
    fun openAutostart(context: Context): Boolean {
        val pages = listOf(
            ComponentName("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"),
            ComponentName("com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.BgStartUpManager"),
            ComponentName("com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity"),
            ComponentName("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.PurviewTabActivity"),
        )
        return pages.any { start(context, Intent().setComponent(it)) } || openAppPage(context)
    }

    /** This phone's brand guide (A6), or null for brands that need nothing extra. */
    val guide: com.inbakumar.finance.core.device.BrandGuide.Guide?
        get() = com.inbakumar.finance.core.device.BrandGuide.of(Build.MANUFACTURER.orEmpty(), Build.BRAND.orEmpty())

    /** Opens the brand's own auto-start page when it has one, else the app's settings page. */
    fun openBrandAutostart(context: Context): Boolean {
        if (isVivo) return openAutostart(context)
        val pages = listOf(
            ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"),
            ComponentName("com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity"),
            ComponentName("com.coloros.safecenter", "com.coloros.safecenter.startupapp.StartupAppListActivity"),
            ComponentName("com.oplus.safecenter", "com.oplus.safecenter.permission.startup.StartupAppListActivity"),
            ComponentName("com.huawei.systemmanager", "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity"),
            ComponentName("com.hihonor.systemmanager", "com.hihonor.systemmanager.startupmgr.ui.StartupNormalAppListActivity"),
        )
        return pages.any { start(context, Intent().setComponent(it)) } || openAppPage(context)
    }

    fun openAppPage(context: Context): Boolean =
        start(context, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))

    fun notificationsAllowed(context: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** Starts [intent] if the phone has a screen for it; never throws. */
    private fun start(context: Context, intent: Intent): Boolean = runCatching {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    }.getOrDefault(false)
}
