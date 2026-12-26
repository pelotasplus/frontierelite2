package dev.pelotasplus.frontier.rules.files

/**
 * The only disk of the app: a drive C with one folder, `COMMANDR`, and in it [files] by their names in capitals. Whoever keeps them hears of
 * each that is [changed], once it is whole; null: it is gone.
 */
class SaveFolder(files: Map<String, ByteArray> = emptyMap(), private val changed: (String, ByteArray?) -> Unit = { _, _ -> }) : Disk {
    private val kept = files.toMutableMap()
    private val written = HashSet<String>()

    val files: Map<String, ByteArray> get() = kept

    /** A file from outside. */
    fun put(name: String, data: ByteArray) { kept[name] = data }

    /** How a file from outside is called here: a name for DOS with an ending of the game, and the next ending when it is there. Null: none is free. */
    fun nameFor(name: String): String? {
        val short = name.substringAfterLast('/').substringAfterLast('\\')
        val ending = ENDING.findAll(short).lastOrNull()
        val letters = (if (ending != null) short.substring(0, ending.range.first) else short.substringBeforeLast('.'))
        val base = letters.filter { it in 'A'..'Z' || it in 'a'..'z' || it in '0'..'9' || it == '_' }.take(LONGEST).uppercase().ifEmpty { "GAME" }
        val endings = listOf(ending?.value ?: ending(1)) + (1..MOST).map(::ending)
        return endings.map { base + it }.firstOrNull { it !in kept }
    }

    private fun ending(n: Int) = "._" + n.toString().padStart(2, '0')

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
            // Without a name and an ending it is the folder itself.
            FOLDER -> whole.removePrefix(folder).ifEmpty { throw DiskError(DiskError.NO_FOLDER) }
            ROOT -> null
            else -> throw DiskError(DiskError.NO_FOLDER)
        }
    }

    private companion object {
        val ENDING = Regex("""\._[0-9][0-9]""")
        const val MOST = 99
        const val LONGEST = 8
        const val NAME = "COMMANDR"
        const val ROOT = "C:\\"
        const val FOLDER = "$ROOT$NAME\\"
    }
}
