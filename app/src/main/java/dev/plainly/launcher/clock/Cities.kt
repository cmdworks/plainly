package dev.plainly.launcher.clock

import dev.plainly.launcher.ui.t
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs

@Serializable
data class City(val name: String, val country: String, val zone: String)

fun differenceLabel(there: ZoneId, here: ZoneId, now: Instant): String {
    val minutes = (there.rules.getOffset(now).totalSeconds - here.rules.getOffset(now).totalSeconds) / 60
    val size = listOfNotNull(t("%s h", abs(minutes) / 60).takeIf { abs(minutes) >= 60 }, t("%s min", abs(minutes) % 60).takeIf { minutes % 60 != 0 })
    val difference = if (minutes == 0) t("Same time") else size.joinToString(" ") + if (minutes > 0) t(" ahead") else t(" behind")
    val days = ChronoUnit.DAYS.between(now.atZone(here).toLocalDate(), now.atZone(there).toLocalDate())
    return difference + when { days > 0 -> t(", tomorrow"); days < 0 -> t(", yesterday"); else -> "" }
}

/** Large cities whose name is not in the phone's list of time zones. */
private val MORE = mapOf(
    "Asia/Shanghai" to "Beijing Guangzhou Shenzhen Chengdu Wuhan", "Asia/Kolkata" to "Mumbai New_Delhi Bengaluru Chennai Hyderabad Pune Ahmedabad Surat Jaipur Lucknow",
    "Asia/Tokyo" to "Osaka Kyoto Nagoya Sapporo", "Asia/Karachi" to "Lahore Islamabad Faisalabad Rawalpindi Peshawar", "Asia/Ho_Chi_Minh" to "Hanoi Da_Nang",
    "Asia/Seoul" to "Busan", "Asia/Dhaka" to "Chittagong", "Asia/Dubai" to "Abu_Dhabi Sharjah", "Asia/Riyadh" to "Jeddah Mecca Medina",
    "Asia/Manila" to "Cebu Quezon_City", "Asia/Jakarta" to "Bandung Surabaya", "Europe/Istanbul" to "Ankara Izmir",
    "Europe/Berlin" to "Munich Hamburg Frankfurt Cologne", "Europe/Paris" to "Lyon Marseille Nice", "Europe/Madrid" to "Barcelona Valencia Seville",
    "Europe/Rome" to "Milan Naples Turin", "Europe/London" to "Manchester Birmingham Edinburgh Glasgow Cardiff Liverpool", "Europe/Zurich" to "Geneva Basel",
    "Europe/Amsterdam" to "Rotterdam The_Hague", "Europe/Lisbon" to "Porto", "Europe/Moscow" to "Saint_Petersburg", "Europe/Warsaw" to "Krakow",
    "America/New_York" to "Washington Boston Miami Atlanta Philadelphia Orlando", "America/Chicago" to "Houston Dallas Austin New_Orleans Minneapolis",
    "America/Denver" to "Salt_Lake_City", "America/Los_Angeles" to "San_Francisco Seattle San_Diego Las_Vegas Portland San_Jose",
    "America/Toronto" to "Ottawa Montreal", "America/Edmonton" to "Calgary", "America/Sao_Paulo" to "Rio_de_Janeiro Brasilia",
    "America/Mexico_City" to "Guadalajara", "Africa/Johannesburg" to "Cape_Town Durban Pretoria", "Africa/Lagos" to "Abuja Kano",
    "Africa/Cairo" to "Alexandria", "Africa/Casablanca" to "Rabat Marrakesh", "Australia/Sydney" to "Canberra Wollongong", "Australia/Brisbane" to "Gold_Coast",
    "Pacific/Auckland" to "Wellington Christchurch", "Pacific/Honolulu" to "Hawaii",
)

fun clockIn(context: Context, at: Instant, zone: ZoneId): String = android.text.format.DateFormat.getTimeFormat(context)
    .apply { timeZone = java.util.TimeZone.getTimeZone(zone) }.format(java.util.Date.from(at))

/** Every city the phone knows a time zone for. Slow: not for the main thread. */
fun allCities(): List<City> {
    val zones = android.icu.util.TimeZone.getAvailableIDs(android.icu.util.TimeZone.SystemTimeZoneType.CANONICAL_LOCATION, null, null)
    val known = ZoneId.getAvailableZoneIds()
    fun country(zone: String) = runCatching { Locale.Builder().setRegion(android.icu.util.TimeZone.getRegion(zone)).build().displayCountry }.getOrDefault("")
    val names = android.icu.text.TimeZoneNames.getInstance(Locale.getDefault())
    val own = zones.filter { it in known && '/' in it }.map { zone ->
        City(names.getExemplarLocationName(zone) ?: zone.substringAfterLast('/').replace('_', ' '), country(zone), zone)
    }
    val more = MORE.filterKeys { it in known }.flatMap { (zone, cities) -> cities.split(' ').map { City(it.replace('_', ' '), country(zone), zone) } }
    return (own + more).distinctBy { it.name to it.country }.sortedBy { it.name.lowercase() }
}

/** The cities someone keeps an eye on. */
object World {
    private var shown by mutableStateOf<List<City>?>(null)
    private fun store(context: Context) = context.getSharedPreferences("world", Context.MODE_PRIVATE)

    fun cities(context: Context): List<City> = shown ?: (store(context).getString("cities", null)
        ?.let { runCatching { Json.decodeFromString<List<City>>(it) }.getOrNull() }).orEmpty().also { shown = it }

    fun set(context: Context, cities: List<City>) {
        // A zone from a backup may be unknown to this phone.
        shown = cities.filter { runCatching { ZoneId.of(it.zone) }.isSuccess }.distinctBy { it.name to it.zone }
        store(context).edit { putString("cities", Json.encodeToString(shown.orEmpty())) }
    }
}
