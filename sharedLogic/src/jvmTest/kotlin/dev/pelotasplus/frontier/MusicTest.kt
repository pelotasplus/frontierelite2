package dev.pelotasplus.frontier

import dev.pelotasplus.frontier.audio.Card
import dev.pelotasplus.frontier.audio.Renderer
import dev.pelotasplus.frontier.audio.Slots
import dev.pelotasplus.frontier.audio.Switchboard
import dev.pelotasplus.frontier.game.SoundBox
import java.io.ByteArrayInputStream
import java.io.File
import javax.sound.sampled.AudioFileFormat
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioInputStream
import javax.sound.sampled.AudioSystem
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Every sound of the original as the player hears it. With FRONTIER_SOUNDS they are written there, to be listened to. */
class MusicTest {
    private class Room(card: Card, val board: Board = Board()) {
        val box = SoundBox(Original.program).also { it.card = card }
        val slots = box.plays(board)
        val renderer = Renderer(RATE)
        var writes = 0

        /** So long, passes of 1/25 s; what is asked [each] pass. */
        fun play(milliseconds: Int, each: Slots.() -> Unit = {}): FloatArray {
            val all = FloatArray(milliseconds / 40 * PASS)
            for (n in 0..<milliseconds / 40) {
                slots.each()
                box.pass(2).let { played ->
                    writes += (0..<played.ticks).sumOf { played.of(it).size }
                    renderer.post(played)
                }
                for (i in 0..<PASS) all[n * PASS + i] = renderer.next()
            }
            return all
        }
    }

    private val folder = System.getenv("FRONTIER_SOUNDS")?.let(::File)

    private fun keep(name: String, samples: FloatArray) {
        val out = folder?.apply { mkdirs() } ?: return
        val bytes = ByteArray(2 * samples.size)
        samples.forEachIndexed { i, v -> (v * 32767).toInt().let { bytes[2 * i] = it.toByte(); bytes[2 * i + 1] = (it shr 8).toByte() } }
        AudioSystem.write(AudioInputStream(ByteArrayInputStream(bytes), AudioFormat(RATE.toFloat(), 16, 1, true, false), samples.size.toLong()), AudioFileFormat.Type.WAVE, File(out, "$name.wav"))
    }

    private fun FloatArray.peak() = maxOf { abs(it) }

    private fun List<Pair<String, Float>>.areHeard(least: Float = 0.02f) {
        println(joinToString { (name, peak) -> "$name %.3f".format(peak) })
        assertEquals(emptyList(), filter { it.second !in least..0.99f })
    }

    private fun effect(card: Card, n: Int): Pair<String, Float> {
        val room = Room(card)
        room.play(200)
        room.slots.effect(n)
        val samples = room.play(3000)
        val name = "$card-effect-%02x".format(n).lowercase()
        keep(name, samples)
        return name to samples.peak()
    }

    @Test fun everyEffect() {
        val all = EFFECTS.associateWith { effect(Card.ADLIB, it) }
        all.filter { it.key != WIND }.values.toList().areHeard()
        // The quietest.
        listOf(all.getValue(WIND)).areHeard(0.002f)
        assertEquals(26, all.size)
        assertEquals(0f, effect(Card.ADLIB, NOTHING).second)
    }

    @Test fun theSpeaker() {
        SPEAKERS.map { effect(Card.SPEAKER, it) }.areHeard()
        for (n in EFFECTS + NOTHING - SPEAKERS.toSet()) Room(Card.SPEAKER).run {
            play(40)
            writes = 0
            slots.effect(n)
            play(1000)
            assertEquals(0, writes, "effect ${n.toString(16)}")
        }
        for (n in 0..8) Room(Card.SPEAKER).run {
            play(40)
            writes = 0
            slots.tune(n)
            play(1000)
            assertEquals(0, writes, "tune $n")
        }
    }

    @Test fun theHum() {
        val room = Room(Card.ADLIB)
        val heights = listOf(50, 100, 300, 400)
        val samples = heights.map { more -> room.play(800) { hum(more, 0x1AE - more) } }
        keep("adlib-hum", samples.reduce(FloatArray::plus))
        heights.zip(samples).map { (more, all) -> "hum $more" to all.peak() }.areHeard()
        val after = room.play(3000).takeLast(PASS).toFloatArray()
        assertTrue(after.peak() < 0.001f, "It ends when nobody asks for it any more: ${after.peak()}")
    }

    @Test fun everyTune() {
        (0..8).map { n ->
            val room = Room(Card.ADLIB)
            room.slots.tune(n)
            val samples = room.play(if (folder == null) 20_000 else 180_000)
            keep("adlib-tune-$n", samples)
            "tune $n" to samples.peak()
        }.areHeard()
    }

    /** One that is over makes room for another that the page allows. */
    @Test fun endlessMusic() {
        val board = Board().apply { switches[0x463F] = 1; for (n in listOf(0, 1, 2, 4, 6)) switches[0x4640 + n] = 0 }
        val random = java.util.Random(7)
        val room = Room(Card.ADLIB, object : Board() { override fun below(n: Int) = random.nextInt(n) }.also { it.switches.putAll(board.switches) })
        room.slots.tune(6 + 1)
        val seen = LinkedHashSet<Int>()
        repeat(12_000) {
            room.box.pass(2)
            seen += room.board.tune
        }
        assertTrue(seen.size > 1 && seen.all { it in setOf(3, 5, 7) }, "$seen")
    }

    private companion object {
        const val RATE = 48_000
        const val PASS = RATE / 25
        const val WIND = 0x0E
        val EFFECTS = listOf(5, 6, 0x0A, 0x0B, 0x0C, 0x0E, 0x0F) + (0x10..0x17) + (0x19..0x21) + listOf(0x26, 0x27)
        /** A gate begins to move: no driver has it. */
        const val NOTHING = 0x22
        val SPEAKERS = listOf(0x05, 0x06, 0x0A, 0x0B, 0x14, 0x15, 0x16, 0x19, 0x1A, 0x1D, 0x1E, 0x1F, 0x26, 0x27)
    }
}
