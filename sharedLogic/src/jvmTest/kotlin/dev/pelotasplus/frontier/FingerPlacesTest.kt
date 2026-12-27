package dev.pelotasplus.frontier

import dev.pelotasplus.frontier.game.Lasting
import dev.pelotasplus.frontier.rules.Doing
import dev.pelotasplus.frontier.rules.MapWords
import dev.pelotasplus.frontier.rules.desk.Desk
import dev.pelotasplus.frontier.rules.files.Filing
import dev.pelotasplus.frontier.rules.files.SaveFolder
import dev.pelotasplus.frontier.rules.files.Sort
import dev.pelotasplus.frontier.screens.Area
import dev.pelotasplus.frontier.screens.Key
import dev.pelotasplus.frontier.screens.OrbitMap
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What stands under a finger on each screen of the game. */
class FingerPlacesTest {
    private fun flying() = Player(0x201).launch().apply { until("the flight") { doing == Doing.BY_HAND } }

    private fun Player.choice(x: Int, y: Int) = screen.choiceAt(x, y)

    /** Every place where the mouse can click, found by a finger on its middle, and what is clicked for it gives its key. */
    private fun Player.hasAll(name: String, most: Int = 400) {
        val places = screen.places()
        assertTrue(places.size in 1..most, "$name: ${places.size}")
        for (place in places) {
            val (x, y) = places.pointOf(place) ?: continue
            val choice = assertNotNull(choice(x, y), "$name: ${place.code.toString(16)} at $x, $y")
            assertEquals(place.code, choice.area.code, name)
            assertEquals(place.code, places.last { it.holds(choice.place.first, choice.place.second) }.code, name)
            assertNull(choice.key, name)
        }
    }

    private fun List<Area>.pointOf(place: Area): Pair<Int, Int>? {
        for (y in place.top..place.bottom) for (x in place.left..place.right) if (last { it.holds(x, y) } === place) return x to y
        return null
    }

    @Test fun everyPlaceOfEveryPage() {
        val player = Player()
        player.hasAll("the view")
        player.press(Key.F5).go().hasAll("the weapons")
        player.press(Key.F5, Key.F4).go().hasAll("the desk")
        for (row in '2'..'4') player.press(Key.F1, Key.F4, row.code).go().hasAll("row $row of the desk")
        player.press(Key.F3)
        repeat(6) { player.go().hasAll("page ${player.state.status.page} about us").run { player.press(Key.F3) } }
        player.press(Key.F2).go().hasAll("the stars")
        player.press(0xF6).go().hasAll("a system")
        player.press(0xF6, 0xFA).go().hasAll("the galaxy")
        player.press(Key.F2).go()
        player.press(Key.F1, Key.F2, Key.F2).go().hasAll("the orbits")
        assertEquals(OrbitMap.MODULE, player.state.panel.screen)
        player.press(Key.ESCAPE, Key.ESCAPE).go().hasAll("the preferences")
        for (key in 0xF7..0xF9) player.press(key).go().hasAll("files ${key.toString(16)}")
    }

    /** The second click on a row of the desk is on another page: a finger that rests must not go on there. */
    @Test fun theSamePlaceOnAnotherPage() {
        val player = Player().press(Key.F4).go()
        val before = assertNotNull(player.choice(128, 54))
        assertTrue(before.isSame(assertNotNull(player.choice(129, 55))))
        player.press('3'.code).go()
        assertEquals(Desk.ADVERTS, player.state.desk.page)
        assertFalse(before.isSame(assertNotNull(player.choice(128, 54))))
    }

