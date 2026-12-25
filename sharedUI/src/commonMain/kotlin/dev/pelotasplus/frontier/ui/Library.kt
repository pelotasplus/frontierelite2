package dev.pelotasplus.frontier.ui

import dev.pelotasplus.frontier.data.Program
import dev.pelotasplus.frontier.draw.Framebuffer
import dev.pelotasplus.frontier.draw.Palettes
import dev.pelotasplus.frontier.draw.Picture
import dev.pelotasplus.frontier.draw.readPictures
import dev.pelotasplus.frontier.galaxy.Facts
import dev.pelotasplus.frontier.galaxy.Galaxy
import dev.pelotasplus.frontier.galaxy.GalaxyPages
import dev.pelotasplus.frontier.galaxy.PlacedText
import dev.pelotasplus.frontier.galaxy.SOL_SQUARE
import dev.pelotasplus.frontier.galaxy.StarNumber
import dev.pelotasplus.frontier.galaxy.StarSystem
import dev.pelotasplus.frontier.galaxy.SystemBuilder
import dev.pelotasplus.frontier.galaxy.SystemPages
import dev.pelotasplus.frontier.galaxy.Systems
import dev.pelotasplus.frontier.numbers.Numbers
import dev.pelotasplus.frontier.texts.BadText
import dev.pelotasplus.frontier.texts.Font
import dev.pelotasplus.frontier.texts.Names
import dev.pelotasplus.frontier.texts.Texts
import dev.pelotasplus.frontier.texts.plain
import dev.pelotasplus.frontier.texts.readable

/** One body in the list of a system. */
class BodyRow(val name: String, val depth: Int, val kind: String, val facts: List<String>)

/** A system as the page shows it: what the star map tells, line by line, and its bodies. */
class SystemRows(val about: List<String>, val bodies: List<BodyRow>)

/** What the pages show, made from the player's files. */
class Library(program: Program) {
    private val numbers = Numbers(program)
    private val names = Names(program)
    private val font = Font(program)
    private val palettes = Palettes(program)
    val texts = Texts(program, names)
    val galaxy = Galaxy(program, numbers, texts, names)
    private val systems = Systems(galaxy, SystemBuilder(program, numbers, names))
    private val bodyPages = SystemPages(texts, numbers, font)
    private val galaxyPages = GalaxyPages(galaxy, texts)
    val pictures: List<Picture> = readPictures(program.pictures)

    /** The colours texts are drawn in. */
    val textColours: IntArray = palettes.forPicture(0).argb()
    private val sol = galaxy.facts(StarNumber(SOL_SQUARE, 0))!!.place

    fun paletteOf(picture: Picture): String = palettes.nameForPicture(picture.number)

    fun argb(picture: Picture): IntArray {
        val colours = palettes.forPicture(picture.number).argb()
        return IntArray(picture.pixels.size) { i ->
            val colour = picture.pixels[i].toInt() and 0xFF
            if (colour == 0 && picture.seeThrough) 0 else colours[colour]
        }
    }

    /** A text with its gaps filled, or with its codes spelled out where the game would fill them. */
    private fun whole(number: Int): ByteArray = try {
        texts.expand(number)
    } catch (_: BadText) {
        plain(texts.raw(number)).encodeToByteArray()
    }

    /** For the list. */
    fun line(number: Int): String = readable(whole(number)).replace('\n', ' ').trim()

    /** A text in the game's own letters. */
    fun drawText(number: Int): Framebuffer = Framebuffer().apply { text(texts.wrap(whole(number), 300), 10, 10, 0x0F, INKS, font) }

    fun name(number: StarNumber): String = readable(galaxy.facts(number)!!.name)

    fun kind(number: StarNumber): String = readable(galaxy.kindText(galaxy.facts(number)!!))

    fun lightYears(number: StarNumber): String {
        val hundredths = galaxy.distance(galaxy.facts(number)!!.place, sol)
        return "${hundredths / 100}.${(hundredths % 100).toString().padStart(2, '0')}"
    }

    fun system(number: StarNumber): SystemRows {
        val system = systems.at(number)!!
        return SystemRows(about(galaxy.facts(number)!!, system), bodies(system))
    }

    private fun about(facts: Facts, system: StarSystem): List<String> {
        val told = if (facts.population == 0) emptyList() else asLines(galaxyPages.government(facts))
        return listOf(readable(texts.expand(facts.description))) + told + asLines(galaxyPages.overview(facts, system.majorBodies))
    }

    private fun bodies(system: StarSystem): List<BodyRow> {
        val depths = IntArray(system.bodies.size)
        return system.bodies.mapIndexed { i, body ->
            depths[i] = if (body.parent == 0) 0 else depths[body.parent - 1] + 1
            val page = bodyPages.body(system, i)
            // The last three are the name, a colon and the kind.
            BodyRow(readable(body.name), depths[i], readable(page.last().bytes), asLines(page.dropLast(3)))
        }
    }

    private companion object {
        /** Each screen of the game chooses its inks anew; these are what its pages mostly use. */
        val INKS = ByteArray(32) { if (it in 1..4) (0x20 + it).toByte() else if (it >= 16) it.toByte() else 0x22 }
    }
}

/** Texts placed on a screen as lines from top to bottom, with a space where the screen has a gap. */
fun asLines(placed: List<PlacedText>): List<String> {
    val rows = HashMap<Int, MutableList<Pair<Int, StringBuilder>>>()
    for (text in placed) {
        var y = text.y
        var piece: StringBuilder? = null
        fun start(x: Int) = StringBuilder().also { rows.getOrPut(y) { ArrayList() }.add(x to it) }
        var i = 0
        fun byte() = if (i < text.bytes.size) text.bytes[i++].toInt() and 0xFF else 0
        while (i < text.bytes.size) when (val code = byte()) {
            0x0D -> {
                y += 10
                piece = null
            }
            0x1E -> piece = start(2 * byte())
            0x1F -> {
                val x = 2 * byte()
                y = byte()
                piece = start(x)
            }
            1 -> byte()
            else -> (piece ?: start(text.x).also { piece = it }).append(readable(code))
        }
    }
    return rows.keys.sorted().map { y -> rows.getValue(y).sortedBy { it.first }.joinToString(" ") { it.second.trim() } }.filter { it.isNotEmpty() }
}
