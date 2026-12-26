package dev.pelotasplus.frontier.ui

/** A place for saves that a test can look into, slow or broken when it wants. */
internal class MemoryStore(vararg files: Pair<String, ByteArray>, override val takesFiles: Boolean = true) : SaveStore {
    val kept = LinkedHashMap(files.toMap())
    var isThere = true
    var isFull = false

    /** What waits while [isSlow]. */
    val waiting = ArrayDeque<() -> Unit>()
    var isSlow = false

    override val place = if (takesFiles) null else "/somewhere/saves"
    var picked: Pair<String, ByteArray>? = null
    val given = ArrayList<Pair<String, ByteArray>>()

    private fun answer(what: () -> Unit) { if (isSlow) waiting += what else what() }

    override fun load(onDone: (Map<String, ByteArray>?) -> Unit) = answer { onDone(if (isThere) kept.toMap() else null) }
    override fun add(name: String, data: ByteArray, onDone: (Boolean) -> Unit) = answer { onDone(isThere && !isFull && kept.putIfAbsent(name, data) == null) }
    override fun delete(name: String, onDone: (Boolean) -> Unit) = answer { onDone(isThere && !isFull && kept.remove(name) != null) }
    override fun pick(onPicked: (String, ByteArray) -> Unit) { picked?.let { (name, data) -> onPicked(name, data) } }
    override fun give(name: String, data: ByteArray) { given += name to data }
}
