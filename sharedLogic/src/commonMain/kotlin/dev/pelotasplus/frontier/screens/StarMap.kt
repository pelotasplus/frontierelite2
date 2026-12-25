package dev.pelotasplus.frontier.screens

import dev.pelotasplus.frontier.data.Bytes
import dev.pelotasplus.frontier.draw.Framebuffer
import dev.pelotasplus.frontier.draw.model.ModelTable
import dev.pelotasplus.frontier.draw.model.Shape
import dev.pelotasplus.frontier.draw.model.ShapePoint
import dev.pelotasplus.frontier.draw.model.Sight
import dev.pelotasplus.frontier.draw.paint.DrawList
import dev.pelotasplus.frontier.galaxy.Leftovers
import dev.pelotasplus.frontier.galaxy.SOL_SQUARE
import dev.pelotasplus.frontier.galaxy.Square
import dev.pelotasplus.frontier.galaxy.StarNumber
import dev.pelotasplus.frontier.numbers.s16
import dev.pelotasplus.frontier.rules.Cockpit
import dev.pelotasplus.frontier.rules.MapWords
import dev.pelotasplus.frontier.rules.PanelWords
import dev.pelotasplus.frontier.rules.own.Middle
import dev.pelotasplus.frontier.texts.Values
import kotlin.math.abs

/** The stars around us (el2m02). The galactic map and the pages of a system are other faces of the same screen. */
class StarMap(private val side: MapSide, private val galaxyMap: GalaxyMap, private val pages: SystemPages2D, private val orbits: OrbitMap) : Page {
    private val state = side.state
    private val maps = state.maps
    private val panel = state.panel
    private val goal = state.goal
    private val here = state.here
    private val cockpit = state.cockpit
    private val galaxy = side.scenery.galaxy

    /** After a visit to a system its button is still under the new one, and its bodies can still be clicked; the star map does not take their keys. */
    internal var isBack = false

    init {
        side.turner.whenClosed(Middle.MAPS, ::close)
    }

    /** el2m02:2758. On an open map it asks for the map of the orbits instead. */
    override fun open() {
        if (panel.openMap != 0) return orbits.openHere()
        side.turner.to(Middle.MAPS)
        panel.jumpChosen = 0
        panel.toChoose = 0xFF
        cockpit.pointer = IntArray(2)
        state.world.air = AIR
        panel.openMap = MapWords.STARS
        isBack = false
        pages.forget()
    }

    /** el2m02:3c14. */
    override fun close() {
        panel.openMap = 0
        side.middle.ask(false, Middle.MAPS)
    }

    // ------------------------------------------------------------------ keys

    override fun key(code: Int): Boolean {
        var key = code
        when (panel.openMap) {
            MapWords.SYSTEM -> {
                if (key != PAGES) return pages.key(key)
                maps.isChoosing = 0
                panel.openMap = MapWords.STARS
                isBack = true
                key = 0
            }
            MapWords.GALAXY -> {
                if (galaxyMap.key(key)) return true
                panel.openMap = MapWords.STARS
                maps.isChoosing = 0
                if (key == TO_GALAXY) key = 0
            }
        }
        val step = moved()
        var isTaken = true
        when {
            key != 0 && maps.isChoosing != 0 -> {
                maps.shown = maps.shown xor (SWITCHES.firstOrNull { it.key == key }?.bit ?: 0)
                maps.isChoosing = 0
            }
            key == TO_GALAXY -> {
                galaxyMap.open()
                return true
            }
            key == 'c'.code -> home()
            key == PAGES && panel.jumpChosen != 0 -> {
                pages.open()
                return true
            }
            key == NEARER -> maps.away -= step
            key == FARTHER -> maps.away += step
            key == SWITCH -> maps.isChoosing = 1
            key != 0 -> isTaken = false
        }
        maps.shown = maps.shown or MARKS
        if (panel.toChoose != 0) {
            panel.toChoose = 0
            pick()
        }
        return isTaken
    }

    private fun home() {
        goal.x = here.x
        goal.y = here.y
        goal.z = here.z
        maps.x = here.x
        maps.y = here.y
        cockpit.pointer = IntArray(2)
        maps.away = USUAL
        panel.toChoose = 0xFF
    }

    /** el2m02:29d3: the cursor keys, but with Alt held they move the pointer. Shift makes all steps large, also that of the distance, the answer. */
    private fun moved(): Int {
        val isLarge = SHIFTS.any(cockpit::isHeld)
        val step = if (isLarge) 0xE000 else 0x800
        if (!cockpit.isHeld(Cockpit.ALT)) {
            fun both(more: Set<Int>, less: Set<Int>): Int {
                val one = more.any(cockpit::isHeld)
                val other = less.any(cockpit::isHeld)
                if (one || other) panel.toChoose = 1
                return (if (one) step else 0) - (if (other) step else 0)
            }
            maps.x += both(Keyboard.RIGHT, Keyboard.LEFT)
            maps.y += both(Keyboard.UP, Keyboard.DOWN)
        }
        return if (isLarge) 0x1F40 else 0xFA0
    }

