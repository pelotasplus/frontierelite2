package dev.pelotasplus.frontier.game

import dev.pelotasplus.frontier.audio.Card
import dev.pelotasplus.frontier.audio.MadeUp
import dev.pelotasplus.frontier.audio.Silent
import dev.pelotasplus.frontier.audio.Told
import dev.pelotasplus.frontier.audio.Tune
import kotlin.test.*

class SoundBoxTest {
    private val box = SoundBox(MadeUp.both())

    /** 1,193,182 / 5,899 a second, however the passes cut them. */
    @Test fun ticksOfASecond() {
        val seconds = List(3600) { (1..25).sumOf { box.pass(2).ticks } }
        assertTrue(seconds.all { it in 202..203 })
        assertTrue(seconds.sum() in 728_166..728_168, "${seconds.sum()}")
        assertEquals(0, box.pass(0).ticks)
    }

    @Test fun aTuneOutlastsTheOpening() {
        val opening = Told()
        box.plays(opening).tune(Tune.OPENING)
        assertEquals(8, opening.tune)
        val game = Told().apply { tune = 0; isEndless = true }
        val slots = box.plays(game)
        assertEquals(8, game.tune)
        slots.endTune()
        assertEquals(8, game.tune)
        assertSame(slots, box.plays(opening))
        assertEquals(8, opening.tune)
    }

    @Test fun aNewGameEndsTheTune() {
        box.plays(Told()).tune(Tune.OPENING)
        val game = Told()
        box.plays(game).endTune()
        assertEquals(-1, game.tune)
    }

    @Test fun anotherCardInMidTune() {
        val game = Told { 3 }
        val slots = box.plays(game)
        slots.tune(5)
        for (card in listOf(Card.SPEAKER, Card.NONE, Card.ADLIB)) {
            box.card = card
            assertEquals(-1, game.tune, "$card")
            assertEquals(card, box.pass(2).card)
        }
        box.card = Card.ADLIB
        slots.tune(2)
        box.card = Card.ADLIB
        assertEquals(2, game.tune, "The same card is no change.")
        box.card = Card.NONE
        slots.tune(4)
        assertEquals(-1, game.tune)
        game.isEndless = true
        assertEquals(-1, game.tune)
        box.card = Card.ADLIB
        assertEquals(3, game.tune)
    }

    /** Without a card nobody writes the word for the tune: what the game or a save has there stays, and goes into no other game. */
    @Test fun withoutACardTheWordIsLeftAlone() {
        for (isFresh in listOf(true, false)) {
            box.card = Card.NONE
            if (!isFresh) box.plays(Told().apply { tune = 4 })
            val next = Told().apply { tune = 0 }
            box.plays(next)
            assertEquals(0, next.tune, "$isFresh")
        }
    }

    @Test fun theDiceOfATune() {
        val game = Told { 1 }
        val slots = box.plays(game)
        slots.tune(Tune.ANY_OF_SIX)
        assertEquals(1 to 1, game.tune to game.thrown)
        slots.endTune()
        box.card = Card.NONE
        slots.tune(Tune.ANY_OF_SIX)
        Silent.tune(Tune.ANY_OF_SIX)
        assertEquals(1, game.thrown)
    }

    /** What a driver writes as it starts comes with the first tick there is, once. */
    @Test fun nothingIsLost() {
        assertEquals(0, box.pass(0).ticks)
        val first = box.pass(2)
        assertTrue(first.of(0).isNotEmpty())
        box.card = Card.NONE
        val none = box.pass(2)
        assertTrue((0..<none.ticks).all { none.of(it).isEmpty() })
        assertTrue(none.ticks in 8..9)
    }

    /** Nobody plays yet. */
    @Test fun beforeAnyGame() {
        box.slots.tune(3)
        box.slots.effect(4)
        assertTrue(box.pass(2).ticks > 0)
    }
}
