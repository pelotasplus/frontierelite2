package dev.pelotasplus.frontier

import dev.pelotasplus.frontier.draw.Colours
import dev.pelotasplus.frontier.draw.paint.Canvas
import dev.pelotasplus.frontier.draw.view.Ray
import dev.pelotasplus.frontier.draw.view.World
import dev.pelotasplus.frontier.galaxy.FrameLeftovers
import dev.pelotasplus.frontier.galaxy.Leftovers
import dev.pelotasplus.frontier.galaxy.SpaceObject
import dev.pelotasplus.frontier.numbers.Dice
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

object Recorded {
    val scenery get() = Passes.scenery
    val views get() = scenery.views
    val cases by lazy { Reference.stream("views").toList() }

    fun world(case: Case): World {
        val things = Array(115) { SpaceObject(ByteArray(SpaceObject.SIZE), it, 0) }
        if (case.has("things")) for (thing in case.list("things")) {
            val (slot, flags, record) = thing.list
            things[slot.int] = SpaceObject(record.bytes, slot.int, flags.int)
        }
        val (a, b) = case.ints("dice")
        return World(things, Colours().also { it.load(case.bytes("colours")) }, Dice(a, b)).apply {
            state = case.int("state")
            look = case.int("way")
            ship = case.int("ship")
            clock = case.int("clock")
            day = case.int("day")
            stamp = case.int("stamp")
            detail = case.ints("detail")
            haze = case.int("haze")
            light = case.ints("light")
            lightInside = case.ints("lightInside")
            fixedLight = case.ints("fixedLight")
            lightDue = case.int("lightDue")
            shades = case.ints("shades")
            listTop = case.int("top")
            outsideAcross = case.ints("look")[0]
            outsideUp = case.ints("look")[1]
            outsideDistance = case.int("distance")
            outsideTurns = case.int("turned") != 0
            turretAcross = case.int("turretAcross")
            turretUp = case.int("turretUp")
            stageLeft = case.int("stageLeft")
            step = case.int("step")
            stepGone = case.int("stepGone")
            jumpWhole = case.int("jumpWhole")
            sky = case.int("sky") != 0
            target = case.int("target")
            keepsView = case.int("keep") and 1 == 0
            pad = case.int("pad")
            air = case.ints("air").let { (r, g, b) -> (r shl 16) or (g shl 8) or b }
            if (case.has("station")) station = this.things[case.int("station")]
        }
    }

    fun leftovers(case: Case, frames: Iterator<FrameLeftovers>) = Leftovers(frames = frames, stack = case.bytes("cut"))

    class Drawn(val world: World, val pixels: ByteArray, val listTop: Int)

    fun drawn(case: Case, leftovers: Leftovers): Drawn {
        val world = world(case)
        val canvas = Canvas(Passes.art, if (case.has("back")) case.bytes("back") else ByteArray(320 * 168))
        case.ints("edges").copyInto(canvas.edges)
        // At the end the camera goes round, which is a rule of the game and no longer of the view.
        if (world.state == 0x58) world.outsideAcross += world.step ushr 2
        val list = views.build(world, leftovers)
        views.paint(world, list, canvas)
        return Drawn(world, canvas.pixels, list.top)
    }

    fun wrong(case: Case, ours: Drawn): String? {
        if (case.has("end") && ours.listTop != case.int("end")) return "the list ends at ${ours.listTop}, not ${case.int("end")}"
        return Passes.wrong(case, Passes.Drawn(ours.pixels, ours.world.colours, ours.world.dice))
    }
}

class ViewsTest {
    @Test fun everyView() {
        val wrong = Recorded.cases.mapNotNull { case ->
            val frames = case.cases("frames").map(Passes::frame).iterator()
            val said = Recorded.wrong(case, Recorded.drawn(case, Recorded.leftovers(case, frames))) ?: if (frames.hasNext()) "not every frame was made" else null
            said?.let { "${case.name} (state ${case.int("state").toString(16)}): $it" }
        }
        assertEquals(219, Recorded.cases.size)
        assertTrue(wrong.isEmpty(), "${wrong.size} views differ\n" + wrong.take(8).joinToString("\n"))
    }

    /** The app has nothing of what lay in the memory. Only model 1ACh, a sign on a ship, is seen to need it. */
    @Test fun viewsWithoutLeftovers() {
        val wrong = Recorded.cases.mapNotNull { case ->
            val ours = Recorded.drawn(case, Leftovers.NONE)
            val theirs = case.bytes("pixels")
            theirs.indices.count { theirs[it] != ours.pixels[it] }.takeIf { it > 0 }?.let { case.name to it }
        }
        assertEquals(3, wrong.size, "$wrong")
        assertEquals(955, wrong.maxOf { it.second })
    }

    @Test fun everyRay() {
        val worlds = Recorded.cases.associate { it.name to Recorded.world(it) }
        val wrong = ArrayList<String>()
        var hits = 0
        for ((n, case) in Reference.stream("rays").withIndex()) {
            val world = worlds.getValue(case.text("view"))
            world.lastSide = case.ints("last")
            val hit = Ray(world, Passes.numbers, Passes.shapes)
                .cast(world.things[case.int("slot")], case.ints("way"), case.text("reach").toULong(), case.int("leave"), case.int("wants"), case.ints("start"))
            val ours = hit?.let { listOf(it.distance.toString(), it.slot, it.short, it.exponent, it.mark, it.before, it.place?.toList(), it.outerPlace?.toList(), it.normal?.toList(), it.outerNormal?.toList()) }
            val theirs = if (!case.has("hit")) null else Case(case.json.getValue("hit").obj).let { h ->
                fun longs(key: String) = if (h.has(key)) h.longs(key).toList() else null
                fun ints(key: String) = if (h.has(key)) h.ints(key).toList() else null
                hits++
                listOf(h.text("distance"), h.int("slot"), h.int("short"), h.int("exponent"), h.ints("codes")[0], h.ints("codes")[1], longs("place"), longs("outer"), ints("normal"), ints("outer_normal"))
            }
            if (ours != theirs) wrong += "$n in ${case.text("view")}, wants ${case.int("wants")}: $ours, not $theirs"
        }
        assertTrue(hits > 700, "$hits hits")
        assertTrue(wrong.isEmpty(), "${wrong.size} rays differ\n" + wrong.take(8).joinToString("\n"))
    }

    @Test fun anEmptySpace() {
        val world = World(Array(115) { SpaceObject(ByteArray(SpaceObject.SIZE), it, 0) }, Colours(), Dice())
        val ship = Recorded.cases.first().let { Recorded.world(it) }.self
        world.things[5] = SpaceObject(ship.bytes.copyOf(), 5, 8).also { it.put8(0x44, 0); it.put8(0x45, 0) }
        world.ship = 5
        world.sky = true
        for (look in 0..4) {
            world.look = look
            world.stamp++
            val canvas = Canvas(Passes.art)
            Recorded.views.paint(world, Recorded.views.build(world), canvas)
            assertTrue(canvas.pixels.any { it != 0x7F.toByte() }, "look $look")
        }
    }
}
