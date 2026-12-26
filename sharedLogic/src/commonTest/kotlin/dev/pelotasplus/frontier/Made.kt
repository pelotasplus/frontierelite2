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
    /** The one model there is. */
    const val MODEL = 2

    private fun words(at: Int, value: (Int) -> Int, into: ByteArray) = repeat(2048) {
        into[at + 2 * it] = value(it).toByte()
        into[at + 2 * it + 1] = (value(it) shr 8).toByte()
    }

    val program: Program by lazy {
        val data = ByteArray(0x8940)
        words(0x5BFF, { (sin(it * PI / 2048) * 0x7FFF).toInt() }, data)
        words(0x6DFF, { minOf((sqrt(it / 2048.0) * 0x10000).toInt(), 0xFFFF) }, data)
        val names = listOf("main", "code2", "loader_data", "seg_42aa", "seg_214b", "el2mcga3", "el2math3") + (0..19).map { "el2m" + "$it".padStart(2, '0') }
        val models = ByteArray(0xFFFF)
        fun word(at: Int, value: Int) { models[at] = value.toByte(); models[at + 1] = (value shr 8).toByte() }
        word(4 + MODEL, 0x400)
        // Its head: no points, no sides and no program, a radius, and a mass of 20 tonnes in what it flies by.
        listOf(0x20, 0x1E, 0, 0, 4, 9, 0, 0x100, 0, 0, 0, 0x4000, 0x4000, 0x24, 0x28).forEachIndexed { i, v -> word(0x404 + 2 * i, v) }
        word(0x404 + 0x28 + 6, 20)
        val main = ByteArray(0xFFFF)
        // How hard two of the guns hit: one that shoots and one that burns.
        fun strong(gun: Int, value: Int) { main[0x7B + 2 * gun] = value.toByte(); main[0x7C + 2 * gun] = (value shr 8).toByte() }
        strong(3, 1500)
        strong(4, 1)
        // Two offences: one that somebody must see, for 70 credits, and one that the station itself speaks of, for 50.
        val law = ByteArray(0xFFFF)
        fun offence(number: Int, vararg words: Int) = words.forEachIndexed { i, v ->
            law[0x6C5 + 8 * number + 2 * i] = v.toByte()
            law[0x6C6 + 8 * number + 2 * i] = (v shr 8).toByte()
        }
        offence(3, 9, 70, 7, 11)
        offence(1, 4, 50, 2, 0)
        offence(9, 9, 90, 4, 60)
        // Where a rank begins, from the twelfth down.
        val careers = ByteArray(0xFFFF)
        for (n in 0..12) (n * n * n * n).let { least ->
            careers[0x11B7 + 2 * (12 - n)] = least.toByte()
            careers[0x11B8 + 2 * (12 - n)] = (least shr 8).toByte()
        }
        Program(names.associateWith { Bytes(ByteArray(0xFFFF)) } + ("main" to Bytes(main)) + ("el2m14" to Bytes(careers)) + ("el2m15" to Bytes(law)) + ("seg_42aa" to Bytes(models)) + ("data" to Bytes(data)), ByteArray(0x10000))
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
