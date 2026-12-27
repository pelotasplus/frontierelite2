package dev.pelotasplus.frontier.android

import android.content.ContentResolver
import android.content.res.AssetManager
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.pelotasplus.frontier.data.GameFiles
import dev.pelotasplus.frontier.ui.App
import dev.pelotasplus.frontier.ui.GameStore
import dev.pelotasplus.frontier.ui.FileSettings
import dev.pelotasplus.frontier.ui.Kept
import dev.pelotasplus.frontier.ui.KeptFile
import dev.pelotasplus.frontier.ui.Picked
import dev.pelotasplus.frontier.ui.soundOutput
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import kotlin.concurrent.thread

/** What the player chose last. Not the activity's: Android may end that while the player chooses, and start another. */
private var picked by mutableStateOf<Picked?>(null)

/** The game goes on in the next activity. */
private val kept = Kept(soundOutput())

/** One for all activities: what it does with the file comes one after the other. */
private var keeper: KeptFile? = null

/** Files may come from far away, so [work] is done aside and [onDone] called on the main thread. */
internal fun <T> aside(work: () -> T, onDone: (T) -> Unit) {
    thread {
        val made = work()
        Handler(Looper.getMainLooper()).post { onDone(made) }
    }
}

class MainActivity : ComponentActivity() {
    private val picker = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        val resolver = applicationContext.contentResolver
        if (uris.isNotEmpty()) aside({ Picked(read(resolver, uris)) }) { picked = it }
    }

    private val savePicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { AppSaves.picked(applicationContext.contentResolver, it) }
    private val saveMaker = registerForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { AppSaves.made(applicationContext, it) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val store = AppStore(assets, File(filesDir, "game"))
        AppSaves.folder = File(filesDir, "saves")
        AppSaves.askFor = { savePicker.launch(arrayOf("*/*")) }
        AppSaves.askWhere = saveMaker::launch
        val keeper = keeper ?: KeptFile(filesDir) { Handler(Looper.getMainLooper()).post(it) }.also { keeper = it }
        setContent { App(store, AppSaves, { picker.launch(arrayOf("*/*")) }, picked = picked, kept = kept, settings = FileSettings(filesDir), isTouch = true, keeper = keeper) }
    }

    override fun onStart() {
        super.onStart()
        kept.isResting = false
    }

    override fun onStop() {
        kept.isResting = true
        kept.keep()
        super.onStop()
    }
}

private fun read(resolver: ContentResolver, uris: List<Uri>): Map<String, ByteArray>? = orNull {
    uris.associateBy { resolver.nameOf(it) }.filterKeys(GameFiles::mayHold).mapValues { (_, uri) -> resolver.read(uri) }
}

internal fun ContentResolver.nameOf(uri: Uri): String =
    query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } ?: uri.lastPathSegment.orEmpty()

internal fun ContentResolver.read(uri: Uri): ByteArray = openInputStream(uri)?.use { it.most() } ?: throw IOException("no content")

/** The app that has the file may refuse it in any way. */
internal fun <T> orNull(what: () -> T): T? = try {
    what()
} catch (_: IOException) {
    null
} catch (_: RuntimeException) {
    null
}

/** Of a file larger than any of the game the beginning is enough to refuse it. */
private fun InputStream.most(): ByteArray {
    val out = ByteArrayOutputStream()
    val part = ByteArray(1 shl 16)
    while (out.size() <= GameFiles.MOST) {
        val size = read(part)
        if (size < 0) break
        out.write(part, 0, size)
    }
    return out.toByteArray()
}

/** The assets of a debug build (build.gradle.kts), else what the player picked before. */
private class AppStore(private val assets: AssetManager, private val folder: File) : GameStore {
    override fun load(onDone: (Map<String, ByteArray>?) -> Unit) = aside({ bundled() ?: kept() }, onDone)

    private fun bundled(): Map<String, ByteArray>? = try {
        val names = assets.list("").orEmpty().filter(GameFiles::mayHold)
        names.associateWith { name -> assets.open(name).use { it.readBytes() } }.ifEmpty { null }
    } catch (_: IOException) {
        null
    }

    private fun kept(): Map<String, ByteArray>? = try {
        folder.listFiles().orEmpty().associate { it.name to it.readBytes() }.ifEmpty { null }
    } catch (_: IOException) {
        null
    }

    override fun save(files: Map<String, ByteArray>, onDone: (Boolean) -> Unit) = aside({ keep(files) }, onDone)

    /** Into a folder beside, which then takes the place of the old one: a cut leaves no half of a game. */
    private fun keep(files: Map<String, ByteArray>): Boolean = try {
        val beside = File(folder.path + ".new")
        beside.deleteRecursively()
        beside.mkdirs()
        for ((name, data) in files) File(beside, name.substringAfterLast('/')).writeBytes(data)
        folder.deleteRecursively()
        beside.renameTo(folder)
    } catch (_: IOException) {
        false
    }
}
