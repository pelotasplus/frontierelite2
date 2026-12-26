package dev.pelotasplus.frontier.audio

import dev.pelotasplus.frontier.data.Bytes
import dev.pelotasplus.frontier.data.Program
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Switches that are all on, and dice that give what they are told. */
internal class Told(var allowed: Set<Int> = (0..8).toSet(), private val dice: (Int) -> Int = { 0 }) : Switchboard {
    override var hasEffects = true
    override var hasBeeps = true
    override var hasMusic = true
    override var isEndless = false
    override var doesTimeRun = true
    override fun isAllowed(tune: Int) = tune in allowed
    override var tune = -1
    var thrown = 0
    override fun below(n: Int): Int { thrown++; return dice(n) }
}

/** A driver's file with nothing of the game's in it: the tables point at programs of our own. Order 1 is [program]. */
internal object MadeUp {
    /** Both of them, for who changes the card. */
    fun both() = Program(mapOf("el2adlib" to adlib()["el2adlib"], "el2spk" to speaker()["el2spk"]), ByteArray(0))

    const val AT = 0x7000

    private fun ByteArray.word(at: Int, value: Int) { this[at] = value.toByte(); this[at + 1] = (value shr 8).toByte() }

    fun adlib(vararg program: Int) = Program(mapOf("el2adlib" to Bytes(ByteArray(0x8000).apply {
        word(0x1871, 0x2000)
        for (n in 0..0x3F) word(0x2000 + 2 * n, AT + 0x100)
        word(0x2002, AT)
        for (n in 0..9) { word(0x84A + 2 * n, 0x600 + 0x43 * n); this[0x85E + n] = n.toByte() }
        for (n in 0..11) word(0x867 + 2 * n, 0x157 + 16 * n)
        program.forEachIndexed { i, v -> this[AT + i] = v.toByte() }
        this[AT + 0x100] = 1
        this[AT + 0x101] = 1
        this[AT + 0x102] = 0x88.toByte()
        // Every effect asks for the order of its number.
        for (n in 0..0x31) this[0x95 + n] = n.toByte()
    })), ByteArray(0))

    fun speaker(vararg program: Int) = Program(mapOf("el2spk" to Bytes(ByteArray(0x800).apply {
        for (n in 0..8) word(0x61F + 2 * n, 0x780)
        word(0x621, 0x700)
        for (n in 0..9) word(0x672 + 2 * n, 0x790)
        for (n in 0..100) word(0x1B7 + 2 * n, 1000 + n)
        this[0x780] = -1
        this[0x790] = 0x80.toByte()
        this[0x791] = 0xFF.toByte()
        program.forEachIndexed { i, v -> this[0x700 + i] = v.toByte() }
        this[0x93 + 1] = 1
    })), ByteArray(0))
}

class DriverTest {
    private val writes = Writes()

    private fun ticks(driver: Driver, many: Int): List<Int> {
        writes.clear()
        repeat(many) { driver.tick(writes) }
        return (0..<writes.size).map { writes.port(it) shl 8 or writes.value(it) }
    }

    /** The ring has room for sixteen: after as many the first is written over, and to the driver it is empty again. */
    @Test fun sixteenOrders() {
        val board = Told()
        val driver = Adlib(MadeUp.adlib(0, 0x7F, 0x30, 0x20, 0x88), board)
        driver.start(writes)
        ticks(driver, 9)
        repeat(16) { driver.effect(1) }
        assertTrue(ticks(driver, 9).isEmpty())
        repeat(17) { driver.effect(1) }
        assertTrue(ticks(driver, 9).isNotEmpty())
    }

    /** A program that runs on past its driver finds zeros up to the end of the 64K, and then its beginning. No trap on Wasm. */
    @Test fun aProgramThatRunsOut() {
        val driver = Adlib(MadeUp.adlib(0, 0x7F, 0x84, 0xFE, 0xFF), Told())
        driver.start(writes)
        driver.effect(1)
        ticks(driver, 5000)
        val speaker = Speaker(MadeUp.speaker(9, 255, 255), Told())
        speaker.start(writes)
        speaker.effect(1)
        ticks(speaker, 5000)
    }

    /** One that goes round without a note would hold the original for good; here its channel stops. */
    @Test fun aProgramThatGoesRound() {
        val driver = Adlib(MadeUp.adlib(0, 0x7F, 0x84, 0x02, 0x70), Told())
        driver.start(writes)
        driver.effect(1)
        ticks(driver, 20)
        driver.effect(2)
        ticks(driver, 20)
    }

    @Test fun noTuneAllowed() {
        val board = Told(emptySet())
        val driver = Adlib(MadeUp.adlib(), board)
        driver.start(writes)
        driver.tune(-1)
        assertEquals(-1, board.tune)
        assertEquals(40, board.thrown)
    }

    @Test fun aTuneBeyondTheTable() {
        val board = Told()
        val driver = Adlib(MadeUp.adlib(), board)
        for (n in intArrayOf(9, 0x7FFF)) {
            driver.start(writes)
            driver.tune(n)
            assertEquals(0, board.tune, "Another one, by the dice.")
        }
    }

    @Test fun theSpeakerHasNoTune() {
        val board = Told()
        val driver = Speaker(MadeUp.speaker(1, 0x30, 9), board)
        driver.start(writes)
        ticks(driver, 9)
        driver.tune(1)
        driver.hum(9, 9)
        assertEquals(-1, board.tune)
        assertTrue(ticks(driver, 9).isEmpty())
        driver.effect(1)
        assertTrue(ticks(driver, 9).isNotEmpty())
    }
}