    /**
     * el2m02:2cc0: the star of the middle's own square that is nearest to the middle, by the sum of both ways in 1/128 of a square.
     * ORIGINAL BUG: the stars of the squares beside it are not asked.
     */
    private fun pick() {
        val square = square()
        val across = middleOf(maps.x)
        val down = middleOf(maps.y)
        var best = LIMIT
        var found = -1
        for ((n, star) in galaxy.stars(square).withIndex()) {
            val away = gap(star.down, down) + gap(star.across, across) and 0xFF
            if (away < best) {
                best = away
                found = n
            }
        }
        val star = if (found < 0) null else galaxy.facts(StarNumber(square, found))
        if (star == null) {
            if (panel.jumpChosen != 0) {
                side.middle.ask(false, Middle.MAPS)
                maps.isChoosing = 0
                panel.jumpChosen = 0
            }
            return
        }
        val known = panel.jumpChosen
        panel.jumpChosen = known or 0x80
        if (known and 0x80 != 0 && star.place.x == goal.x && star.place.y == goal.y && star.place.z == goal.z) return
        side.jumps.choose(star)
        side.middle.ask(true, Middle.MAPS)
        maps.isChoosing = 0
    }

    private fun square() = Square(maps.x ushr 16, maps.y ushr 16)

    /** Where in its square the middle is, from -64 to 63. */
    private fun middleOf(place: Int) = ((place shr 8 and 0xFF) - 0x80).toByte().toInt() shr 1

    /** The size of a difference of two signed bytes, in one byte. */
    private fun gap(a: Int, b: Int) = abs((a - b).toByte().toInt()) and 0xFF

    // --------------------------------------------------------------- drawing

    override fun draw(on: Framebuffer, leftovers: Leftovers) {
        side.frame(0x0B, on, isBack && panel.openMap == MapWords.STARS)
        side.middle(true, on)
        buttons(on)
        side.panel.pass(on)
        when (panel.openMap) {
            MapWords.STARS -> {
                side.show(Drawing(leftovers).all(), on)
                words(on)
            }
            MapWords.GALAXY -> flat(galaxyMap, on)
            else -> flat(pages, on)
        }
    }

    private fun flat(page: Page, on: Framebuffer) {
        state.world.colours.air = state.world.air
        page.draw(on)
    }

    private fun buttons(on: Framebuffer) {
        val isSystem = panel.openMap == MapWords.SYSTEM
        side.write.picture(if (panel.openMap == MapWords.GALAXY) 2 else 1, 0x100, Panel.BUTTONS, on)
        if (panel.jumpChosen != 0 || isSystem) side.write.picture(if (isSystem) 9 else 8, 0xF0, 0xBA, on)
        if (maps.isChoosing == 0) return
        side.write.picture(3, 0x100, Panel.BUTTONS, on)
        for (one in SWITCHES) if (maps.shown and one.bit == 0) side.write.picture(one.picture, one.x, Panel.BUTTONS, on)
    }

    private fun words(on: Framebuffer) {
        val at = square()
        side.write.text(0x84AE, Values(s16(at.x - SOL_SQUARE.x), s16(at.y - SOL_SQUARE.y)), 6, 0x9D, on, side.ink(PanelWords.HEAD))
        val needs = goal.needs
        val (text, tonnes) = when {
            needs == 0 -> return
            needs < 0x8000 -> 0x84AF to needs
            needs and 0x4000 != 0 -> 0x84B1 to (needs and 0x3FFF)
            else -> 0x84B0 to (needs and 0x7FFF)
        }
        side.write.text(text, Values(tonnes), 6, 0x93, on)
    }

    override fun areas(): List<Area> = if (panel.openMap == MapWords.SYSTEM || panel.openMap == MapWords.STARS && isBack) side.areas + pages.places else side.areas

    override val colours: ByteArray? get() = when (panel.openMap) {
        MapWords.STARS -> null
        MapWords.GALAXY -> galaxyMap.colours
        else -> pages.colours
    }

