package dev.pelotasplus.frontier

import dev.pelotasplus.frontier.audio.Adlib
import dev.pelotasplus.frontier.audio.Driver
import dev.pelotasplus.frontier.audio.Speaker
import dev.pelotasplus.frontier.audio.Switchboard
import dev.pelotasplus.frontier.audio.Writes

/** The switches as bytes from DS:4636 on, and dice that give what was thrown before, or always 0. */
open class Board(game: ByteArray? = null, private val dice: Iterator<IntArray>? = null) : Switchboard {
    val switches = HashMap<Int, Int>().apply {
        for (at in listOf(0x4636, 0x463A, 0x463B, 0x5709) + (0x4640..0x4648)) this[at] = 1
        this[0x463F] = 0
        game?.forEachIndexed { i, v -> if (0x4636 + i in this) this[0x4636 + i] = v.toInt() }
    }

    private fun isOn(at: Int) = switches.getValue(at) != 0
    override val hasEffects get() = isOn(0x4636)
    override val hasBeeps get() = isOn(0x463A)
    override val hasMusic get() = isOn(0x463B)
    override val isEndless get() = isOn(0x463F)
    override val doesTimeRun get() = isOn(0x5709)
    override fun isAllowed(tune: Int) = tune in 0..8 && isOn(0x4640 + tune)
    override var tune = -1
    override fun below(n: Int): Int {
        val (asked, thrown) = (dice ?: return 0).next()
        check(asked == n) { "a throw below $n, not below $asked" }
        return thrown
    }
}

fun driver(device: String, board: Board): Driver = if (device == "adlib") Adlib(Original.program, board) else Speaker(Original.program, board)

/** A slot by its number. */
fun Driver.call(slot: Int, ax: Int, bx: Int, cx: Int, into: Writes) = when (slot) {
    0x32C -> hum(bx, cx)
    0x330 -> endTune()
    0x334 -> start(into)
    0x338 -> tune(ax.toShort().toInt())
    0x33C -> close(into)
    0x340 -> effect(ax)
    0x344 -> near(ax, bx)
    0x348 -> loud(ax, bx)
    0x34C -> tick(into)
    0x350 -> endEffects()
    0x354 -> cutTune()
    else -> error("slot $slot")
}

/** As the recordings have them: three digits of the port, two of the value. */
fun Writes.hex() = buildString { for (i in 0..<size) append(port(i).toString(16).padStart(3, '0')).append(value(i).toString(16).padStart(2, '0')) }
