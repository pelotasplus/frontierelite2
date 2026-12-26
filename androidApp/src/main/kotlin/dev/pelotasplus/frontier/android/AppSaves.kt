package dev.pelotasplus.frontier.android

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.widget.Toast
import dev.pelotasplus.frontier.ui.SaveStore
import java.io.File
import java.io.IOException

/** Saves in the app's own [folder]; they come and go as documents. It is not the activity's, which may end while the player chooses one. */
internal object AppSaves : SaveStore {
    lateinit var folder: File

    /** Of the activity that is there now. */
    lateinit var askFor: () -> Unit
    lateinit var askWhere: (String) -> Unit
    private var onPicked: ((String, ByteArray) -> Unit)? = null
    private var given: ByteArray? = null

    override val takesFiles = true

    override fun load(onDone: (Map<String, ByteArray>?) -> Unit) = aside({
        orNull {
            // What a cut left: one half written, and a name with nothing in it.
            beside().delete()
            folder.listFiles().orEmpty().filterNot { it.length() == 0L && it.delete() }.associate { it.name to it.readBytes() }
        }
    }, onDone)

    private fun beside() = File(folder.path + ".new")

    /** It is written beside. An empty file takes the name, which fails when there is one; then the whole one takes its place. */
    override fun add(name: String, data: ByteArray, onDone: (Boolean) -> Unit) = aside({
        val file = File(folder, name)
        try {
            folder.mkdirs()
            beside().outputStream().use {
                it.write(data)
                it.fd.sync()
            }
            val isOurs = file.createNewFile()
            val isKept = isOurs && beside().renameTo(file)
            if (isOurs && !isKept) file.delete()
            isKept
        } catch (_: IOException) {
            false
        } finally {
            beside().delete()
        }
    }, onDone)

    override fun delete(name: String, onDone: (Boolean) -> Unit) = aside({ File(folder, name).delete() }, onDone)

    override fun pick(onPicked: (String, ByteArray) -> Unit) {
        this.onPicked = onPicked
        askFor()
    }

    fun picked(resolver: ContentResolver, uri: Uri?) {
        val tell = onPicked ?: return
        onPicked = null
        // What can not be read is no save either.
        if (uri != null) aside({ (orNull { resolver.nameOf(uri) } ?: "The file") to (orNull { resolver.read(uri) } ?: ByteArray(0)) }) { (name, data) -> tell(name, data) }
    }

    override fun give(name: String, data: ByteArray) {
        given = data
        askWhere(name)
    }

    fun made(context: Context, uri: Uri?) {
        val data = given ?: return
        given = null
        if (uri != null) aside({ orNull { context.contentResolver.openOutputStream(uri)?.use { it.write(data) } } }) {
            if (it == null) Toast.makeText(context, "The file could not be written.", Toast.LENGTH_LONG).show()
        }
    }
}
