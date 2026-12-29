package dev.plainly.launcher.apps

/** [user] is null for this user, else the serial number of a work or dual-app profile. */
data class AppEntry(val packageName: String, val activityName: String, val label: String, val user: Long? = null) {
    val key: String get() = "$packageName/$activityName" + if (user == null) "" else "#$user"
}
