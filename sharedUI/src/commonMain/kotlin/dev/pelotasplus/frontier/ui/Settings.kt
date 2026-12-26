package dev.pelotasplus.frontier.ui

import dev.pelotasplus.frontier.audio.Card

/** Where a platform keeps the player's choice of a sound card, as one word. When it fails nothing is said: the choice is made again in a moment. */
interface Settings {
    /** Null when there is nothing. */
    fun load(onDone: (String?) -> Unit)
    fun keep(card: String)
}

object NoSettings : Settings {
    override fun load(onDone: (String?) -> Unit) = onDone(null)
    override fun keep(card: String) = Unit
}

/** What it is called on the screen and in the settings. */
internal val Card.word get() = when (this) {
    Card.ADLIB -> "AdLib"
    Card.SPEAKER -> "Speaker"
    Card.NONE -> "Off"
}

/** Any other word is no choice. */
internal fun cardOf(word: String?) = Card.entries.firstOrNull { it.word.equals(word?.trim(), ignoreCase = true) } ?: Card.ADLIB

internal fun Card.next() = Card.entries[(ordinal + 1) % Card.entries.size]
