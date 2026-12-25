package dev.pelotasplus.frontier

import dev.pelotasplus.frontier.numbers.Dice
import dev.pelotasplus.frontier.rules.State
import java.io.File
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class StateTest {
    @Test
    fun everySnapshotComesBack() {
        val state = State.of(Original.program)
        var count = 0
        for (set in SETS) for (base in Reference.calls(set).bases) {
            state.load(base)
            assertContentEquals(base, state.snapshot(), set)
            count++
        }
        assertTrue(count >= SETS.size)
    }

    @Test
    fun theDiceAreInTheData() {
        val state = State.of(Original.program)
        val same = Dice(state.dice.a, state.dice.b)
        repeat(3) { state.dice.raw() }
        repeat(3) { same.raw() }
        val bytes = state.world.data
        val words = List(2) { n -> (0..3).fold(0) { sum, k -> sum or (bytes[0x1FD9 + 4 * n + k].toInt() and 0xFF shl 8 * k) } }
        assertEquals(listOf(same.a, same.b), words)
    }

    @Test
    fun aThingTakesTheHighestFreePlace() {
        val state = State.of(Original.program)
        for (thing in state.things) thing.flag = 1
        state.things[7].flag = 0
        state.things[3].flag = 0
        val made = checkNotNull(state.add(0x4F, state.things[1]))
        assertEquals(7 to 7, made.slot to made.u8(0x5D))
        state.remove(made)
        assertEquals(7, state.free())
    }

    /** Two names for one place would go unseen when one of them is changed. A part of another's place is worked out from it. */
    @Test
    fun anAddressHasOneName() {
        val taken = HashMap<Int, String>()
        val twice = ArrayList<String>()
        for (file in File("sharedLogic/src/commonMain/kotlin").walk().filter { it.extension == "kt" && it.name != "Fields.kt" }) for (line in file.readLines()) {
            val (name, kind, at, count) = NAME.find(line)?.destructured ?: continue
            val place = at.toInt(16)
            val bits = if (kind == "bit") listOf(8 * place + count.toInt()) else {
                val size = SIZES.getValue(kind) * if (kind == "words" || kind == "array" || kind == "longs") count.toInt() else 1
                8 * place..<8 * (place + size)
            }
            val here = "${file.nameWithoutExtension}.$name"
            bits.mapNotNullTo(LinkedHashSet()) { taken.put(it, here) }.forEach { twice += "$here and $it at $at" }
        }
        assertTrue(taken.size > 100, "found ${taken.size}")
        assertEquals(emptyList(), twice)
    }

    private companion object {
        val SETS = listOf("laws", "hits", "steer", "passes", "jumps", "damage", "market", "board", "ends", "asked")
        val NAME = Regex("""va[lr] (\w+)(?:: \w+)? (?:by (?:\w+\.)*(?=\w+\()|= (?:\w+\.)*(?=words\(|longs\())(u8|s8|u16|s16|i32|i64|bit|flag|words|array|longs|pointer)\(0x([0-9A-F]+)(?:, (\d+))?\)""")
        val SIZES = mapOf("u8" to 1, "s8" to 1, "flag" to 1, "u16" to 2, "s16" to 2, "words" to 2, "array" to 2, "i32" to 4, "longs" to 4, "pointer" to 4, "i64" to 8)
    }
}
