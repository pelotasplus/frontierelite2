package dev.pelotasplus.frontier.ui

import dev.pelotasplus.frontier.screens.Area
import dev.pelotasplus.frontier.screens.Choice
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Fingers on a made-up table: a view above 100, and below it buttons of 20 points, each beside the next. */
class FingersTest {
    private class Made : Table {
        val said = ArrayList<String>()
        var codes = listOf(1, 2, 0x62, 0x78, 0x80)
        var page = 0
        var keyed: Int? = null
        /** Its first button is meant wherever the finger is. */
        var isEverywhere = false
        var turned = 0f to 0f

        override var canTurn = true
        override var isAnyTap = false
        override fun choiceAt(x: Int, y: Int): Choice? {
            val n = if (isEverywhere) 0 else x / 20
            if (y < 100 && !isEverywhere || n !in codes.indices) return null
            val isBar = codes[n] == 0x80
            return Choice(Area(20 * n, 100, 20 * n + 19, 119, codes[n]), keyed, isBar, (if (isBar) x else 20 * n + 10) to 110, listOf(page))
        }

        override fun aimedAt(x: Int, y: Int) = x + 1 to y
        override fun choose(at: Pair<Int, Int>) { said += "choose ${at.first},${at.second}" }
        override fun key(code: Int) { said += "key $code" }
        override fun press(at: Pair<Int, Int>?) { said += if (at == null) "let go" else "press ${at.first},${at.second}" }
        override fun turn(across: Float, down: Float) { turned = turned.first + across to turned.second + down }
        override fun turning(isOn: Boolean) { said += if (isOn) "turn" else "still" }
        fun all() = said.toList().also { said.clear() }
    }

    private val table = Made()
    private val fingers = Fingers(table)
    private fun rest(passes: Int) = repeat(passes) { fingers.pass() }

    @Test fun aTap() {
        fingers.down(1, 50f, 50f)
        rest(40)
        assertEquals(emptyList(), table.all())
        fingers.up(1)
        assertEquals(listOf("choose 51,50"), table.all())
        rest(1)
        assertEquals(emptyList(), table.all())
    }

    @Test fun aDrag() {
        fingers.down(1, 50f, 50f)
        fingers.move(1, 60f, 50f)
        fingers.move(1, 70f, 50f)
        assertEquals(15f to 0f, table.turned)
        fingers.up(1)
        assertEquals(listOf("turn", "still"), table.all())
    }

    /** Four points are a finger that trembles, five are a way; what it goes after that is all counted. */
    @Test fun fourPointsAndFive() {
        fingers.down(1, 50f, 50f)
        fingers.move(1, 50f, 54f)
        fingers.up(1)
        assertEquals(listOf("choose 51,54"), table.all())
        fingers.down(2, 50f, 50f)
        fingers.move(2, 50f, 55f)
        assertEquals(listOf("turn"), table.all())
        assertEquals(0f to 0f, table.turned)
        fingers.move(2, 50f, 54f)
        fingers.move(2, 50f, 52.5f)
        assertEquals(0f to -2.5f, table.turned)
        fingers.up(2)
        assertEquals(listOf("still"), table.all())
    }

    @Test fun aFingerOnARow() {
        fingers.down(1, 5f, 110f)
        assertEquals(1, fingers.shown?.choice?.area?.code)
        fingers.move(1, 25f, 112f)
        assertEquals(2, fingers.shown?.choice?.area?.code)
        assertEquals(25 to 112, fingers.shown?.run { x to y })
        fingers.up(1)
        assertEquals(listOf("choose 30,110"), table.all())
        assertNull(fingers.shown)
    }

    @Test fun offThePicture() {
        fingers.down(1, 5f, 110f)
        fingers.move(1, -9f, 90f)
        assertNull(assertNotNull(fingers.shown).choice)
        fingers.up(1)
        for ((x, y) in listOf(-1f to 50f, 320f to 50f, 50f to -1f, 50f to 200f)) {
            fingers.down(2, x, y)
            fingers.move(2, 100f, 50f)
            fingers.up(2)
        }
        assertEquals(emptyList(), table.all())
    }

    /** On a page the words of a row reach to its end, and a panel's button a little beyond the edge: but not for a finger beside the picture. */
    @Test fun nothingIsMeantBesideThePicture() {
        table.isEverywhere = true
        for ((x, y) in listOf(400f to 110f, -1f to 110f, 100f to 200f, 100f to -1f)) {
            fingers.down(1, 5f, 110f)
            fingers.move(1, x, y)
            assertNull(assertNotNull(fingers.shown).choice, "$x, $y")
            rest(20)
            fingers.up(1)
            assertEquals(emptyList(), table.all(), "$x, $y")
        }
        // One that is pressed is let go there.
        fingers.down(1, 5f, 110f)
        rest(15)
        fingers.move(1, 400f, 110f)
        assertEquals(1, table.all().count { it == "let go" })
        fingers.up(1)
    }

    /** What has only a key gives that, and has nothing to be pressed. */
    @Test fun aRowWithAKey() {
        table.keyed = 0x32
        fingers.down(1, 5f, 110f)
        rest(30)
        fingers.up(1)
        assertEquals(listOf("key 50"), table.all())
    }

    @Test fun resting() {
        fingers.down(1, 5f, 110f)
        rest(14)
        assertEquals(emptyList(), table.all())
        rest(1)
        assertEquals(listOf("press 10,110"), table.all())
        rest(30)
        fingers.up(1)
        assertEquals(listOf("let go"), table.all())
    }

