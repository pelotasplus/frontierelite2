package dev.pelotasplus.frontier.draw.view

import dev.pelotasplus.frontier.data.Bytes
import dev.pelotasplus.frontier.data.Program
import dev.pelotasplus.frontier.draw.Framebuffer
import dev.pelotasplus.frontier.draw.model.ModelTable
import dev.pelotasplus.frontier.draw.model.Sight
import dev.pelotasplus.frontier.draw.paint.Canvas
import dev.pelotasplus.frontier.draw.paint.s16
import dev.pelotasplus.frontier.galaxy.Leftovers
import dev.pelotasplus.frontier.galaxy.SpaceObject

/** One picture of the story, from [start] to before [end] by the clock. Its [model] moves by the time over [divisor], on from [first]. */
class OpeningScene internal constructor(val number: Int, val start: Int, val end: Int, val divisor: Int?, val first: Int, internal val record: Int, val model: Int)

/** The opening, module el2m08: one model a scene, the words over it, and the logo under it. */
class Opening(program: Program, private val scenery: Scenery) {
    private val code = program["el2m08"]
    private val logo = checkNotNull(scenery.art.picture(LOGO))
    private val way = IntArray(3) { code.s16(LIGHT + 2 * it) }
    private val shades = IntArray(8) { code.u16(SHADES + 2 * it) }

    /** All but the second are the same code with other numbers, which are read from it. */
    val scenes: List<OpeningScene> = buildList {
        add(timed(0, FIRST, 0))
        add(OpeningScene(1, SHIP, STORY, null, 0, SHIP_RECORD, code.u16(SHIP_RECORD + MODEL)))
        var at = SECOND
        for (number in 2..<MANY) {
            add(timed(number, at, STORY))
            at = last().record + SpaceObject.SIZE
        }
    }

    private fun timed(number: Int, from: Int, base: Int): OpeningScene {
        var at = from
        fun limit(): Int {
            val short = code.u8(at + 1) == 0x83
            val value = if (short) code.u8(at + 3) else code.i32(at + 2)
            at += if (short) 4 else 6
            return value
        }
        val start = limit()
        at += JUMP
        val end = limit()
        at = code.after(at, HANDLER) - HANDLER.size
        val divisor = code.u16(at - 2)
        at = code.after(at, DIVIDE)
        val first = if (code.u8(at) == 0x83) code.u8(at + 2) else code.u16(at + 1)
        val record = code.u16(code.after(at, RECORD))
        return OpeningScene(number, base + start, base + end, divisor, first, record, code.u16(record + MODEL))
    }

    private fun Bytes.after(from: Int, wanted: ByteArray): Int =
        (from..data.size - wanted.size).first { at -> wanted.indices.all { data[at + it] == wanted[it] } } + wanted.size

    /** The scene of this moment of the [clock], null after the last. */
    fun at(clock: Int): OpeningScene? = scenes.firstOrNull { clock >= it.start && clock < it.end }

    /** The picture for the clock of the [world], with its words. */
    fun paint(world: World, canvas: Canvas, on: Framebuffer, leftovers: Leftovers = Leftovers.NONE) {
        scene(world, canvas, on, leftovers)
        words(world, on)
    }

    /** The scene alone. After the last one the clock and the logo begin again. */
    fun scene(world: World, canvas: Canvas, on: Framebuffer, leftovers: Leftovers = Leftovers.NONE) {
        if (at(world.clock) == null) {
            world.clock = BEGINS
            world.titled = false
        }
        val scene = checkNotNull(at(world.clock))
        val record = SpaceObject(code.copy(scene.record, SpaceObject.SIZE), 0, 0)
        record.put16(TOLD, told(scene, world.clock))
        val sight = Sight(IntArray(9), if (scene.divisor == null) around(world.clock) else way, shades)
        scenery.alone(world, record, ModelTable.INTRO, STACK, sight, canvas, on, leftovers, AIR)
    }

    /** What is written over it, and the logo. No words in the first picture that has the logo. */
    fun words(world: World, on: Framebuffer) {
        if (world.titled) WORDS.lastOrNull { world.clock >= it.from }?.let {
            on.text(scenery.texts.expand(it.text), it.x, it.y, WHITE, NO_INKS, scenery.font, shadow = true)
        }
        if (world.clock >= STORY) world.titled = true
        if (world.titled) on.picture(logo, LOGO_X, LOGO_Y)
    }

    /** The word by which the model of a scene moves. */
    private fun told(scene: OpeningScene, clock: Int): Int {
        val gone = clock - scene.start
        return if (scene.divisor == null) gone shr 10 else (gone shl 4) / scene.divisor + scene.first
    }

    /** The light goes round the ship of scene 1. */
    private fun around(clock: Int): IntArray {
        val angle = ((clock - SHIP shr 11 and 0x1FF) - 0x140).coerceIn(0, 0x3F).minus(0x20) * 0x180
        val numbers = scenery.numbers
        return intArrayOf(HALF * numbers.sin(angle) shr 16, s16(0xA57E), HALF * numbers.cos(angle) shr 16)
    }

    private class Words(val from: Int, val text: Int, val x: Int, val y: Int)

    companion object {
        /** Where the clock begins (main:00a3). */
        const val BEGINS = 0x400
        /** From here on the choice of a start is shown. */
        const val CHOICE = 0x9C2334
        private const val STORY = 0x15CB40
        private const val SHIP = 0x5D340
        private const val LIGHT = 0x1C1
        private const val SHADES = 0x1C7
        private const val FIRST = 0x6F07
        private const val SECOND = 0x7111
        private const val SHIP_RECORD = 0xA3
        private const val MANY = 23
        private const val JUMP = 4
        private const val MODEL = 0x5A
        private const val TOLD = 0x72
        private const val HALF = 0x5A82
        private const val STACK = 0xF9EA
        private const val LOGO = 0xE0
        private const val LOGO_X = 0x40
        private const val LOGO_Y = 0xA9
        private const val AIR = 0x7F
        private const val WHITE = 0x0F
        private val NO_INKS = ByteArray(256)
        private val HANDLER = byteArrayOf(0xC7.toByte(), 0x06, 0xDC.toByte(), 0x09)
        private val DIVIDE = byteArrayOf(0xF7.toByte(), 0xF1.toByte())
        private val RECORD = byteArrayOf(0xC7.toByte(), 0x06, 0xE0.toByte(), 0x07)
        private val WORDS = listOf(Words(0x936654, 0x9417, 0x1E, 0x0F), Words(0x964FF4, 0x9418, 0x0A, 0x37), Words(0x993994, 0x9419, 0x0A, 1), Words(CHOICE, 0x941A, 0x28, 0x14))
    }
}
