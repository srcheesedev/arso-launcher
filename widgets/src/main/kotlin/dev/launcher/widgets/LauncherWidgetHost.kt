package dev.launcher.widgets

import android.annotation.SuppressLint
import android.app.Activity
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.UserManager
import android.util.SizeF

/** Widget provider as shown in the picker. */
data class WidgetProvider(val info: AppWidgetProviderInfo, val appLabel: String, val label: String)

/**
 * Thin wrapper over [AppWidgetHost]. Call [startListening]/[stopListening] with visibility:
 * a stopped host receives no updates, so widgets cost nothing while the launcher is hidden.
 */
class LauncherWidgetHost(context: Context) {
    private val app = context.applicationContext
    private val host = AppWidgetHost(app, HOST_ID)
    val manager: AppWidgetManager = AppWidgetManager.getInstance(app)

    fun startListening() = host.startListening()
    fun stopListening() = host.stopListening()

    fun allocate(): Int = host.allocateAppWidgetId()
    fun delete(id: Int) = host.deleteAppWidgetId(id)

    fun info(id: Int): AppWidgetProviderInfo? = manager.getAppWidgetInfo(id)

    /** Ids the system still holds for us but the layout does not: leftovers of cancelled adds. */
    fun deleteOrphans(kept: Set<Int>) = host.appWidgetIds.filter { it !in kept }.forEach(::delete)

    /** Blocking IPC: providers of every profile, sorted by app then widget name. */
    fun providers(): List<WidgetProvider> {
        val pm = app.packageManager
        val users = app.getSystemService(UserManager::class.java).userProfiles
        return users.flatMap { manager.getInstalledProvidersForProfile(it) }
            .mapNotNull { info ->
                val appInfo = runCatching { pm.getApplicationInfo(info.provider.packageName, 0) }.getOrNull() ?: return@mapNotNull null
                WidgetProvider(info, pm.getApplicationLabel(appInfo).toString(), info.loadLabel(pm))
            }
            .sortedWith(compareBy({ it.appLabel.lowercase() }, { it.label.lowercase() }))
    }

    /** True if bound silently; otherwise launch [bindIntent] and wait for the user. */
    fun bindIfAllowed(id: Int, info: AppWidgetProviderInfo): Boolean =
        manager.bindAppWidgetIdIfAllowed(id, info.profile, info.provider, null)

    fun bindIntent(id: Int, info: AppWidgetProviderInfo): Intent =
        Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, info.profile)

    // InlinedApi: the constant is only read on API 28+, guarded by the early return.
    @SuppressLint("InlinedApi")
    fun needsConfigure(info: AppWidgetProviderInfo): Boolean {
        if (info.configure == null) return false
        if (Build.VERSION.SDK_INT < 28) return true
        return info.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL == 0
    }

    /** Uses the system's IntentSender, so non-exported and work-profile config activities work. */
    fun startConfigure(activity: Activity, id: Int, requestCode: Int) =
        host.startAppWidgetConfigureActivityForResult(activity, id, 0, requestCode, null)

    fun createView(context: Context, id: Int, info: AppWidgetProviderInfo): AppWidgetHostView =
        host.createView(context, id, info)

    companion object {
        private const val HOST_ID = 0x4c41 // arbitrary, stable: changing it orphans every widget

        /** Tells the provider the exact size it is drawn at, so it can pick a layout. */
        fun AppWidgetHostView.setSizeDp(widthDp: Float, heightDp: Float) {
            if (Build.VERSION.SDK_INT >= 31) {
                updateAppWidgetSize(Bundle(), listOf(SizeF(widthDp, heightDp)))
            } else {
                @Suppress("DEPRECATION")
                updateAppWidgetSize(null, widthDp.toInt(), heightDp.toInt(), widthDp.toInt(), heightDp.toInt())
            }
        }
    }
}
