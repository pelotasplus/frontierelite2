package dev.pelotasplus.frontier.desktop

import dev.pelotasplus.frontier.data.SaveFile
import dev.pelotasplus.frontier.ui.SaveStore
import java.io.File
import java.io.IOException
import java.nio.file.Files

/** Saves as files of a [folder], made when the first one comes. What else lies there is none of ours. */
internal class SaveFolderStore(private val folder: File) : SaveStore {
    override val place: String = folder.path
    override val takesFiles = false

    override fun load(onDone: (Map<String, ByteArray>?) -> Unit) = onDone(try {
        if (!folder.exists()) emptyMap() else folder.listFiles()?.filter(::mayBeOurs)?.associate { it.name.uppercase() to it.readBytes() }?.filterValues(SaveFile::isOne)
    } catch (_: IOException) {
        null
    })

    private fun mayBeOurs(file: File) = file.isFile && NAME.matches(file.name) && file.length() in SaveFile.SMALLEST..SaveFile.LARGEST

    /** The file of this name, in any letters. */
    private fun file(name: String): File? = folder.listFiles()?.firstOrNull { it.name.equals(name, ignoreCase = true) }

    /** It is written beside, and gets its name when it is whole. */
    override fun add(name: String, data: ByteArray, onDone: (Boolean) -> Unit) = onDone(try {
        folder.mkdirs()
        if (file(name) != null) false else {
            val beside = File.createTempFile("save", ".tmp", folder)
            try {
                beside.outputStream().use {
                    it.write(data)
                    it.fd.sync()
                }
                // It replaces nothing, as File.renameTo may.
                Files.move(beside.toPath(), File(folder, name).toPath())
                true
            } finally {
                beside.delete()
            }
        }
    } catch (_: IOException) {
        false
    })

    override fun delete(name: String, onDone: (Boolean) -> Unit) = onDone(file(name)?.delete() ?: false)
    override fun pick(onPicked: (String, ByteArray) -> Unit) = Unit
    override fun give(name: String, data: ByteArray) = Unit

    private companion object {
        /** What DOS can call a file. A commander without a name has only the ending. */
        val NAME = Regex("[A-Za-z0-9_~-]{1,8}(\\.[A-Za-z0-9_~-]{1,3})?|\\.[A-Za-z0-9_~-]{1,3}")
    }
}
