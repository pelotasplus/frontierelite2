package dev.pelotasplus.frontier

import dev.pelotasplus.frontier.data.Bytes
import dev.pelotasplus.frontier.data.Program
import dev.pelotasplus.frontier.galaxy.SpaceObject
import dev.pelotasplus.frontier.rules.State
import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.sqrt

/** A program with nothing of the game's in it: only tables of sines and roots that are worked out here, so that rules run where no game is. */
object Made {
    private fun words(at: Int, value: (Int) -> Int, into: ByteArray) = repeat(2048) {
        into[at + 2 * it] = value(it).toByte()
        into[at + 2 * it + 1] = (value(it) shr 8).toByte()
    }

    val program: Program by lazy {
        val data = ByteArray(0x8940)
        words(0x5BFF, { (sin(it * PI / 2048) * 0x7FFF).toInt() }, data)
        words(0x6DFF, { minOf((sqrt(it / 2048.0) * 0x10000).toInt(), 0xFFFF) }, data)
        val names = listOf("main", "loader_data", "seg_42aa", "seg_214b", "el2m00", "el2m07", "el2m08")
        Program(names.associateWith { Bytes(ByteArray(0x9000)) } + ("data" to Bytes(data)), ByteArray(0))
    }

    fun state() = State.of(program).also { state ->
        for (thing in state.things) {
            thing.put8(0x5D, thing.slot)
            thing.put16s(0, intArrayOf(0x7F00, 0, 0, 0, 0x7F00, 0, 0, 0, 0x7F00))
        }
    }

    /** Every pair of the values that lie on a limit. */
    val limits = listOf(0, 1, -1, 0x7FFF, 0x8000, -0x8000, Int.MAX_VALUE, Int.MIN_VALUE)
    val longLimits = listOf(0L, 1L, -1L, 0xFFFFFFFFL, -0x100000000L, Long.MAX_VALUE, Long.MIN_VALUE)

    fun SpaceObject.standAt(x: Long, y: Long, z: Long) {
        this.x = x
        this.y = y
        this.z = z
    }
}
