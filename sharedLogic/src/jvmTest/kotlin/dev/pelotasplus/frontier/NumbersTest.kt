package dev.pelotasplus.frontier

import dev.pelotasplus.frontier.numbers.Clock
import dev.pelotasplus.frontier.numbers.Dice
import dev.pelotasplus.frontier.numbers.LongNum
import dev.pelotasplus.frontier.numbers.Moment
import dev.pelotasplus.frontier.numbers.Num
import dev.pelotasplus.frontier.numbers.Numbers
import dev.pelotasplus.frontier.numbers.stepOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.serialization.json.JsonNull

class NumbersTest {
    private fun words(a: Num) = listOf(a.mantissa and 0xFFFF, a.exponent and 0xFFFF)
    private fun words(a: Int) = listOf(a ushr 16, a and 0xFFFF)
    private fun words(a: LongNum) = words(a.mantissa) + (a.exponent and 0xFFFF)

    private fun answer(n: Numbers, call: String, v: List<Int>): List<Int> {
        fun num(i: Int) = Num(v[i], v[i + 1])
        fun long(i: Int) = LongNum(v[i], v[i + 1])
        return when (call) {
            "make" -> words(n.make(v[0]))
            "make_signed" -> words(n.makeSigned(v[0]))
            "mul" -> words(n.mul(num(0), num(2)))
            "div" -> words(n.div(num(0), num(2)))
            "raw_div" -> words(n.rawDiv(num(0), num(2)))
            "add" -> words(n.add(num(0), num(2)))
            "norm" -> words(n.norm(num(0)))
            "norm_up" -> words(n.normUp(num(0)))
            "root" -> words(n.root(num(0)))
            "whole" -> words(n.whole(num(0)))
            "whole_unsigned" -> words(n.wholeUnsigned(num(0)))
            "to_word" -> listOf(n.toWord(num(0)) and 0xFFFF)
            "square_root" -> listOf(n.squareRoot(v[0]))
            "length" -> listOf(n.length(v[0].toShort().toInt(), v[1].toShort().toInt(), v[2].toShort().toInt()))
            "direction" -> n.direction(v[0], v[1]).map { it and 0xFFFF }
            "ratio" -> n.ratio(v[0].toUInt(), v[1].toUInt()).let { words(it.first.toInt()) + words(it.second.toInt()) }
            "long_add" -> words(n.longAdd(long(0), long(2)))
            "long_sub" -> words(n.longSub(long(0), long(2)))
            "long_full" -> words(n.longFull(long(0)))
            "long_root" -> words(n.longRoot(long(0)))
            "long_mul" -> words(n.longMul(num(0), num(2)))
            else -> error("No routine $call")
        }
    }

    @Test fun everyRoutineEqualsTheGame() {
        val numbers = Numbers(Original.program)
        val counts = HashMap<String, Int>()
        for (case in Reference.cases("numbers") + Reference.cases("numbers-model")) {
            val call = case.text("call")
            val given = case.list("in").map { it.bits }
            assertEquals(case.list("out").map { it.int }, answer(numbers, call, given), "$call $given")
            counts[call] = (counts[call] ?: 0) + 1
        }
        assertEquals(21, counts.size)
        assertEquals(270, counts.remove("ratio"))
        assertEquals(setOf(250), counts.values.toSet())
    }

    @Test fun aDivisionByNothingIsNoCrash() {
        val numbers = Numbers(Original.program)
        assertEquals(Num(5, 4), numbers.div(Num(0x4000, 3), Num(0, 5)))
        assertEquals(1, numbers.rawDiv(Num(0x4000, 3), Num(0, 5)).mantissa)
    }

    @Test fun everyThrow() {
        for (case in Reference.cases("dice")) {
            val dice = Dice(case.bits("a"), case.bits("b"))
            val got = when (case.text("call")) {
                "raw" -> dice.raw()
                "below" -> dice.below(case.int("argument"))
                else -> dice.jitter(case.int("argument"))
            }
            assertEquals(listOf(case.bits("result"), case.bits("next_a"), case.bits("next_b")), listOf(got, dice.a, dice.b), "$case")
        }
    }

    @Test fun everyPass() {
        for (case in (Reference.cases("clock") + Reference.cases("clock-model")).filter { it.text("kind") == "pass" }) {
            val clock = Clock(case.bits("day"), case.bits("fraction"))
            val timed = case.getValue("timed").takeIf { it != JsonNull }?.let { case.list("timed") }?.let { Moment(it[0].bits, it[1].bits) }
            assertEquals(case.list("events").map { it.int }, clock.advance(case.bits("step"), timed), "$case")
            assertEquals(case.bits("day_after") to case.bits("fraction_after"), clock.day to clock.fraction, "$case")
        }
    }

    @Test fun everyTick() {
        for (case in Reference.cases("clock").filter { it.text("kind") == "ticks" }) assertEquals(case.bits("gained"), stepOf(case.int("ticks"), case.bits("rate")))
    }
}