    /** A finger goes for the words. */
    @Test fun theWordsOfARow() {
        val player = Player().press(Key.F4).go()
        fun code(x: Int, y: Int) = player.choice(x, y)?.area?.code
        val rows = listOf(19, 54, 89, 124).map { assertNotNull(code(128, it)) }
        assertEquals(4, rows.distinct().size)
        assertEquals(rows, listOf(19, 54, 89, 124).map { code(200, it) })
        assertEquals(rows[3], code(200, 134))
        // The picture is no words.
        assertNull(code(60, 80))
        // Goods are bought and sold in one row: only the buttons tell which.
        player.press('4'.code).go()
        assertNotNull(code(128, 19))
        assertNull(code(200, 100))
        // The preferences stand in three columns: each button by the words behind it.
        player.press(Key.ESCAPE, Key.ESCAPE).go()
        assertEquals(1, player.state.files.mode)
        for (place in player.screen.places().filter { it.top < 168 }) {
            val y = place.top + place.bottom shr 1
            assertEquals(place.code, code(place.right + 20, y), "${place.code.toString(16)} at ${place.right}, $y")
        }
    }

    @Test fun theBarOfTheOrbits() {
        val player = Player().press(Key.F2, Key.F2).go()
        val bar = assertNotNull(player.choice(300, 181))
        assertTrue(bar.isBar)
        assertEquals(300 to 181, bar.place)
        assertFalse(assertNotNull(player.choice(264, 195)).isBar)
        // The same number is the first row of other pages.
        assertFalse(assertNotNull(Player().press(Key.F4, '4'.code).go().choice(128, 19)).isBar)
    }

    /** For the mouse a click on a row of the radio is one into the view, as in the original. */
    @Test fun theRowsOfTheRadio() {
        val player = flying()
        assertNull(player.choice(100, 30))
        player.press(Key.F4).go()
        val radio = player.screen.game.rules.radio
        assertTrue(radio.isOpen)
        val many = radio.rows.all.size
        assertTrue(many in 2..4, "$many")
        for (n in 0..<many) assertEquals('1'.code + n, player.choice(100, 0x18 + 0x1E * n)?.key, "row $n")
        assertNull(player.choice(100, 0x18 + 0x1E * many))
        assertTrue(player.screen.canTurn)
        // Beside them the ship can be steered: exactly beside, for a view has no buttons near which one means them.
        assertNull(player.choice(5, 30))
        val under = (0x18..0x9F).filter { player.choice(100, it) != null }
        assertEquals(0x1E * many, (0..0x9F).count { player.choice(100, it) != null })
        assertEquals((under.first()..under.last()).toList(), under)
        player.click(100, 0x18).go(2)
        assertTrue(radio.isOpen)
        assertEquals(many, radio.rows.all.size)
        // To all ships: two more rows instead.
        player.press(assertNotNull(player.choice(100, 0x18)?.key)).go()
        assertEquals(listOf(0x9807, 0x9808), radio.rows.all.map { it.text })
        // Six of them: four and a fifth that shows the others.
        repeat(4) { radio.rows.add(0x9807) }
        player.go()
        assertEquals('5'.code, player.choice(100, 0x90)?.key)
        player.press('5'.code).go()
        assertNull(player.choice(100, 0x18 + 0x1E * 2))
    }

    @Test fun aimedAtWhatIsNear() {
        val player = flying()
        val state = player.state
        val seen = state.things.filter { it.flag != 0 && it.slot != state.world.ship }
        // Nothing else is there but one.
        val one = seen.first()
        fun put(x: Int, y: Int) {
            for (thing in seen) if (thing !== one) thing.flag = 0
            one.flag = 8
            one.put16(0x6E, x)
            one.put16(0x70, y)
        }
        put(100, 80)
        state.world.target = 0
        assertEquals(100 to 80, player.screen.aimedAt(110, 86))
        assertEquals(110 to 87, player.screen.aimedAt(110, 87))
        assertEquals(100 to 80, player.screen.aimedAt(84, 80))
        assertEquals(83 to 80, player.screen.aimedAt(83, 80))
        state.world.target = one.slot
        assertEquals(110 to 86, player.screen.aimedAt(110, 86))
        // A thing half out of the view is aimed at from inside.
        state.world.target = 0
        put(-2, 80)
        assertEquals(0 to 80, player.screen.aimedAt(4, 80))
    }

