package dev.pelotasplus.frontier.ui

import dev.pelotasplus.frontier.galaxy.Square
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class StarSearchTest {
    private val galaxy = Original.library.galaxy
    private val search = StarSearch(galaxy)

    @Test fun byName() {
        for (text in listOf("sol", " Sol ", "SOL")) assertEquals(0xA925C600.toInt(), assertIs<StarSearch.Result.One>(search.find(text)).number.bits)
    }

    @Test fun byPlace() {
        val all = assertIs<StarSearch.Result.Many>(search.find("0,0")).numbers
        assertEquals(11, all.size)
        assertEquals(0xA925C600.toInt(), all.first().bits)
        val found = search.find("-3, 4, 2")
        if (galaxy.count(Square(5909, 5416)) > 2) {
            val number = assertIs<StarSearch.Result.One>(found).number
            assertEquals(Square(5909, 5416) to 2, number.square to number.n)
        } else {
            assertTrue("no such star" in assertIs<StarSearch.Result.Nothing>(found).message)
        }
        assertTrue("no such star" in assertIs<StarSearch.Result.Nothing>(search.find("0,0,11")).message)
        assertTrue("no such star" in assertIs<StarSearch.Result.Nothing>(search.find("0,0,-1")).message)
    }

    @Test fun nothingFoundIsSaid() {
        for (text in listOf("", "x", "1,2,3,4", "99999,0", "2147483647,2147483647", "-5912,-5412", "0,0,99")) {
            assertTrue(assertIs<StarSearch.Result.Nothing>(search.find(text), text).message.isNotBlank())
        }
        val dice = Random(1)
        repeat(1000) { search.find(String(CharArray(dice.nextInt(12)) { "0123456789,-- abSol\u0083\n".random(dice) })) }
    }
}
