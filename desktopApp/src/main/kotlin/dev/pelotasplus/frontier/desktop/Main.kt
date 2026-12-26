package dev.pelotasplus.frontier.desktop

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import dev.pelotasplus.frontier.data.GameFiles
import dev.pelotasplus.frontier.ui.App
import dev.pelotasplus.frontier.ui.FileSettings
import dev.pelotasplus.frontier.ui.GameStore
import dev.pelotasplus.frontier.ui.Kept
import dev.pelotasplus.frontier.ui.SoundOutput
import dev.pelotasplus.frontier.ui.soundOutput
import java.io.File
import java.io.IOException

fun main(args: Array<String>) {
    // In the menu of macOS, else "MainKt" when Gradle starts it. Before anything of AWT.
    System.setProperty("apple.awt.application.name", "Frontier")
    val folder = File(folderArg(args, "--data-dir", "./game-data")).absoluteFile.normalize()
    val store = FolderStore(folder)
    val saveFolder = File(folderArg(args, "--save-dir", "./saves")).absoluteFile.normalize()
    val saves = SaveFolderStore(saveFolder)
    val settings = FileSettings(saveFolder)
    val sound = soundOutput()
    val kept = Kept(sound)
    closesAtTheEnd(sound)
    application {
        Window(::exitApplication, rememberWindowState(size = DpSize(1100.dp, 820.dp)), title = "Frontier: Elite II") {
            App(store, saves, null, "Its files, or a zip of them, belong in $folder. Another folder: --data-dir DIR.", kept = kept, settings = settings)
        }
    }
}

/** Gives the device back, however the program ends. */
internal fun closesAtTheEnd(sound: SoundOutput, add: (Thread) -> Unit = Runtime.getRuntime()::addShutdownHook) = add(Thread(sound::close))

/** The folder of an [option], as `--data-dir PATH` or `--data-dir=PATH`. */
internal fun folderArg(args: Array<String>, option: String, otherwise: String): String {
    val i = args.indexOf(option)
    val path = if (i >= 0) args.getOrNull(i + 1).orEmpty() else args.firstOrNull { it.startsWith("$option=") }?.substringAfter('=') ?: return otherwise
    require(path.isNotBlank()) { "$option needs a path" }
    return path
}

/** The files as the player has put them into a folder. Nothing is ever written there. */
internal class FolderStore(private val folder: File) : GameStore {
    override fun load(onDone: (Map<String, ByteArray>?) -> Unit) {
        val files = folder.listFiles().orEmpty().filter { it.isFile && !it.isHidden && GameFiles.mayHold(it.name) }
        onDone(try {
            files.associate { file -> file.name to file.inputStream().use { it.readNBytes(GameFiles.MOST + 1) } }.ifEmpty { null }
        } catch (_: IOException) {
            null
        })
    }

    override fun save(files: Map<String, ByteArray>, onDone: (Boolean) -> Unit) = onDone(false)
}
