package dev.pelotasplus.frontier.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RendererTest {
    /** Writes down when it is told what, by its own samples. */
    private class Told(private val wave: (Int) -> Int = { 0 }) : Voice {
        val writes = ArrayList<Pair<Int, Int>>()
        var samples = 0
        override fun write(port: Int, value: Int) { writes += samples to (port shl 8 or value) }
        override fun next() = wave(samples++)
    }

    private var number = 0

    /** So many ticks with so many writes each, all with other numbers. */
    private fun played(ticks: Int, writes: Int = 0, card: Card = Card.ADLIB) =
        Played(card, IntArray(ticks * writes) { number++ }, IntArray(ticks) { (it + 1) * writes })

    private fun Renderer.run(milliseconds: Int, rate: Int = Opl2.RATE) = FloatArray(rate * milliseconds / 1000) { next() }

    @Test fun startsWithSixteenTicks() {
        val voice = Told { LOUD }
        val renderer = Renderer(Opl2.RATE) { voice }
        renderer.post(played(15, 1))
        assertTrue(renderer.run(100).all { it == 0f })
        assertEquals(0 to 15, voice.samples to renderer.waiting)
        renderer.post(played(1))
        assertTrue(renderer.run(20).last() > 0.1f)
        assertTrue(renderer.waiting in 10..15)
    }

    @Test fun twoSamplesARegister() {
        val voice = Told()
        val renderer = Renderer(Opl2.RATE) { voice }
        renderer.post(played(1, 5))
        renderer.post(played(1, 200))
        renderer.post(played(20, 1))
        renderer.run(80)
        assertEquals(List(5) { 2 * it }, voice.writes.take(5).map { it.first })
        val second = voice.writes[5].first
        assertTrue(second in 240..251, "$second")
        assertEquals(List(200) { second + 2 * it }, voice.writes.drop(5).take(200).map { it.first })
        // It lasts as long as its writes need.
        assertEquals(second + 400, voice.writes[205].first)
    }

    @Test fun everyWriteInOrder() {
        val voice = Told { LOUD }
        val renderer = Renderer(Opl2.RATE) { voice }
        for ((passes, pause) in listOf(5 to 40, 3 to 90, 4 to 0, 6 to 40, 250 to 0, 10 to 40)) repeat(passes) {
            renderer.post(played(8, 7))
            if (pause > 0) renderer.run(pause)
        }
        renderer.run(1000)
        assertEquals(List(number) { it }, voice.writes.map { it.second })
        assertEquals(0, renderer.waiting)
        assertTrue(voice.writes.zipWithNext().all { (a, b) -> b.first - a.first >= 2 }, "The card needs two samples for each.")
    }

    /** It has to catch up just after a write. */
    @Test fun twoSamplesARegisterInAHurry() {
        val voice = Told()
        val renderer = Renderer(Opl2.RATE) { voice }
        renderer.post(played(16, 5))
        renderer.next()
        assertEquals(listOf(0), voice.writes.map { it.first })
        renderer.post(played(60, 1))
        renderer.run(200)
        assertEquals(List(number) { it }, voice.writes.map { it.second })
        assertTrue(voice.writes.zipWithNext().all { (a, b) -> b.first - a.first >= 2 }, "${voice.writes.take(4)}")
    }

    /** The same when the write before was the last of its tick. */
    @Test fun theLastWriteOfATickInAHurry() {
        val voice = Told()
        val renderer = Renderer(Opl2.RATE) { voice }
        renderer.post(played(16, 1))
        renderer.next()
        renderer.post(played(60, 1))
        assertTrue(voice.writes.zipWithNext().all { (a, b) -> b.first - a.first >= 2 }, "${voice.writes.take(4)}")
    }

    /** What came too late is not heard: ten seconds at once leave no more than a start. */
    @Test fun aLongPauseIsCaughtUp() {
        val renderer = Renderer(Opl2.RATE) { Told { LOUD } }
        repeat(250) { renderer.post(played(8, 1)) }
        assertTrue(renderer.waiting <= 60, "${renderer.waiting}")
        renderer.post(played(60))
        assertEquals(16, renderer.waiting)
    }

    private fun drift(passes: Double) {
        val renderer = Renderer(RATE) { Told { LOUD } }
        var due = 0.0
        var most = 0
        var rest = 0
        var least = 1f
        for (n in 0..<RATE * 600) {
            if (n >= due) {
                due += RATE / passes
                rest += 1_193_182 * 2
                renderer.post(played(rest / (50 * 5899)))
                rest %= 50 * 5899
            }
            val now = renderer.next()
            most = maxOf(most, renderer.waiting)
            if (n > RATE / 2) least = minOf(least, now)
        }
        assertTrue(most <= 40, "$passes: $most ticks wait")
        // It fades by a hundredth in a millisecond.
        assertTrue(least > 0.95f * LOUD * GAIN, "$passes: down to $least")
    }

    @Test fun theDelayStaysWhenPassesAreFast() = drift(25.1)
    @Test fun theDelayStaysWhenPassesAreSlow() = drift(24.9)

    @Test fun afterAPause() {
        val voice = Told { LOUD }
        val renderer = Renderer(Opl2.RATE) { voice }
        renderer.post(played(20))
        val all = renderer.run(105) + renderer.run(110)
        assertEquals(LOUD * GAIN, all[Opl2.RATE / 20], 0.001f)
        assertEquals(0f, all.last())
        assertTrue(all.toList().zipWithNext().all { (a, b) -> abs(a - b) < 0.02f }, "a click")
        val stands = voice.samples
        renderer.run(50)
        assertEquals(stands, voice.samples, "It goes on without anybody who hears it.")
        renderer.post(played(20))
        assertEquals(LOUD * GAIN, renderer.run(12).last(), 0.001f)
    }

    /** A short gap is no pause: it goes on with the next tick, without a new wait. */
    @Test fun aShortGap() {
        val renderer = Renderer(Opl2.RATE) { Told { LOUD } }
        renderer.post(played(16))
        renderer.run(90)
        assertEquals(0, renderer.waiting)
        renderer.post(played(8))
        assertEquals(LOUD * GAIN, renderer.run(10).last(), 0.001f)
    }

    @Test fun anotherCard() {
        val cards = ArrayList<Card>()
        val renderer = Renderer(Opl2.RATE) { cards += it; if (it == Card.NONE) null else Told { LOUD } }
        renderer.post(played(16))
        renderer.post(played(8, card = Card.SPEAKER))
        renderer.post(played(8, card = Card.NONE))
        renderer.run(130)
        assertEquals(0f, renderer.run(5).last())
        assertEquals(listOf(Card.ADLIB, Card.SPEAKER, Card.NONE), cards)
    }

    @Test fun sameAtEveryRate() {
        val levels = listOf(44_100, 48_000, 96_000, 22_050).map { rate ->
            val renderer = Renderer(rate) { Told { (LOUD * sin(2 * PI * 440 * it / Opl2.RATE)).toInt() } }
            repeat(3) { renderer.post(played(20)) }
            renderer.run(40, rate)
            sqrt(renderer.run(150, rate).sumOf { (it * it).toDouble() } / (rate * 150 / 1000))
        }
        for (level in levels) assertEquals(LOUD * GAIN / sqrt(2.0), level, level / 50)
    }

    private companion object {
        const val LOUD = 8000
        const val RATE = 24_000
        const val GAIN = Renderer.GAIN
    }
}