    @Test fun anotherRowBeginsAnew() {
        fingers.down(1, 5f, 110f)
        rest(14)
        fingers.move(1, 7f, 110f)
        fingers.move(1, 25f, 110f)
        rest(14)
        assertEquals(emptyList(), table.all())
        rest(1)
        assertEquals(listOf("press 30,110"), table.all())
        // Off what is pressed: it is let go, and nothing else is chosen.
        fingers.move(1, 5f, 110f)
        fingers.up(1)
        assertEquals(listOf("let go"), table.all())
    }

    /** The energy bomb and the capsule. */
    @Test fun bombAndCapsuleNeverRest() {
        for ((n, x) in listOf(45f, 65f).withIndex()) {
            fingers.down(n.toLong(), x, 110f)
            rest(100)
            assertEquals(emptyList(), table.all())
            fingers.up(n.toLong())
            assertEquals(1, table.all().size)
        }
    }

    @Test fun theBar() {
        fingers.down(1, 85f, 110f)
        assertNull(fingers.shown)
        fingers.move(1, 90f, 30f)
        fingers.move(1, 300f, 110f)
        rest(3)
        fingers.up(1)
        assertEquals(listOf("press 85,110", "press 90,110", "press 99,110", "let go"), table.all())
    }

    private fun turning() {
        fingers.down(9, 50f, 50f)
        fingers.move(9, 60f, 50f)
        assertEquals(listOf("turn"), table.all())
    }

    /** The left button with the right one held is the gun. */
    @Test fun steeringAndChoosing() {
        turning()
        fingers.down(1, 5f, 110f)
        rest(50)
        fingers.move(9, 65f, 50f)
        fingers.up(1)
        assertEquals(listOf("choose 10,110"), table.all())
        assertEquals(10f to 0f, table.turned)
        // The bar too is chosen once then.
        fingers.down(2, 85f, 110f)
        fingers.up(2)
        assertEquals(listOf("choose 85,110"), table.all())
        fingers.up(9)
        assertEquals(listOf("still"), table.all())
    }

    @Test fun pressingThenTurning() {
        fingers.down(1, 5f, 110f)
        rest(15)
        table.all()
        fingers.down(9, 50f, 50f)
        assertEquals(emptyList(), table.all())
        fingers.move(9, 60f, 50f)
        assertEquals(listOf("let go", "turn"), table.all())
        rest(20)
        fingers.up(1)
        assertEquals(emptyList(), table.all())
    }

    @Test fun twoOnThePanel() {
        fingers.down(1, 5f, 110f)
        fingers.down(2, 25f, 110f)
        fingers.up(2)
        assertEquals(emptyList(), table.all())
        fingers.up(1)
        assertEquals(listOf("choose 10,110"), table.all())
    }

    @Test fun twoInTheView() {
        turning()
        fingers.down(2, 100f, 50f)
        fingers.move(2, 120f, 50f)
        fingers.up(2)
        assertEquals(emptyList(), table.all())
        assertEquals(5f to 0f, table.turned)
    }

    @Test fun aTapAnywhere() {
        table.canTurn = false
        fingers.down(1, 50f, 50f)
        fingers.up(1)
        assertEquals(emptyList(), table.all())
        table.isAnyTap = true
        fingers.down(1, 50f, 50f)
        fingers.move(1, 90f, 50f)
        fingers.up(1)
        assertEquals(listOf("choose 90,50"), table.all())
    }

    @Test fun cancel() {
        turning()
        fingers.down(1, 5f, 110f)
        fingers.cancel()
        assertEquals(listOf("still"), table.all())
        assertNull(fingers.shown)
        fingers.move(9, 90f, 50f)
        fingers.move(1, 25f, 110f)
        rest(20)
        for (id in listOf(9L, 1L)) fingers.up(id)
        assertEquals(emptyList(), table.all())
        fingers.down(1, 5f, 110f)
        rest(15)
        fingers.down(3, 50f, 50f)
        table.all()
        fingers.cancel()
        assertEquals(listOf("let go"), table.all())
        fingers.up(3)
        assertEquals(emptyList(), table.all())
        // And then all begins anew.
        aTap()
    }

    /** Another page came, or the end: what is held there is not meant for that. */
    @Test fun theScreenChanges() {
        fingers.down(1, 5f, 110f)
        rest(15)
        table.all()
        table.page = 1
        rest(1)
        assertEquals(listOf("let go"), table.all())
        rest(20)
        fingers.up(1)
        assertEquals(emptyList(), table.all())
        fingers.down(1, 85f, 110f)
        table.all()
        table.codes = listOf(1)
        rest(1)
        assertEquals(listOf("let go"), table.all())
        fingers.up(1)
        turning()
        fingers.down(1, 90f, 50f)
        table.canTurn = false
        rest(1)
        assertEquals(listOf("still"), table.all())
        table.isAnyTap = true
        for (id in listOf(9L, 1L)) fingers.up(id)
        assertEquals(emptyList(), table.all())
    }

    /** A finger that chooses sees another page, and its rest begins there. */
    @Test fun anotherPageUnderAFingerThatChooses() {
        fingers.down(1, 5f, 110f)
        rest(14)
        table.page = 1
        rest(14)
        assertEquals(emptyList(), table.all())
        rest(2)
        assertTrue(table.all().single().startsWith("press"))
    }
}
