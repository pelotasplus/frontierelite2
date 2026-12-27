package dev.pelotasplus.frontier

import dev.pelotasplus.frontier.draw.Colours
import dev.pelotasplus.frontier.draw.Framebuffer
import dev.pelotasplus.frontier.draw.paint.Canvas
import dev.pelotasplus.frontier.draw.paint.DrawList
import dev.pelotasplus.frontier.draw.paint.Item
import dev.pelotasplus.frontier.draw.paint.Tree
import dev.pelotasplus.frontier.draw.view.Gravestone
import dev.pelotasplus.frontier.draw.view.Opening
import dev.pelotasplus.frontier.draw.view.World as Space
import dev.pelotasplus.frontier.galaxy.Leftovers
import dev.pelotasplus.frontier.screens.DeskPages
import dev.pelotasplus.frontier.screens.Faces
import dev.pelotasplus.frontier.screens.ShipPicture
import dev.pelotasplus.frontier.screens.StatusPages

/** One recorded list, complete, with the colours it got, and the 168 rows before and after it was painted. */
class Listed(val name: String, val list: DrawList, val colours: Colours, val before: ByteArray, val after: ByteArray, val dice: List<Int>) {
    /** The same painted again by the original's painter, but every picture on a surface has only its first colour: then only shapes count. */
    fun plain(): ByteArray {
        for (item in Lists.items(list.root)) if (item is Item.Textured) item.entries.fill(item.entries[0])
        val canvas = Canvas(Passes.art, before.copyOf())
        Passes.painter.paint(list, colours, canvas)
        return canvas.pixels
    }
}

/** Every recording in which something is drawn from a list, with or without forms. */
object Lists {
    /** The sets by name, and how many lists each has. */
    val sets = linkedMapOf(
        "views" to 219, "opening" to 152, "opening-live" to 29, "ending" to 21, "scenes" to 1420, "program" to 231, "planets" to 767, "bands" to 20, "rig" to 8,
        "first" to 41, "points" to 40, "beacons" to 119, "star-maps" to 52, "orbits-views" to 20, "status" to 114, "deskpages" to 4,
    )

    fun of(set: String, hasForms: Boolean = true): Sequence<Listed> = when (set) {
        "views" -> views(hasForms)
        "opening", "opening-live", "ending" -> opening(set, hasForms)
        "orbits-views" -> orbits(hasForms)
        "status", "deskpages" -> pages(set, hasForms)
        else -> Reference.stream(set).map { case ->
            var before = ByteArray(0)
            val ours = Passes.drawn(set, case, hasForms) { before = it }
            Listed(case.name, checkNotNull(ours.list), ours.colours, before, ours.pixels, listOf(ours.dice.a, ours.dice.b))
        }
    }

    /** What one picture of a [world] paints. */
    private fun listed(name: String, world: Space, draw: () -> Unit): List<Listed> {
        val out = ArrayList<Listed>()
        val easel = Recorded.scenery.easel
        easel.seen = { list, colours, before, canvas -> out += Listed(name, list, colours, before, canvas.pixels.copyOf(Canvas.WIDTH * Canvas.HEIGHT), listOf(world.dice.a, world.dice.b)) }
        try {
            draw()
        } finally {
            easel.seen = null
        }
        return out
    }

    private fun views(hasForms: Boolean) = Recorded.cases.asSequence().flatMap { case ->
        val world = Recorded.world(case).also { it.rows = if (hasForms) 200 else null }
        val canvas = Canvas(Passes.art, if (case.has("back")) case.bytes("back") else ByteArray(320 * 168))
        case.ints("edges").copyInto(canvas.edges)
        if (world.state == 0x58) world.outsideAcross += world.step ushr 2
        listed(case.name, world) {
            Recorded.views.paint(world, Recorded.views.build(world, Recorded.leftovers(case, case.cases("frames").map(Passes::frame).iterator())), canvas)
        }
    }

    private fun opening(set: String, hasForms: Boolean): Sequence<Listed> {
        val opening = Opening(Original.program, Recorded.scenery)
        val stone = Gravestone(Recorded.scenery)
        return Reference.stream(set).flatMap { case ->
            val world = Recorded.world(case).also { it.rows = if (hasForms) 200 else null }
            val canvas = Canvas(Passes.art)
            case.ints("edges").copyInto(canvas.edges)
            val left = Leftovers(frames = case.cases("frames").map(Passes::frame).iterator())
            listed(case.name, world) {
                if (set == "ending") {
                    val (kind, frame) = case.name.split('-')
                    stone.paint(world, case.bytes("commander"), 0x3D090 - OpeningTest.FAR.getValue(kind) + 1988 * frame.toInt(), canvas, Framebuffer(), left)
                } else {
                    world.titled = case.int("titled") != 0
                    opening.paint(world, canvas, Framebuffer(), left)
                }
            }
        }
    }

    private fun orbits(hasForms: Boolean) = Reference.stream("orbits-views", "step3").flatMap { case ->
        val ours = Charts(Instruments.of(case).state, case.bytes("spare"))
        ours.state.world.rows = if (hasForms) 200 else null
        val on = Framebuffer(case.bytes("back"))
        listed(case.name, ours.state.world) { ours.orbits.view(on, Leftovers(frames = case.cases("frames").map(Passes::frame).iterator())) }
    }

    private fun pages(set: String, hasForms: Boolean): Sequence<Listed> {
        val faces = Faces(Original.program)
        return Reference.stream(set, "step4").flatMap { case ->
            val sheets = Sheets(case)
            sheets.state.world.rows = if (hasForms) 200 else null
            val ship = ShipPicture(sheets.side)
            listed(case.name, sheets.state.world) {
                if (set == "status") StatusPages(sheets.side, sheets.rules.status, sheets.rules.reach, sheets.rules.machines, ship).also {
                    it.isFresh = !sheets.isGoingOn
                    it.isMessageNewer = sheets.at == "said"
                    it.ships = maxOf(sheets.ships, 1)
                    it.draw(sheets.on, sheets.leftovers)
                } else DeskPages(sheets.side, sheets.rules.desk, faces, ship).also {
                    it.isMessageNewer = sheets.at == "said"
                    it.draw(sheets.on, sheets.leftovers)
                }
            }
        }
    }

    /** All things of a [tree], in the order they are painted, those in groups and branches too. */
    fun items(tree: Tree): List<Item> = ArrayList<Item>().also { all ->
        fun look(item: Item) {
            all += item
            when (item) {
                is Item.Group -> item.items.forEach(::look)
                is Item.Branch -> item.tree.eachFarToNear(::look)
                else -> {}
            }
        }
        tree.eachFarToNear(::look)
    }
}
