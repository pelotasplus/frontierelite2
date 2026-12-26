package dev.pelotasplus.frontier.ui

import dev.pelotasplus.frontier.audio.Played

/** The device's sound. Without one, or when it fails, the game goes on in silence. */
interface SoundOutput {
    fun post(played: Played)

    /** Opens the device if it is not open: it may have been taken, or not have been there. */
    fun tryAgain() {}

    /** The app is out of sight: the device falls silent and stands still. */
    var isResting: Boolean

    fun close() {}
}

/** Never throws. */
expect fun soundOutput(): SoundOutput

object NoOutput : SoundOutput {
    override var isResting = false
    override fun post(played: Played) = Unit
}
