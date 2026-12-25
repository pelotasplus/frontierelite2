package dev.pelotasplus.frontier.rules.files

/**
 * The only disk of the app: a drive C with one folder, `COMMANDR`, and in it [files] by their names in capitals. Whoever keeps them hears of
 * each that is [changed], once it is whole; null: it is gone.
 */
class SaveFolder(files: Map<String, ByteArray> = emptyMap(), private val changed: (String, ByteArray?) -> Unit = { _, _ -> }) : Disk {
    private val kept = files.toMutableMap()
    private val written = HashSet<String>()

    override val drives = "C"
    override val drive = 'C'
    override fun current() = ""
    override fun isThere(name: String) = name.uppercase() == NAME

    override fun find(path: String, folders: Boolean): List<DiskEntry> = when (path.uppercase()) {
        ROOT -> if (folders) listOf(DiskEntry(NAME, 0, true)) else throw DiskError(DiskError.NO_MORE_FILES)
        FOLDER -> kept.keys.sorted().map { DiskEntry(it, kept.getValue(it).size, false) }.ifEmpty { throw DiskError(DiskError.NO_MORE_FILES) }
        else -> throw DiskError(DiskError.NO_FOLDER)
    }

    override fun open(name: String): Int = data(name).size
    override fun read(name: String, size: Int): ByteArray = data(name).let { it.copyOf(minOf(size, it.size)) }

    override fun create(name: String) {
        val short = short(name) ?: throw DiskError(DiskError.WRITE_PROTECTED)
        kept[short] = ByteArray(0)
        written += short
    }

    override fun write(name: String, data: ByteArray): Int {
        short(name)?.let { kept[it] = data.copyOf() }
        return data.size
    }

    override fun close(name: String) {
        val short = short(name)
        if (short != null && written.remove(short)) changed(short, kept[short])
    }

    override fun delete(name: String) {
        data(name)
        val short = short(name) ?: return
        kept.remove(short)
        changed(short, null)
    }

    private fun data(name: String) = short(name)?.let(kept::get) ?: throw DiskError(DiskError.NO_FILE)

    /** The name without its way; null in the root, which has no files. */
    private fun short(name: String): String? {
        val whole = name.uppercase()
        val folder = whole.substringBeforeLast('\\', "") + "\\"
        return when (folder) {
            FOLDER -> whole.removePrefix(folder)
            ROOT -> null
            else -> throw DiskError(DiskError.NO_FOLDER)
        }
    }

    private companion object {
        const val NAME = "COMMANDR"
        const val ROOT = "C:\\"
        const val FOLDER = "$ROOT$NAME\\"
    }
}
