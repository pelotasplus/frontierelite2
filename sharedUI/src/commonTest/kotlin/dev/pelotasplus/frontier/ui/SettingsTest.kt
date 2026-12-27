package dev.pelotasplus.frontier.ui

import dev.pelotasplus.frontier.audio.Card
import kotlin.test.Test
import kotlin.test.assertEquals

/** The one line that keeps what the player chose. */
class SettingsTest {
    private fun assertChoices(card: Card, look: Look2D, words: String?) = choicesOf(words).let { assertEquals(card to look, it.card to it.look, "$words") }

    @Test fun bothAreKept() {
        for (card in Card.entries) for (look in Look2D.entries) assertChoices(card, look, Choices(card, look).words)
        assertEquals("AdLib Sharp", Choices(Card.ADLIB, Look2D.SHARP).words)
        assertChoices(Card.NONE, Look2D.SHARP, "  off\tSHARP \n")
    }

    /** One word is from before there was a second picture. */
    @Test fun anOlderOne() {
        assertChoices(Card.SPEAKER, Look2D.ORIGINAL, "Speaker")
        assertChoices(Card.NONE, Look2D.ORIGINAL, "Off")
    }

    @Test fun nonsense() {
        for (words in listOf(null, "", " ", "Roland", "\u0000", "Sharp Off", "a b c d")) assertChoices(Card.ADLIB, Look2D.ORIGINAL, words)
        assertChoices(Card.SPEAKER, Look2D.ORIGINAL, "Speaker Round")
        assertChoices(Card.ADLIB, Look2D.SHARP, "Roland Sharp")
    }

    @Test fun theNext() {
        assertEquals(Look2D.SHARP, Look2D.ORIGINAL.next())
        assertEquals(Look2D.ORIGINAL, Look2D.SHARP.next())
    }
}
