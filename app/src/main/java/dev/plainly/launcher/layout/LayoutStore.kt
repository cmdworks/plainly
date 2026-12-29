package dev.plainly.launcher.layout

import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption

class LayoutStore(private val file: File) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun load(): HomeLayout {
        if (!file.exists()) return HomeLayout()
        val layout = runCatching { json.decodeFromString<HomeLayout>(file.readText()) }.getOrNull()
        if (layout == null || layout.version > LAYOUT_VERSION) {
            // Keep what we cannot read rather than overwrite it on the next save.
            file.renameTo(File(file.path + ".bad"))
            return HomeLayout()
        }
        return if (layout.pages.isEmpty()) layout.copy(pages = listOf(emptyList())) else layout
    }

    fun save(layout: HomeLayout) {
        val temp = File(file.path + ".tmp")
        writeSynced(temp, json.encodeToString(HomeLayout.serializer(), layout))
        Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
    }
}

/** Writes and waits for the disk, so the rename that follows can't publish an empty file. */
internal fun writeSynced(file: File, text: String) = FileOutputStream(file).use {
    it.write(text.toByteArray())
    it.fd.sync()
}
