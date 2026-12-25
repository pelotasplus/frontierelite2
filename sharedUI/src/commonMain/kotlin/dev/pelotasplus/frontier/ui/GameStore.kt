package dev.pelotasplus.frontier.ui

/** Where a platform keeps the player's files, by name, as they were picked. */
interface GameStore {
    /** Null when there is nothing. */
    fun load(onDone: (Map<String, ByteArray>?) -> Unit)

    /** Tells whether they were kept; the game goes on without. */
    fun save(files: Map<String, ByteArray>, onDone: (Boolean) -> Unit)
}
