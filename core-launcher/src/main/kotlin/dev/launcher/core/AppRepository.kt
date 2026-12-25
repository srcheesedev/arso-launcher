package dev.launcher.core

import android.content.ComponentName
import android.content.Context
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import android.util.LruCache
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/** Thin wrapper over [LauncherApps]. Covers the main user and work profiles. */
class AppRepository(context: Context) {

    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private val userManager = context.getSystemService(UserManager::class.java)
    private val density = context.resources.displayMetrics.densityDpi
    private val ownPackage = context.packageName

    @Volatile private var infos: Map<String, LauncherActivityInfo> = emptyMap()

    // Icons already scaled to their final size; budget ~1/16 of the heap.
    private val icons = object : LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 16).toInt()) {
        override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount
    }

    /** Blocking IPC: call off the main thread. */
    fun load(): List<AppEntry> {
        val me = Process.myUserHandle()
        val map = HashMap<String, LauncherActivityInfo>()
        val apps = userManager.userProfiles.flatMap { user ->
            val serial = userManager.getSerialNumberForUser(user)
            // The launcher itself is already on screen; listing it is noise.
            launcherApps.getActivityList(null, user).filter { it.componentName.packageName != ownPackage }.map { info ->
                AppEntry(
                    packageName = info.componentName.packageName,
                    className = info.componentName.className,
                    userSerial = serial,
                    label = info.label.toString(),
                    isMainProfile = user == me,
                ).also { map[it.key] = info }
            }
        }
        infos = map
        return AppList.sort(apps)
    }

    /** Emits on package/profile changes. Collect only while the launcher is visible. */
    fun changes(): Flow<Unit> = callbackFlow {
        val cb = object : LauncherApps.Callback() {
            override fun onPackageRemoved(p: String, u: UserHandle) { trySend(Unit) }
            override fun onPackageAdded(p: String, u: UserHandle) { trySend(Unit) }
            override fun onPackageChanged(p: String, u: UserHandle) { trySend(Unit) }
            override fun onPackagesAvailable(p: Array<out String>, u: UserHandle, r: Boolean) { trySend(Unit) }
            override fun onPackagesUnavailable(p: Array<out String>, u: UserHandle, r: Boolean) { trySend(Unit) }
            override fun onPackagesSuspended(p: Array<out String>, u: UserHandle) { trySend(Unit) }
            override fun onPackagesUnsuspended(p: Array<out String>, u: UserHandle) { trySend(Unit) }
        }
        launcherApps.registerCallback(cb, Handler(Looper.getMainLooper()))
        awaitClose { launcherApps.unregisterCallback(cb) }
    }

    /** Memory-only lookup; safe on the main thread. */
    fun cachedIcon(key: String, sizePx: Int): Bitmap? = icons.get("$key@$sizePx")

    /** Badged (work profile) icon at exactly [sizePx]. Decodes once, then served from memory. */
    fun icon(key: String, sizePx: Int): Bitmap? {
        val cacheKey = "$key@$sizePx"
        icons.get(cacheKey)?.let { return it }
        val info = infos[key] ?: return null
        return info.getBadgedIcon(density).toBitmap(sizePx, sizePx).also { icons.put(cacheKey, it) }
    }

    fun launch(app: AppEntry, bounds: Rect?): Unit =
        launcherApps.startMainActivity(app.component, userOf(app) ?: return, bounds, null)

    fun openAppInfo(app: AppEntry): Unit =
        launcherApps.startAppDetailsActivity(app.component, userOf(app) ?: return, null, null)

    private fun userOf(app: AppEntry): UserHandle? = userManager.getUserForSerialNumber(app.userSerial)

    private val AppEntry.component get() = ComponentName(packageName, className)
}
