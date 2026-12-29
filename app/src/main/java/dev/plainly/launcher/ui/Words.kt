package dev.plainly.launcher.ui

import java.util.Locale

/** Words for the screen in the phone's language. English is what the code itself says; the parts in [with] go in at each %s. */
fun t(text: String, vararg with: Any?): String {
    val said = if (Locale.getDefault().language == "hi") HINDI[text] ?: text else text
    return if (with.isEmpty()) said else said.format(*with)
}

/** For names of months: as the words around them. */
fun wordsLocale(): Locale = if (Locale.getDefault().language == "hi") Locale.getDefault() else Locale.UK