    /** One picture: a grid, nine squares of stars, and a mark at our place and one at the chosen star. */
    private inner class Drawing(private val leftovers: Leftovers) {
        private val world = state.world
        private val list = DrawList(world.listTop)
        private val record = Record()
        private val sight = Sight(IntArray(9), world.light, world.shades)
        private val axes = cockpit.pointer.let { (up, across) -> state.numbers.spun(across shl 7 and 0xFFFF, up shl 7 and 0xFFFF) }.let { m -> IntArray(9) { m[ORDER[it]] } }

        /** Slot 02f8, for a place across, up and deep. */
        private fun turned(across: Int, up: Int, deep: Int) = IntArray(3) { k -> deep * axes[k] + up * axes[3 + k] + across * axes[6 + k] shl 1 }

        fun all(): DrawList {
            for (k in 0..8) record.put16(2 * k, axes[k])
            record.put16(0x74, maps.shown and MARKS.inv())
            fun corner(place: Int) = -(s16(place + 0x8000) shr 1)
            val start = turned(corner(maps.x), corner(maps.y), 0).shifted(15)
            val right = turned(0x4000, 0, 0).shifted(14)
            val up = turned(0, 0x4000, 0).shifted(14)
            if (maps.shown and 1 != 0) draw(GRID, 8, start)
            val at = square()
            for (n in AROUND.indices step 2) {
                val i = AROUND[n]
                val j = AROUND[n + 1]
                stars(Square(at.x + i and 0xFFFF, at.y + j and 0xFFFF), IntArray(3) { start[it] + i * right[it] + j * up[it] })
            }
            val reach = side.jumps.reachShown.let { if (it >= 0xC80) 0xFFFF else 0x14 * it and 0xFFFF }
            spot(0x18, here.x, here.y, here.z, reach)
            if (panel.jumpChosen != 0) spot(0x16, goal.x, goal.y, goal.z, reach)
            return list
        }

        private fun IntArray.shifted(by: Int) = IntArray(3) { this[it] shr by }

        private fun draw(room: Int, model: Int, where: IntArray, points: List<ShapePoint>? = null) {
            record.put16(0x5A, model)
            record.put32(0x14, where[0])
            record.put32(0x18, where[1])
            record.put32(0x1C, where[2] + maps.away)
            list.stack = room - SCRATCH
            side.scenery.models.putReady(list, world.colours, side.scenery.shapes[ModelTable.SMALL, model], Bytes(record.bytes), sight, world.dice, world.day,
                world.detail, leftovers, points)
        }

        /** el2m02:3c2f. */
        private fun stars(square: Square, where: IntArray) {
            val stars = galaxy.stars(square)
            val isListed = galaxy.isListed(square)
            record.put16(0x76, square.x)
            record.put16(0x78, square.y)
            record.put16(0x7A, if (stars.isEmpty()) 0 else stars.size + 1)
            if (stars.isNotEmpty()) {
                record.put16(POINTS, 0x0900)
                record.put16(POINTS + 2, 0)
                for ((n, star) in stars.withIndex()) {
                    record.put16(0x7C + 2 * n, star.variant or (star.kind shl 8))
                    record.put16(POINTS + 4 + 4 * n, star.deep and 0xFF or (star.mark shl 8))
                    record.put16(POINTS + 6 + 4 * n, star.across and 0xFF or (star.down shl 8))
                }
                val from = Bytes(record.bytes)
                draw(if (isListed) NAMED else RANDOM, 4, where, List(stars.size + 1) { Shape.point(from, POINTS + 4 * it) })
            }
            if (isListed) galaxy.landmark(square).let { if (it != 0) draw(RANDOM, it, where) }
        }

        /** el2m02:3a23. */
        private fun spot(model: Int, x: Int, y: Int, z: Int, reach: Int) {
            val across = x - maps.x
            val up = y - maps.y
            if (across shr 16 !in -2..1 || up shr 16 !in -2..1) return
            record.put16(0x74, maps.shown)
            record.put16(0x7A, reach)
            draw(SPOT, model, turned(s16(across shr 2), s16(up shr 2), s16(z shr 2)).shifted(14))
        }
    }

    /** What the models of the map read: DS-sized numbers in 1fah bytes. */
    private class Record {
        val bytes = ByteArray(0x1FA)
        fun put16(at: Int, value: Int) {
            bytes[at] = value.toByte()
            bytes[at + 1] = (value shr 8).toByte()
        }

        fun put32(at: Int, value: Int) {
            put16(at, value)
            put16(at + 2, value shr 16)
        }
    }

    private class Switch(val key: Int, val bit: Int, val picture: Int, val x: Int)

    internal companion object {
        const val PAGES = 0xF6
        const val NEARER = 0xF7
        const val FARTHER = 0xF8
        const val SWITCH = 0xF9
        const val TO_GALAXY = 0xFA
        private const val AIR = 0x030313
        private const val USUAL = 0x222E0
        private const val LIMIT = 0x20
        /** Always set in what is shown; the models of our place and of the goal see it. */
        private const val MARKS = 0x80
        private val SHIFTS = setOf(0x2A, 0x36)
        private val SWITCHES = listOf(Switch(0xF7, 0x20, 4, 0x100), Switch(0xF8, 1, 5, 0x110), Switch(0xF9, 8, 6, 0x120), Switch(0xFA, 0x40, 7, 0x130))
        private val ORDER = intArrayOf(7, 1, 4, 6, 0, 3, 8, 2, 5)
        private val AROUND = intArrayOf(0, 0, 1, 0, 1, 1, 0, 1, -1, 1, -1, 0, -1, -1, 0, -1, 1, -1)
        private const val POINTS = 0xFA
        private const val GRID = 0xF7D8
        private const val NAMED = 0xF7D4
        private const val RANDOM = 0xF7D6
        private const val SPOT = 0xF7FA
        private const val SCRATCH = 0xC0
    }
}
