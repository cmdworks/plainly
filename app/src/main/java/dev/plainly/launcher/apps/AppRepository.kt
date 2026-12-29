package dev.plainly.launcher.apps

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.LauncherApps
import android.content.pm.ShortcutInfo
import android.graphics.Rect
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.concurrent.ConcurrentHashMap

/** Installed apps of the current user. [apps] is null until the first load finishes. */
class AppRepository(private val context: Context) {
    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private val state = MutableStateFlow<List<AppEntry>?>(null)
    val apps: StateFlow<List<AppEntry>?> = state

    private val users = context.getSystemService(UserManager::class.java)
    /** Apps reported unavailable, such as ones on a removed card. */
    private val away: MutableSet<String> = ConcurrentHashMap.newKeySet()

    /** Loaded before the list is published, so home can draw them at once. */
    var warmUp: (List<AppEntry>) -> Unit = {}

    private val worker = HandlerThread("apps").apply { start() }
    private val background = Handler(worker.looper)

    /** Called with a package name when its icon may have changed. */
    var onPackageChanged: (String) -> Unit = {}

    private val callback = object : LauncherApps.Callback() {
        private fun changed(vararg packages: String) {
            packages.forEach(onPackageChanged)
            reload()
        }
        override fun onPackageAdded(packageName: String, user: UserHandle) = changed(packageName)
        override fun onPackageRemoved(packageName: String, user: UserHandle) = changed(packageName)
        override fun onPackageChanged(packageName: String, user: UserHandle) = changed(packageName)
        override fun onPackagesAvailable(packageNames: Array<String>, user: UserHandle, replacing: Boolean) {
            away.removeAll(packageNames.toSet())
            changed(*packageNames)
        }
        override fun onPackagesUnavailable(packageNames: Array<String>, user: UserHandle, replacing: Boolean) {
            away.addAll(packageNames)
            changed(*packageNames)
        }
    }

    /** A work profile being paused, unlocked or removed changes the list without a package change. */
    private val profileWatcher = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = reload()
    }

    fun start() {
        val profileChanges = IntentFilter().apply {
            addAction(Intent.ACTION_MANAGED_PROFILE_ADDED)
            addAction(Intent.ACTION_MANAGED_PROFILE_REMOVED)
            addAction(Intent.ACTION_MANAGED_PROFILE_UNLOCKED)
            addAction(Intent.ACTION_MANAGED_PROFILE_AVAILABLE)
            addAction(Intent.ACTION_MANAGED_PROFILE_UNAVAILABLE)
        }
        ContextCompat.registerReceiver(context, profileWatcher, profileChanges, ContextCompat.RECEIVER_NOT_EXPORTED)
        launcherApps.registerCallback(callback, Handler(Looper.getMainLooper()))
        reload()
    }

    fun stop() {
        context.unregisterReceiver(profileWatcher)
        launcherApps.unregisterCallback(callback)
        worker.quitSafely()
    }

    private fun reload() {
        background.post {
            val mine = Process.myUserHandle()
            val list = sortApps(
                launcherApps.profiles.flatMap { user ->
                    val serial = if (user == mine) null else users.getSerialNumberForUser(user)
                    // A locked profile can refuse; the others must still show.
                    runCatching { launcherApps.getActivityList(null, user) }.getOrDefault(emptyList()).map {
                        AppEntry(it.componentName.packageName, it.componentName.className, it.label.toString(), serial)
                    }
                },
            )
            runCatching { warmUp(list) }
            state.value = list
        }
    }

    private fun userOf(app: AppEntry): UserHandle =
        app.user?.let(users::getUserForSerialNumber) ?: Process.myUserHandle()

    /** True if [key] is missing for now only, so home should keep its place. */
    fun isAway(key: String): Boolean = runCatching {
        val others = launcherApps.profiles.filter { it != Process.myUserHandle() }
        keepsPlace(
            key,
            profiles = others.map(users::getSerialNumberForUser).toSet(),
            locked = others.filter { !users.isUserUnlocked(it) || users.isQuietModeEnabled(it) }
                .map(users::getSerialNumberForUser).toSet(),
            awayPackages = away,
        )
    // If Android won't say, keeping the place is the harmless answer.
    }.getOrDefault(true)

    fun launch(app: AppEntry, from: Rect? = null, options: Bundle? = null) {
        runCatching {
            launcherApps.startMainActivity(ComponentName(app.packageName, app.activityName), userOf(app), from, options)
        }.onFailure { reload() }
    }

    /** What the app offers on its icon. Android gives these only to the default home app. */
    fun shortcuts(app: AppEntry): List<ShortcutInfo> = runCatching {
        val query = LauncherApps.ShortcutQuery()
            .setPackage(app.packageName)
            .setActivity(ComponentName(app.packageName, app.activityName))
            .setQueryFlags(
                LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC,
            )
        launcherApps.getShortcuts(query, userOf(app)).orEmpty()
            .filter { it.isEnabled }
            .sortedWith(compareBy({ !it.isDeclaredInManifest }, { it.rank }))
            .take(4)
    }.getOrDefault(emptyList())

    fun start(shortcut: ShortcutInfo) {
        runCatching { launcherApps.startShortcut(shortcut, null, null) }
    }

    fun showInfo(app: AppEntry) {
        runCatching {
            launcherApps.startAppDetailsActivity(
                ComponentName(app.packageName, app.activityName), userOf(app), null, null,
            )
        }
    }

    fun uninstall(app: AppEntry) {
        runCatching {
            context.startActivity(
                Intent(Intent.ACTION_DELETE, Uri.fromParts("package", app.packageName, null))
                    .putExtra(Intent.EXTRA_USER, userOf(app))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }
}
