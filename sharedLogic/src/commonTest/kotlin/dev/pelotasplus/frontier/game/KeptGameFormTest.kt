package dev.pelotasplus.frontier.game

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** The file in which the app keeps a game while nobody looks at it. */
class KeptGameFormTest {
    private val made = KeptGame(ByteArray(140) { it.toByte() }, ByteArray(700) { (it * 7).toByte() })

    @Test fun thereAndBack() {
        for (game in listOf(made, KeptGame(ByteArray(0), ByteArray(0)), KeptGame(ByteArray(1), ByteArray(3)))) {
            val again = assertNotNull(KeptGame.read(game.write()))
            assertContentEquals(game.lasting, again.lasting)
            assertContentEquals(game.save, again.save)
        }
    }

    @Test fun whatIsCutOrLonger() {
        val file = made.write()
        for (size in file.indices) assertNull(KeptGame.read(file.copyOf(size)), "$size")
        assertNull(KeptGame.read(file + 0))
    }

    @Test fun eachChangedByte() {
        val file = made.write()
        for (at in file.indices) for (bit in listOf(1, 0x80)) assertNull(KeptGame.read(file.copyOf().also { it[at] = (it[at].toInt() xor bit).toByte() }), "$at")
    }

    /** Whole, but written by an app that we do not know. */
    @Test fun aLaterVersion() {
        assertNotNull(KeptGame.read(made.write(version = KeptGame.VERSION)))
        assertNull(KeptGame.read(made.write(version = KeptGame.VERSION + 1)))
    }

    @Test fun lengthsBeyondAnyFile() {
        val file = made.write()
        for (lengths in listOf(Int.MAX_VALUE to Int.MAX_VALUE, Int.MAX_VALUE to 1, 0 to Int.MAX_VALUE, -1 to 841, Int.MIN_VALUE to Int.MIN_VALUE)) {
            assertNull(KeptGame.read(KeptGame.signed(file.copyOf().also {
                for (n in 0..3) {
                    it[8 + n] = (lengths.first ushr 8 * n).toByte()
                    it[12 + n] = (lengths.second ushr 8 * n).toByte()
                }
            })), "$lengths")
        }
    }
}
