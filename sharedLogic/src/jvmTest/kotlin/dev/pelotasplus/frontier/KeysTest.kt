package dev.pelotasplus.frontier

import dev.pelotasplus.frontier.draw.Colours
import dev.pelotasplus.frontier.draw.view.World
import dev.pelotasplus.frontier.galaxy.SpaceObject
import dev.pelotasplus.frontier.rules.State
import dev.pelotasplus.frontier.screens.Area
import dev.pelotasplus.frontier.screens.Keyboard
import dev.pelotasplus.frontier.screens.Pointer
import dev.pelotasplus.frontier.screens.readAreas
import dev.pelotasplus.frontier.screens.without
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Single calls of the original for keyboard, pointer and camera. */
class KeysTest {
    private val head = Reference.head("keys", "step3")
    private val meanings = unpack(head.getValue("meanings").text)
    private val skipped = head.list("skip").map { it.numbers() }

    private fun state(case: Case): State {
        val state = State(Original.program, World(ByteArray(World.SIZE), Array(115) { SpaceObject(ByteArray(SpaceObject.SIZE), it, 0) }, Colours()))
        for (piece in case.list("set")) {
            val (at, bytes) = piece.list
            bytes.bytes.copyInto(state.world.data, at.int)
        }
        for (thing in state.things) thing.put8(0x5D, thing.slot)
        if (case.has("things")) for (one in case.list("things")) {
            val (slot, flag, x, y) = one.numbers()
            state.things[slot].flag = flag
            state.things[slot].put16(0x6E, x)
            state.things[slot].put16(0x70, y)
        }
        if (case.has("model")) state.ship.put16(0x5A, case.int("model"))
        return state
    }

    private fun check(kind: String, size: Int, one: (Case, State) -> List<Any>?) {
        val seen = head.getValue("seen").obj.list(kind).map { it.numbers() }
        val cases = head.list("cases").map { Case(it.obj) }.filter { it.text("kind") == kind }
        val wrong = cases.mapNotNull { case ->
            val state = state(case)
            val gives = one(case, state)
            val after = case.bytes("after")
            var n = 0
            var said: String? = null
            for ((from, to) in seen) for (at in from..<to) {
                val ours = state.world.data[at]
                if (ours != after[n] && said == null && skipped.none { (low, high) -> at in low..<high }) {
                    said = "DS:${at.toString(16)} is ${ours.toUByte().toString(16)}, not ${after[n].toUByte().toString(16)}"
                }
                n++
            }
            val theirs = case.list("gives").map { if (kind == "places") it.numbers().toList() else it.bits }
            if (said == null && gives != null && gives != theirs) said = "gives $gives, not $theirs"
            said?.let { "${case.name}: $it" }
        }
        assertTrue(wrong.isEmpty(), "$kind: ${wrong.size} of ${cases.size} differ\n" + wrong.take(8).joinToString("\n"))
        assertEquals(size, cases.size)
    }

    /** The bytes of the keyboard's wire, and what a key means there, are the test's: the app is told keys and meanings. */
    @Test fun everyKey() = check("scan", sizes.getValue("scan")) { case, state ->
        val keys = Keyboard(state)
        val code = case.int("code")
        val isGrey = case.int("flags") and 1 != 0
        val key = code and 0x7F
        when {
            code == 0xE0 -> Unit
            code and 0x80 != 0 -> keys.up(key, isGrey)
            else -> {
                keys.down(key, isGrey)
                val hasShift = state.cockpit.isHeld(0x2A) || state.cockpit.isHeld(0x36)
                val meaning = meanings[if (isGrey || hasShift) key else key + 0x80].toInt() and 0xFF
                if (meaning != 0xFF) keys.give(meaning)
            }
        }
        null
    }

    @Test fun everyPointer() = check("pointer", sizes.getValue("pointer")) { case, state ->
        val (x, y) = case.ints("mouse")
        Pointer(state).pass(case.list("areas").map { it.numbers().let { (a, b, c, d, code) -> Area(a, b, c, d, code) } }, x to y, case.int("buttons"))
        listOf(state.devices.x and 0xFFFF, state.devices.y and 0xFFFF)
    }

    @Test fun everyCamera() = check("camera", sizes.getValue("camera")) { _, state ->
        Keyboard(state).camera()
        null
    }

    @Test fun everyAim() = check("aim", sizes.getValue("aim")) { _, state ->
        Pointer(state).aim()
        null
    }

    @Test fun everyPlace() = check("places", sizes.getValue("places")) { case, _ ->
        val areas = case.list("areas").map { it.numbers().let { (a, b, c, d, code) -> Area(a, b, c, d, code) } }
        val given = Case(case.json.getValue("with").obj)
        val out = when (case.text("call")) {
            "clear" -> emptyList()
            "panel" -> readAreas(Original.program["loader_data"], 0x5D7)
            "add" -> areas + given.list("list").map { it.numbers().let { (a, b, c, d, code) -> Area(a, b, c, d, code) } }
            "remove" -> areas.without(given.int("AX"))
            else -> areas + Area.around(given.int("AX"), given.int("BX"), given.int("DX"), given.int("CX"), if (given.has("DI")) given.int("DI") else given.int("CX"))
        }
        out.map { listOf(it.left, it.top, it.right, it.bottom, it.code) }
    }

    private companion object {
        val sizes = mapOf("scan" to 401, "pointer" to 689, "camera" to 802, "aim" to 401, "places" to 800)
    }
}
