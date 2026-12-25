package dev.pelotasplus.frontier

import dev.pelotasplus.frontier.data.Fields
import dev.pelotasplus.frontier.draw.Framebuffer
import dev.pelotasplus.frontier.draw.Palettes
import dev.pelotasplus.frontier.galaxy.FrameLeftovers
import dev.pelotasplus.frontier.galaxy.Leftovers
import dev.pelotasplus.frontier.rules.Said
import dev.pelotasplus.frontier.rules.own.Middle
import dev.pelotasplus.frontier.screens.*
import dev.pelotasplus.frontier.texts.Values
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The pages of the desk and about ourselves over the state of a recording. */
class Sheets(val case: Case) {
    val state = Instruments.of(case).state
    val charts = Charts(state, case.bytes("spare"))
    val side = charts.side
    val rules = charts.rules
    private val frames = (if (case.has("frames")) case.cases("frames") else emptyList()).map(Passes::frame)
    private val left = frames.iterator()
    val leftovers = Leftovers(frames = left, stack = case.bytes("cut"))
    val on = Framebuffer(if (case.has("left")) case.bytes("left") else ByteArray(64_000))
    val at = case.text("at")

    /** The page was there before, and only a part of it is painted again. */
    val isGoingOn = case.has("left")

    /** How often the ship was drawn: twice in the pass that opens a page. */
    val ships = case.list("frames").count { "map" in it.obj }

    /** What is not the same on the screen, in the colours or among the places to click. */
    fun wrong(page: Page?, hasPlaces: Boolean = true): String? {
        difference(case.bytes("pixels"), on.pixels)?.let { return it }
        val theirs = case.bytes("palette")
        val made = state.world.colours.palette(Palettes(Original.program).fixed).rgb
        page?.colours?.copyInto(made, 384)
        val seen = on.pixels.map { it.toInt() and 0xFF }.toSet()
        seen.firstOrNull { n -> (0..2).any { made[3 * n + it] != theirs[3 * n + it] } }?.let { return "colour ${it.toString(16)}" }
        if (left.hasNext()) return "not every frame was made"
        if (page == null || !hasPlaces || !case.has("areas")) return null
        val areas = page.areas().map { listOf(it.left, it.top, it.right, it.bottom, it.code) }
        val wanted = case.list("areas").map { it.numbers().toList() }
        return if (areas == wanted) null else "places to click: $areas, not $wanted"
    }

    companion object {
        fun check(set: String, size: Int, one: (Sheets) -> String?) {
            var count = 0
            val wrong = Reference.stream(set, "step4").mapNotNull { case ->
                count++
                val said = try { one(Sheets(case)) } catch (e: Exception) { e.stackTraceToString().lines().take(7).joinToString(" ") }
                said?.let { "${case.name} (${case.text("at")}): $it" }
            }.toList()
            assertTrue(wrong.isEmpty(), "$set: ${wrong.size} of $count differ\n" + wrong.take(10).joinToString("\n"))
            assertEquals(size, count)
        }
    }
}

/** A message as it lies in the memory, with its values and who says it. */
internal fun Charts.whole(said: Said): Said {
    val data = Fields(state.world.data)
    val longs = data.longs(0x4B13, 3)
    val who = data.longs(0x4B23, 2)
    val kind by data.s16(0x4B1F)
    val name = who[0].let { (it and 0xFFFF.inv()) or (it + 0xF6 and 0xFFFF) }
    return Said(
        said.text, kind < 0, Values(longs[0], longs[1], longs[2], state.argument(who[0]), state.argument(who[1])),
        if (kind < 0) null else state.argument(name).text ?: ByteArray(0), kind = kind,
    )
}

internal val Charts.isMessageShown get() = state.panel.owner == Middle.MESSAGES
