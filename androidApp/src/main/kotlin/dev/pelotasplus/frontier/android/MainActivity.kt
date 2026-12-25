package dev.pelotasplus.frontier.android

import android.content.res.AssetManager
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import dev.pelotasplus.frontier.data.GameFiles
import dev.pelotasplus.frontier.ui.App
import dev.pelotasplus.frontier.ui.GameStore
import java.io.File
import java.io.IOException
import java.io.InputStream

class MainActivity : ComponentActivity() {
    private var onFiles: (Map<String, ByteArray>?) -> Unit = {}

    private val picker = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) onFiles(read(uris))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val store = AppStore(assets, File(filesDir, "game"))
        setContent {
            App(store, { callback ->
                onFiles = callback
                picker.launch(arrayOf("*/*"))
            })
        }
    }

    private fun read(uris: List<Uri>): Map<String, ByteArray>? = try {
        uris.associate { uri ->
            val name = contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
            (name ?: uri.lastPathSegment.orEmpty()) to (contentResolver.openInputStream(uri)?.use { it.most() } ?: ByteArray(0))
        }
    } catch (_: IOException) {
        null
    } catch (_: SecurityException) {
        null
    }
}

/** No file of the game is larger; of others the beginning is enough to refuse them. */
private fun InputStream.most(): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    val part = ByteArray(1 shl 16)
    while (out.size() <= 16 shl 20) {
        val size = read(part)
        if (size < 0) break
        out.write(part, 0, size)
    }
    return out.toByteArray()
}

/** The assets of a debug build (build.gradle.kts), else what the player picked before. */
private class AppStore(private val assets: AssetManager, private val folder: File) : GameStore {
    override fun load(onDone: (Map<String, ByteArray>?) -> Unit) = onDone(bundled() ?: kept())

    private fun bundled(): Map<String, ByteArray>? = try {
        val names = assets.list("").orEmpty().filter { it.lowercase() in GameFiles.needed }
        names.associateWith { name -> assets.open(name).use { it.readBytes() } }.ifEmpty { null }
    } catch (_: IOException) {
        null
    }

    private fun kept(): Map<String, ByteArray>? = try {
        folder.listFiles().orEmpty().associate { it.name to it.readBytes() }.ifEmpty { null }
    } catch (_: IOException) {
        null
    }

    /** Into a folder beside, which then takes the place of the old one: a cut leaves no half of a game. */
    override fun save(files: Map<String, ByteArray>, onDone: (Boolean) -> Unit) = onDone(try {
        val beside = File(folder.path + ".new")
        beside.deleteRecursively()
        beside.mkdirs()
        for ((name, data) in files) File(beside, name.substringAfterLast('/')).writeBytes(data)
        folder.deleteRecursively()
        beside.renameTo(folder)
    } catch (_: IOException) {
        false
    })
}
