package dev.plainly.launcher.widgets

import dev.plainly.launcher.ui.t
import android.app.Activity
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.view.View
import android.widget.TextView
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView

private const val HOST_ID = 1

/** Other apps' widgets. Plainly only listens to them while home is on screen. */
class AppWidgets(private val context: Context) {
    private val manager: AppWidgetManager? = context.getSystemService(AppWidgetManager::class.java)
    private val host = AppWidgetHost(context.applicationContext, HOST_ID)

    fun start() {
        runCatching { host.startListening() }
    }

    fun stop() {
        runCatching { host.stopListening() }
    }

    fun providers(): List<Pair<String, AppWidgetProviderInfo>> = runCatching {
        val packages = context.packageManager
        manager?.installedProviders.orEmpty().map { info ->
            val app = runCatching {
                packages.getApplicationLabel(packages.getApplicationInfo(info.provider.packageName, 0))
            }.getOrDefault("")
            "$app: ${info.loadLabel(packages)}" to info
        }.sortedBy { it.first.lowercase() }
    }.getOrDefault(emptyList())

    fun allocate() = host.allocateAppWidgetId()

    fun info(id: Int): AppWidgetProviderInfo? = manager?.getAppWidgetInfo(id)

    /** False if Android wants the person to allow it first; then launch [bindRequest]. */
    fun bind(id: Int, info: AppWidgetProviderInfo) =
        runCatching { manager!!.bindAppWidgetIdIfAllowed(id, info.profile, info.provider, null) }.getOrDefault(false)

    fun bindRequest(id: Int, info: AppWidgetProviderInfo) = Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider)

    /** True if the widget's own setup screen was opened; its answer comes back with [request]. */
    fun configure(activity: Activity, id: Int, request: Int): Boolean {
        val info = info(id) ?: return false
        if (info.configure == null) return false
        val optional = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
            info.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL != 0
        if (optional) return false
        return runCatching { host.startAppWidgetConfigureActivityForResult(activity, id, 0, request, null) }.isSuccess
    }

    /** Gives back ids no widget on home uses any more. */
    fun keepOnly(used: Set<Int>) {
        runCatching { host.appWidgetIds.filterNot { it in used }.forEach(host::deleteAppWidgetId) }
    }

    @Composable
    fun Widget(id: Int) = BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = maxWidth.value
        val height = maxHeight.value
        AndroidView(
            factory = { activity ->
                runCatching<View> { host.createView(activity, id, info(id)) }
                    .getOrElse { TextView(activity).apply { text = t("This widget could not be shown") } }
            },
            update = { view ->
                if (view is AppWidgetHostView) runCatching { resize(view, width, height) }
            },
            modifier = Modifier.fillMaxSize(),
        )
    }

    private fun resize(view: AppWidgetHostView, width: Float, height: Float) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            view.updateAppWidgetSize(Bundle(), listOf(SizeF(width, height)))
        } else {
            @Suppress("DEPRECATION")
            view.updateAppWidgetSize(null, width.toInt(), height.toInt(), width.toInt(), height.toInt())
        }
    }
}
