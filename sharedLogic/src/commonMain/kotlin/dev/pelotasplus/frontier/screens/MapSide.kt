package dev.pelotasplus.frontier.screens

import dev.pelotasplus.frontier.draw.Framebuffer
import dev.pelotasplus.frontier.draw.Palettes
import dev.pelotasplus.frontier.draw.paint.Canvas
import dev.pelotasplus.frontier.draw.paint.DrawList
import dev.pelotasplus.frontier.draw.view.Scenery
import dev.pelotasplus.frontier.draw.view.World
import dev.pelotasplus.frontier.galaxy.Facts
import dev.pelotasplus.frontier.galaxy.StarNumber
import dev.pelotasplus.frontier.rules.PanelWords
import dev.pelotasplus.frontier.rules.Said
import dev.pelotasplus.frontier.rules.State
import dev.pelotasplus.frontier.rules.desk.Counter
import dev.pelotasplus.frontier.rules.own.Middle
import dev.pelotasplus.frontier.rules.travel.Hyperspace
import dev.pelotasplus.frontier.texts.Argument
import dev.pelotasplus.frontier.texts.Values

/** What all maps share: the panel beside them, and how they put a list of things on the screen. */
class MapSide(
    internal val state: State, internal val scenery: Scenery, internal val write: Writer, internal val panel: Panel, internal val middle: Middle,
    internal val jumps: Hyperspace, internal val turner: PageTurner, private val message: () -> Said?,
) {
    internal val canvas = Canvas(scenery.art)
    internal val palettes = Palettes(state.program)

    /** The buttons and keys of the panel, which every page has. */
    internal val areas = readAreas(state.program["loader_data"], AREAS)
    private val words = state.panel

    /** The last page had a message or the weapons in the middle of the panel. */
    private var isFilled = false

    internal fun ink(n: Int) = words.ink(n).toInt() and 0xFF

    /** The star that is chosen. */
    internal fun chosen(): Facts? = scenery.galaxy.facts(StarNumber(state.goal.star))

    /** The panel with its title and, of the buttons, the one that leads on: another picture on each map. [isBack]: from the pages of a system. */
    internal fun frame(way: Int, on: Framebuffer, isBack: Boolean = false) {
        panel.beside(TITLE, on)
        if (isBack) write.picture(9, 0xF0, 0xBA, on)
        write.picture(way, 0x10, Panel.BUTTONS, on)
    }

    /** What stands in the middle of the panel: the chosen star, where the map [hasStar], a message or the weapons. */
    internal fun middle(hasStar: Boolean, on: Framebuffer) {
        val owner = words.owner
        val isHidden = when (owner) {
            Middle.VIEW -> !state.cockpit.areWeaponsShown
            Middle.MESSAGES -> words.isMessageHidden
            else -> false
        }
        when {
            hasStar && (owner == Middle.MAPS || words.jumpChosen != 0 && isHidden) -> star(on)
            owner == Middle.MAPS -> Unit
            else -> middle(on)
        }
    }

    /** A message, or the weapons. No: the scanner is there. */
    private fun middle(on: Framebuffer): Boolean {
        val said = message()
        when {
            said != null -> panel.message(said, on)
            state.cockpit.areWeaponsShown -> {
                panel.plain(on)
                panel.arms(on)
            }
            else -> return false
        }
        return true
    }

    /** el2m02:3988. */
    private fun star(on: Framebuffer) {
        panel.plain(on)
        val star = chosen() ?: return
        fun put(data: ByteArray, x: Int, y: Int, ink: Int) = write.text(data, x, y, on, ink(ink))
        put(star.name, 0x59, 0xAA, PanelWords.PLAIN)
        put(scenery.galaxy.kindText(star), 0x50, 0xB4, PanelWords.TITLE)
        put(state.texts.expand(0x849E, Values(a = state.goal.away)), 0x97, 0xAA, PanelWords.WEAPONS)
        put(state.texts.expandOrNone(state.goal.description), 0x43, 0xBE, PanelWords.TITLE)
    }

    /** The name of the port we are in, as a text has it. */
    internal fun here(): Argument = state.world.station?.let { state.argument(World.pointerTo(it.slot) + Counter.NAME) } ?: Argument(0, ByteArray(0))

    /** An empty page, with this [air] behind it. */
    internal fun clear(air: Int, on: Framebuffer) {
        on.pixels.fill(BEHIND_ALL.toByte(), 0, SIZE)
        state.world.air = air
        state.world.colours.air = air
    }

    /**
     * The end of a page of the desk, about ourselves or of the files: the middle of the panel, and the needles, which a message covers when it [isNewer]. What
     * stood there before goes away, unless the panel was drawn just now, by a page that [isFresh].
     */
    internal fun finish(isNewer: Boolean, on: Framebuffer, isFresh: Boolean = true) {
        if (isNewer) panel.pass(on)
        val before = isFilled
        isFilled = middle(on)
        if (before && !isFilled && !isFresh) panel.empty(on)
        if (!isNewer) panel.pass(on)
    }

    /** Paints a [list] on the upper part of the screen. */
    internal fun show(list: DrawList, on: Framebuffer) {
        val world = state.world
        if (world.keepsView) on.pixels.copyInto(canvas.pixels, 0, 0, SIZE) else canvas.clear(BEHIND_ALL)
        world.colours.settle()
        scenery.painter.paint(list, world.colours, canvas)
        world.colours.air = list.air ?: world.air
        canvas.pixels.copyInto(on.pixels, 0, 0, SIZE)
    }

    internal companion object {
        const val SIZE = Canvas.WIDTH * Canvas.HEIGHT
        const val BEHIND_ALL = 0x7F
        private const val AREAS = 0x5D7
        /** "Galactic Map", on all of them. */
        private const val TITLE = 0x84B2
    }
}
