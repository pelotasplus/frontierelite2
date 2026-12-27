package dev.pelotasplus.frontier.ui

/** Where a platform that may end the app at any time keeps the game that is played, so that the next run goes on with it. */
interface GameKeeper {
    /** What was kept, once: it is taken away before anybody has it, so that a game that ends the app does so only once. Null: there is none. */
    fun load(onDone: (ByteArray?) -> Unit)

    /** Null: there is no game to go on with. What fails is not told, for nobody asked for it. */
    fun keep(data: ByteArray?)
}

object NoKeeper : GameKeeper {
    override fun load(onDone: (ByteArray?) -> Unit) = onDone(null)
    override fun keep(data: ByteArray?) = Unit
}
