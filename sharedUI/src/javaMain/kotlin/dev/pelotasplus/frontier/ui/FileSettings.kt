package dev.pelotasplus.frontier.ui

import java.io.File
import java.io.IOException

/** One line in `settings.txt` of the [folder]. It is no saved game: such a one is larger. */
class FileSettings(private val folder: File) : Settings {
    private val file = File(folder, "settings.txt")

    override fun load(onDone: (String?) -> Unit) = onDone(try {
        file.bufferedReader().use { it.readLine() }
    } catch (_: IOException) {
        null
    })

    override fun keep(words: String) = try {
        folder.mkdirs()
        file.writeText("$words\n")
    } catch (_: IOException) {
        // The next run begins with the usual one.
    }
}
