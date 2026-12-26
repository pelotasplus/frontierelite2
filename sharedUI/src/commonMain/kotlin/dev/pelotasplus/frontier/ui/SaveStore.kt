package dev.pelotasplus.frontier.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.pelotasplus.frontier.data.SaveFile
import dev.pelotasplus.frontier.rules.files.SaveFolder

/** Where a platform keeps the player's saves, each by its name of the original. Each call answers once, on the thread of the screen. */
interface SaveStore {
    /** Null: there is no such place. */
    fun load(onDone: (Map<String, ByteArray>?) -> Unit)

    /** No: it is not kept, or there is one of that name, which stays as it is. */
    fun add(name: String, data: ByteArray, onDone: (Boolean) -> Unit)

    fun delete(name: String, onDone: (Boolean) -> Unit)

    /** Where the player finds them by himself. */
    val place: String? get() = null

    /** Whether saves come and go as files by [pick] and [give]. */
    val takesFiles: Boolean
    fun pick(onPicked: (String, ByteArray) -> Unit)
    fun give(name: String, data: ByteArray)
}

/**
 * The saves of this run: the [folder] that the game sees, and what is done in it brought to the [store], one thing after the other. What that
 * does not keep stays in the folder until the end of the program. [isGood] tells a save from any other file.
 */
class Saves(private val store: SaveStore, private val isGood: (ByteArray) -> Boolean) {
    val folder = SaveFolder { name, data -> if (data != null) added(name, data) else deleted(name) }
    val place get() = store.place
    val takesFiles get() = store.takesFiles

    var names by mutableStateOf(emptyList<String>())
        private set

    /** What went wrong with the last one. */
    var line by mutableStateOf<String?>(null)
        private set

    /** Why the file that the player chose was not taken. */
    var refusal by mutableStateOf<String?>(null)
        private set
    var isLoaded = false
        private set

    /** The folder is another one, and the game has not done it. */
    internal var changed: () -> Unit = {}

    /** Those that are only in the folder. One of the same name in the store is somebody else's. */
    private val unkept = HashSet<String>()
    private val waiting = ArrayDeque<(onDone: () -> Unit) -> Unit>()
    private var isBusy = false

    init {
        next { onDone ->
            store.load { files ->
                for ((name, data) in files.orEmpty()) if (name !in folder.files && SaveFile.isOne(data)) folder.put(name, data)
                isLoaded = true
                list()
                changed()
                onDone()
            }
        }
    }

    private fun list() { names = folder.files.keys.sorted() }

    private fun next(what: ((onDone: () -> Unit) -> Unit)? = null) {
        if (what != null) waiting += what
        if (isBusy) return
        val first = waiting.removeFirstOrNull() ?: return
        isBusy = true
        first {
            isBusy = false
            next()
        }
    }

    private fun added(name: String, data: ByteArray) {
        list()
        next { onDone ->
            store.add(name, data) { isKept ->
                if (isKept) unkept -= name else unkept += name
                line = if (isKept) null else "$name could not be kept. It is there only until the game is closed."
                onDone()
            }
        }
    }

    private fun deleted(name: String) {
        list()
        next { onDone ->
            if (unkept.remove(name)) {
                line = null
                onDone()
            } else store.delete(name) { isGone ->
                line = if (isGone) null else "$name could not be deleted. It will be there again."
                onDone()
            }
        }
    }

    /** The player chooses a file. */
    fun take() = store.pick { file, data ->
        val name = folder.nameFor(file)
        refusal = when {
            !isGood(data) -> "$file is no saved game of Frontier: Elite II."
            name == null -> "There are too many saves of that name."
            else -> {
                folder.put(name, data)
                added(name, data)
                changed()
                null
            }
        }
    }

    fun give(name: String) { folder.files[name]?.let { store.give(name, it) } }
}
