package dev.pelotasplus.frontier.screens

import dev.pelotasplus.frontier.data.Bytes
import dev.pelotasplus.frontier.draw.Framebuffer
import dev.pelotasplus.frontier.draw.paint.Canvas
import dev.pelotasplus.frontier.galaxy.Body
import dev.pelotasplus.frontier.galaxy.GalaxyPages
import dev.pelotasplus.frontier.galaxy.Leftovers
import dev.pelotasplus.frontier.galaxy.StarSystem
import dev.pelotasplus.frontier.galaxy.SystemPages
import dev.pelotasplus.frontier.rules.MapWords
import dev.pelotasplus.frontier.rules.PanelWords

/** The pages of the chosen system: its bodies as pictures, and below them what is known of all, of one, of its trade or of its government. */
class SystemPages2D(private val side: MapSide, private val orbits: OrbitMap) : Page {
    private val state = side.state
    private val code = state.program["el2m02"]
    private val ofSystem = GalaxyPages(side.scenery.galaxy, state.texts)
    private val ofBody = SystemPages(state.texts, state.numbers, side.scenery.font)

    /** What the maker of systems left: a body without mass is the end, and behind it stands what is left of the systems before. */
    internal var list = ByteArray(Body.SIZE * ROOM)
    private var page = OVERVIEW
    private var spots = emptyList<Spot>()

    /** The bodies to click. They stay when an unexplored system comes next. */
    internal var places = emptyList<Area>()
        private set

    private val isUnexplored get() = state.goal.population == 0

    override fun open() {
        state.panel.openMap = MapWords.SYSTEM
        if (!isUnexplored) side.jumps.system(list).list.let { it.copyInto(list, 0, 0, minOf(it.size, list.size)) }
        show(OVERVIEW)
    }

    override fun close() {}

    override fun key(code: Int): Boolean {
        when (code) {
            0 -> {}
            GOODS_KEY -> show(GOODS)
            GOVERNMENT_KEY -> show(GOVERNMENT)
            ORBITS_KEY -> if (!isUnexplored) orbits.openThere()
            in FIRST_BODY..LAST_BODY -> show(code - FIRST_BODY)
            Key.OTHER -> show(OVERVIEW)
            else -> return false
        }
        return true
    }

    /** A body by its number, or one of the pages below 0. */
    internal fun show(page: Int) {
        this.page = page
        if (page == OVERVIEW && isUnexplored) return
        spots = Tree().also { it.run(0) }.spots
        places = spots.map { Area.around(it.x, it.y, FIRST_BODY + it.body, it.size) }
    }

    internal fun forget() { places = emptyList() }

    override fun draw(on: Framebuffer, leftovers: Leftovers) {
        on.pixels.fill(BEHIND.toByte(), 0, MapSide.SIZE)
        val star = side.chosen() ?: return
        if (page != OVERVIEW || !isUnexplored) for (spot in spots) side.write.picture(spot.picture, spot.left, spot.top, on, Canvas.HEIGHT)
        val lines = when (page) {
            OVERVIEW -> ofSystem.overview(star, state.maps.majorBodies)
            GOODS -> ofSystem.trade(star)
            GOVERNMENT -> ofSystem.government(star)
            // ORIGINAL BUG: the starports of the last body go on behind the end of the list.
            else -> ofBody.body(StarSystem(list, ByteArray(COUNTS), ROOM, null), page)
        }
        for ((n, line) in lines.withIndex()) {
            val ink = if (page == GOODS && n == 0) PanelWords.HEAD else if (page == OVERVIEW && n > 0) PanelWords.PLAIN else PanelWords.WEAPONS
            side.write.text(line.bytes, line.x, line.y, on, side.ink(ink), hasShadow = true)
        }
    }

    override fun areas() = side.areas + places
    override val colours: ByteArray = side.palettes.screens.getValue("el2m02:1d52")

    private class Spot(val body: Int, val x: Int, val y: Int, val size: Int, val picture: Int, val left: Int, val top: Int)

    /**
     * el2m02:3750: each body is a picture. The planets stand in a row, their moons below them, the moons' own moons in a row again;
     * settlements are left out.
     */
    private inner class Tree {
        val spots = ArrayList<Spot>()
        private val data = Bytes(list)
        private var at = 0
        private var size = 0
        /** Which of the two ways it goes on, all bits or none. */
        private var across = 0
        private var down = 0xFFFF
        private var x = 0x19
        private var y = 1

        private val isOver get() = at >= ROOM || data.i32(Body.SIZE * at) == 0
        private val parent get() = data.s16(Body.SIZE * at + 8)
        private val sort get() = data.u16(Body.SIZE * at + 0x0A)

        private inline fun keeping(what: () -> Unit) {
            val kept = intArrayOf(size, across, down, x, y)
            what()
            size = kept[0]
            across = kept[1]
            down = kept[2]
            x = kept[3]
            y = kept[4]
        }

        private fun put(sort: Int) {
            val wide = code.u16(SIZES + sort)
            val step = size + wide + 3
            x = x + (step and across) and 0xFFFF
            y = y + (step and down) and 0xFFFF
            spots += Spot(at, x, y, wide + 1, code.u16(PICTURES + sort), x - code.u16(LEFT_OF + sort), y - code.u16(TOP_OF + sort))
            size = wide
        }

        private fun turned(level: Int) = keeping {
            val way = across
            across = down
            down = way
            run(level)
        }

        /** One body at each of these [steps] from here, and what goes around it. */
        private fun beside(vararg steps: Int, way: Int = 0) = keeping {
            across = way
            down = 0
            for (n in steps.indices step 2) {
                x = x + steps[n] and 0xFFFF
                y = y + steps[n + 1] and 0xFFFF
                run(0x7F, true)
            }
        }

        fun run(level: Int, isFirst: Boolean = false) {
            var isKnown = isFirst
            while (true) {
                if (isOver) return
                if (!isKnown) {
                    val above = parent
                    if (above < level) return
                    if (sort == Body.SETTLEMENT) {
                        at++
                        continue
                    }
                    if (above > level) {
                        turned(above)
                        continue
                    }
                }
                isKnown = false
                val sort = sort
                put(sort)
                at++
                if (sort != 0) continue
                // Two stars: one above and one below the point between them.
                beside(0, -0x1D, 0, 0x39)
                if (isOver || parent < level) return
                val above = parent
                if (above == level) isKnown = true
                else if (at - 1 > above) turned(above)
                else beside(-0x19, if (at - 1 == above) -0x1D else 0x1C, way = 0xFFFF)
            }
        }
    }

    internal companion object {
        const val OVERVIEW = -1
        const val GOODS = -2
        const val GOVERNMENT = -3
        private const val GOODS_KEY = 0xF7
        private const val GOVERNMENT_KEY = 0xF8
        private const val ORBITS_KEY = 0xFA
        private const val FIRST_BODY = 0x80
        private const val LAST_BODY = 0xBC
        private const val ROOM = 70
        private const val COUNTS = 34
        private const val BEHIND = 0x7F
        private const val SIZES = 0x21FB
        private const val LEFT_OF = 0x2241
        private const val TOP_OF = 0x2287
        private const val PICTURES = 0x22CD
    }
}
