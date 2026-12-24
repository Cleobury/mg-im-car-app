package dev.mgwidget

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.widget.Toast

/**
 * Opens the official MG i-SMART app, whose BLE digital key does keyless entry and start.
 * This app never implements the BLE key itself.
 *
 * MG i-SMART (Europe/UK) is `com.saicmotor.iov.europe` on Google Play. It documents no deep link
 * to its digital key screen, so the app is launched normally.
 */
object DigitalKey {
    const val DEFAULT_PACKAGE = "com.saicmotor.iov.europe"

    fun packageName(context: Context): String = Store(context).keyAppPackage ?: DEFAULT_PACKAGE

    /** Launches the chosen app; if it isn't installed, says so and opens its Play Store page. */
    fun open(context: Context) {
        val pkg = packageName(context)
        val launch = context.packageManager.getLaunchIntentForPackage(pkg)
        if (launch != null) {
            context.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        }
        Toast.makeText(context, "${appLabel(context, pkg) ?: "MG i-SMART"} isn't installed. Opening Google Play.", Toast.LENGTH_LONG).show()
        val market = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkg")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val web = Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$pkg"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(market) }.recoverCatching { context.startActivity(web) }
    }

    fun isInstalled(context: Context, pkg: String = packageName(context)) =
        context.packageManager.getLaunchIntentForPackage(pkg) != null

    fun appLabel(context: Context, pkg: String): String? = runCatching {
        val pm = context.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    }.getOrNull()

    /** Installed apps with a launcher icon, for picking the key app in Settings: (label, package). */
    fun launcherApps(context: Context): List<Pair<String, String>> {
        val pm = context.packageManager
        val query = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(query, PackageManager.MATCH_ALL)
            .map { it.loadLabel(pm).toString() to it.activityInfo.packageName }
            .filter { it.second != context.packageName }
            .distinctBy { it.second }
            .sortedBy { it.first.lowercase() }
    }
}

/** Invisible trampoline so the widget's key button can launch the app or show the not-installed message. */
class OpenKeyAppActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        DigitalKey.open(this)
        finish()
    }
}
