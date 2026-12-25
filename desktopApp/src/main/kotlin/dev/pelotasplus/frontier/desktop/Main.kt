package dev.pelotasplus.frontier.desktop

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import dev.pelotasplus.frontier.ui.App
import dev.pelotasplus.frontier.ui.GameStore
import java.io.File
import java.io.IOException

fun main(args: Array<String>) {
    // In the menu of macOS, else "MainKt" when Gradle starts it. Before anything of AWT.
    System.setProperty("apple.awt.application.name", "Frontier")
    val folder = File(dataDirArg(args)).absoluteFile.normalize()
    val store = FolderStore(folder)
    application {
        Window(::exitApplication, rememberWindowState(size = DpSize(1100.dp, 820.dp)), title = "Frontier: Elite II") {
            App(store, null, "Its files, or a zip of them, belong in $folder. Another folder: --data-dir DIR.")
        }
    }
}

/** `--data-dir PATH` or `--data-dir=PATH`; default `./game-data`. */
internal fun dataDirArg(args: Array<String>): String {
    val i = args.indexOf("--data-dir")
    val path = if (i >= 0) args.getOrNull(i + 1).orEmpty() else args.firstOrNull { it.startsWith("--data-dir=") }?.substringAfter('=') ?: return "./game-data"
    require(path.isNotBlank()) { "--data-dir needs a path" }
    return path
}

/** The files as the player has put them into a folder. Nothing is ever written there. */
internal class FolderStore(private val folder: File) : GameStore {
    override fun load(onDone: (Map<String, ByteArray>?) -> Unit) {
        val files = folder.listFiles().orEmpty().filter { it.isFile && !it.isHidden && it.length() <= MOST }
        onDone(try {
            files.associate { it.name to it.readBytes() }.ifEmpty { null }
        } catch (_: IOException) {
            null
        })
    }

    override fun save(files: Map<String, ByteArray>, onDone: (Boolean) -> Unit) = onDone(false)

    private companion object {
        /** No file of the game is as large, and nobody shall wait for a film to load. */
        const val MOST = 16L shl 20
    }
}