    /** Of two the nearer, and a map's own things on the map of the orbits. */
    @Test fun aimedAtOnTheOrbits() {
        val player = Player().press(Key.F2, Key.F2).go(2)
        val state = player.state
        val target = generateSequence(0) { it + 1 }.take(320 * 160).map { it % 320 to it / 320 }
            .first { (x, y) -> player.screen.aimedAt(x, y) != x to y }
        val (x, y) = player.screen.aimedAt(target.first, target.second)
        assertTrue(abs(x - target.first) + abs(y - target.second) in 1..16)
        val middle = state.orbitMap.middle
        player.click(x, y).go()
        assertTrue(state.orbitMap.middle != middle || player.choice(x, y) == null)
        assertEquals(1 to 1, player.press(Key.F1, Key.F4).go().screen.aimedAt(1, 1))
    }

    /** ORIGINAL BUG: the policeman takes the places of the panel away. */
    @Test fun thePoliceman() {
        val player = Player().asked().go()
        assertNotNull(player.screen.wanted)
        for (y in 0..199 step 5) for (x in 0..319 step 5) assertNull(player.choice(x, y), "$x, $y")
        assertFalse(player.screen.canTurn)
    }

    @Test fun whatTurns() {
        val player = Player()
        assertTrue(player.screen.canTurn)
        for (map in listOf(intArrayOf(Key.F2), intArrayOf(0xF6), intArrayOf(0xF6, 0xFA))) assertTrue(player.press(*map).go().screen.canTurn)
        assertEquals(MapWords.GALAXY, player.state.panel.openMap)
        for (page in listOf(Key.F4, Key.F3)) assertFalse(player.press(page).go().screen.canTurn)
        assertFalse(player.press(Key.ESCAPE, Key.ESCAPE).go().screen.canTurn)
    }

    /** Where any key goes on, a tap anywhere does. */
    @Test fun aTapAnywhere() {
        val player = Player()
        assertFalse(player.screen.isAnyTap)
        player.press(Key.ESCAPE, Key.ESCAPE).go()
        assertFalse(player.screen.isAnyTap)
        player.press(Key.F1).crash()
        player.go(2)
        assertFalse(player.screen.isAnyTap)
        player.until("the stone") { player.screen.isAnyTap }
        assertNull(player.choice(160, 180))
        assertFalse(player.screen.canTurn)

        val prisoner = Player()
        prisoner.state.law.fine = 5000
        prisoner.press(Key.F4, '1'.code)
        assertTrue(prisoner.screen.isAnyTap)
        assertNull(prisoner.choice(128, 54))
    }

    /** A file that is no save: the page says so until a key or a tap comes. */
    @Test fun aMessageOfTheFiles() {
        val player = Player(lasting = Lasting(SaveFolder(mapOf("BAD._01" to ByteArray(5000)))))
        player.press(Key.ESCAPE, Key.ESCAPE, 0xF7).go()
        val filing = player.screen.game.rules.filing
        player.press(0x80 + filing.rows.indexOfFirst { it.sort == Sort.FILE }).go()
        assertEquals(Filing.NOT_A_SAVE, filing.notice?.text)
        assertTrue(player.screen.isAnyTap)
        assertNull(player.choice(20, 35))
        player.click(160, 100).go()
        assertFalse(player.screen.isAnyTap)
        assertNotNull(player.choice(20, 35))
    }

    /** What is held down goes on on the same page: the stock market may count its rows anew. */
    @Test fun theMarketStaysTheSame() {
        val player = Player().press(Key.F4, '4'.code).go()
        assertEquals(Desk.MARKET, player.state.desk.page)
        val before = assertNotNull(player.choice(128, 19))
        val money = player.state.career.money
        player.click(before.place.first, before.place.second).go()
        assertNotEquals(money, player.state.career.money)
        assertTrue(before.isSame(player.choice(128, 19)))
    }
}
