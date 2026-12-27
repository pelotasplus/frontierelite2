package dev.pelotasplus.frontier.ui

import dev.pelotasplus.frontier.audio.Card

/** Where a platform keeps what the player chose, as one line of [Choices.words]. When it fails nothing is said: the choice is made again in a moment. */
interface Settings {
    /** Null when there is nothing. */
    fun load(onDone: (String?) -> Unit)
    fun keep(words: String)
}

object NoSettings : Settings {
    override fun load(onDone: (String?) -> Unit) = onDone(null)
    override fun keep(words: String) = Unit
}

/** Which picture the player wants; [word] is what it is called on the screen and in the settings. */
enum class Look2D(val word: String) { ORIGINAL("Original"), SHARP("Sharp") }

/** What it is called on the screen and in the settings. */
internal val Card.word get() = when (this) {
    Card.ADLIB -> "AdLib"
    Card.SPEAKER -> "Speaker"
    Card.NONE -> "Off"
}

/** All that a player may choose and finds again in the next run. */
internal class Choices(val card: Card, val look: Look2D) {
    /** An older one has only the first. */
    val words get() = "${card.word} ${look.word}"
}

internal fun choicesOf(words: String?): Choices {
    val both = words?.trim()?.split(SPACES).orEmpty()
    return Choices(cardOf(both.getOrNull(0)), Look2D.entries.firstOrNull { it.word.equals(both.getOrNull(1), ignoreCase = true) } ?: Look2D.ORIGINAL)
}

private val SPACES = "\\s+".toRegex()

/** Any other word is no choice. */
internal fun cardOf(word: String?) = Card.entries.firstOrNull { it.word.equals(word?.trim(), ignoreCase = true) } ?: Card.ADLIB

internal fun Card.next() = Card.entries[(ordinal + 1) % Card.entries.size]
internal fun Look2D.next() = Look2D.entries[(ordinal + 1) % Look2D.entries.size]
