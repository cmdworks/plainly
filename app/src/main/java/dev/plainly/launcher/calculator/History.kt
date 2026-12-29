// Adapted from ZiraCode/calculator (MIT), see third_party/ziracode-calculator.txt
package dev.plainly.launcher.calculator

import android.content.Context
import androidx.core.content.edit
import org.json.JSONArray
import org.json.JSONObject

data class HistoryEntry(val expression: String, val value: Double)

/** The last calculations, newest first, kept only on this phone (and left out of backups). */
object History {
    private const val MAX = 50

    private fun prefs(context: Context) = context.getSharedPreferences("history", Context.MODE_PRIVATE)

    fun load(context: Context): List<HistoryEntry> = runCatching {
        val array = JSONArray(prefs(context).getString("entries", "[]"))
        List(array.length()) { array.getJSONObject(it).run { HistoryEntry(getString("expr"), getDouble("value")) } }
    }.getOrDefault(emptyList())

    fun add(context: Context, expression: String, value: Double) {
        val entries = listOf(HistoryEntry(expression, value)) + load(context).filterNot { it.expression == expression }
        val array = JSONArray()
        entries.take(MAX).forEach { array.put(JSONObject().put("expr", it.expression).put("value", it.value)) }
        prefs(context).edit { putString("entries", array.toString()) }
    }

    fun clear(context: Context) = prefs(context).edit { clear() }
}
