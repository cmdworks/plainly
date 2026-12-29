package dev.plainly.launcher.apps

import java.text.Collator
import java.text.Normalizer

/** 'A'..'Z' for Latin names (accents ignored), '#' for everything else. */
fun sectionLetter(label: String): Char {
    val first = label.trim().firstOrNull() ?: return '#'
    val base = Normalizer.normalize(first.toString(), Normalizer.Form.NFD).first().uppercaseChar()
    return if (base in 'A'..'Z') base else '#'
}

/** Letters first in locale order, then the '#' group, so each section is contiguous. */
fun sortApps(apps: List<AppEntry>): List<AppEntry> {
    val collator = Collator.getInstance().apply { strength = Collator.PRIMARY }
    return apps.sortedWith(
        compareBy<AppEntry> { sectionLetter(it.label).let { c -> if (c == '#') '[' else c } }
            .thenComparator { a, b -> collator.compare(a.label.trim(), b.label.trim()) },
    )
}

fun searchApps(apps: List<AppEntry>, query: String): List<AppEntry> {
    val q = query.trim()
    if (q.isEmpty()) return apps
    val (starts, rest) = apps.filter { it.label.contains(q, ignoreCase = true) }
        .partition { it.label.startsWith(q, ignoreCase = true) }
    return sortApps(starts) + sortApps(rest)
}

/** Row to scroll to for a letter in a [sortApps] list: first at or after it, else the last row. */
fun indexForLetter(apps: List<AppEntry>, letter: Char): Int {
    fun rank(c: Char) = if (c == '#') '['.code else c.code
    val found = apps.indexOfFirst { rank(sectionLetter(it.label)) >= rank(letter) }
    return if (found >= 0) found else (apps.size - 1).coerceAtLeast(0)
}

/**
 * Whether a missing app's icon should keep its place: it comes back when its storage does, or its
 * profile is unlocked. [profiles] are the other profiles' serial numbers.
 */
fun keepsPlace(key: String, profiles: Set<Long>, locked: Set<Long>, awayPackages: Set<String>): Boolean {
    val serial = key.substringAfter('#', "").toLongOrNull()
    if (serial != null && serial !in profiles) return false
    return (serial != null && serial in locked) || key.substringBefore('/') in awayPackages
}
