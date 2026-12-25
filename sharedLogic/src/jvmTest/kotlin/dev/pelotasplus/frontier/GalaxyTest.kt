package dev.pelotasplus.frontier

import dev.pelotasplus.frontier.galaxy.Facts
import dev.pelotasplus.frontier.galaxy.GalaxyPages
import dev.pelotasplus.frontier.galaxy.Place
import dev.pelotasplus.frontier.galaxy.PlacedText
import dev.pelotasplus.frontier.galaxy.SOL_SQUARE
import dev.pelotasplus.frontier.galaxy.Square
import dev.pelotasplus.frontier.galaxy.Star
import dev.pelotasplus.frontier.galaxy.StarNumber
import dev.pelotasplus.frontier.numbers.Dice
import dev.pelotasplus.frontier.texts.plain
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject

/** The parts of the game as the tests need them. */
object World {
    val numbers by lazy { dev.pelotasplus.frontier.numbers.Numbers(Original.program) }
    val names by lazy { dev.pelotasplus.frontier.texts.Names(Original.program) }
    val texts by lazy { dev.pelotasplus.frontier.texts.Texts(Original.program, names) }
    val galaxy by lazy { dev.pelotasplus.frontier.galaxy.Galaxy(Original.program, numbers, texts, names) }
}

fun said(case: JsonObject, texts: List<PlacedText>) {
    val want = case.list("texts").map { row -> (row as JsonArray).let { "${it[0].int},${it[1].int} " + plain(it[2].bytes) } }
    assertEquals(want, texts.map { "${it.x},${it.y} " + plain(it.bytes) }, "${case.bits("number").toUInt().toString(16)} ${case.int("code").toString(16)}")
}

class GalaxyTest {
    private val galaxy = World.galaxy
    private fun row(star: Star) = listOf(star.across, star.down, star.deep, star.kind, star.variant, star.mark)
    private fun place(case: JsonObject, name: String) = case.list(name).map { it.bits }.let { (x, y, z) -> Place(x, y, z) }
    private fun words(place: Place) = listOf(place.x, place.y, place.z)

    private fun same(case: JsonObject, facts: Facts) {
        assertEquals(plain(case.getValue("name").bytes), plain(facts.name), "$case")
        val got = listOf(facts.kind, facts.variant, facts.seed, facts.mass, facts.description, facts.story, facts.population) + words(facts.place)
        val want = listOf("kind", "variant", "seed", "mass", "description", "story", "population").map { case.bits(it) } + words(place(case, "place"))
        assertEquals(want, got, "$case")
    }

    @Test fun everySquareTheGameFilled() {
        val cases = Reference.cases("squares")
        for (case in cases) {
            val got = galaxy.stars(Square(case.int("x"), case.int("y"))).map(::row)
            assertEquals(case.list("stars").map { star -> (star as JsonArray).map { it.int } }, got, "$case")
        }
        assertTrue(cases.size >= 297)
    }

    @Test fun everyPickedStar() {
        for (case in Reference.cases("picks")) {
            val facts = assertNotNull(galaxy.facts(StarNumber(case.bits("number"))))
            same(case, facts)
            assertEquals(case.bits("distance"), galaxy.distance(facts.place, place(case, "here")), "$case")
            assertEquals(plain(case.getValue("text").bytes), plain(galaxy.kindText(facts)), "$case")
        }
    }

    @Test fun everyStarNearby() {
        for (case in Reference.cases("nearby")) {
            val dice = Dice(case.bits("a"), case.bits("b"))
            val found = galaxy.near(StarNumber(case.bits("number")), case.int("way"), dice)
            assertEquals(case.getValue("found").takeIf { it != JsonNull }?.bits, found?.bits, "$case")
            assertEquals(case.bits("next_a") to case.bits("next_b"), dice.a to dice.b, "$case")
        }
    }

    @Test fun everyService() {
        for (case in Reference.cases("services")) {
            val facts = galaxy.facts(StarNumber(case.bits("number")))
            assertEquals(case.text("there") == "true", facts != null, "$case")
            if (facts == null) continue
            if (case.int("way") == 2) {
                assertEquals(words(place(case, "place")), words(facts.place), "$case")
                assertEquals(case.bits("distance"), galaxy.distance(facts.place, place(case, "here")), "$case")
            } else {
                val got = listOf(facts.seed, facts.mass, facts.companions, facts.number.bits, facts.population)
                assertEquals(listOf("seed", "mass", "companions", "number", "population").map { case.bits(it) }, got, "$case")
                assertContentEquals(case.getValue("name").bytes, facts.name)
            }
        }
    }

    @Test fun everyGalacticMap() {
        for (case in Reference.cases("maps")) {
            val got = galaxy.picture(case.int("x"), case.int("y"), case.int("zoom"))
            assertContentEquals(case.getValue("colours").bytes, got, "zoom ${case.int("zoom")}")
        }
    }

    @Test fun threeThousandStars() {
        for (case in Reference.cases("stars")) {
            val facts = galaxy.facts(StarNumber(case.bits("number")))
            assertEquals(case.text("there") == "true", facts != null, "$case")
            if (facts != null) same(case, facts)
        }
    }

    @Test fun everyPageOfTheMap() {
        val pages = GalaxyPages(galaxy, World.texts)
        for (case in Reference.cases("pages-galaxy")) {
            val facts = galaxy.facts(StarNumber(case.bits("number")))!!
            said(case, when (case.int("code")) {
                0xF7 -> pages.trade(facts)
                0xF8 -> pages.government(facts)
                else -> pages.overview(facts, case.int("bodies"))
            })
        }
    }

    @Test fun everyExportedStar() {
        val export = Original.export("galaxy")
        val squares = export.list("squares").map { it.obj }
        assertEquals(squares.map { Square(it.int("x"), it.int("y")) }, galaxy.named)
        for (square in squares) {
            val stars = square.list("stars").map { it.obj }
            assertEquals(stars.size, galaxy.count(Square(square.int("x"), square.int("y"))))
            for (star in stars) {
                val facts = galaxy.facts(StarNumber(star.text("number").toUInt(16).toInt()))!!
                val got = listOf(
                    plain(facts.name), facts.kind and 0x7F, facts.kind shr 7, facts.companions, facts.seed.toUInt().toString(16).padStart(8, '0'),
                    facts.mass, facts.population, plain(World.texts.raw(0x8488 + (facts.kind and 0x7F) / 2)),
                ) + words(facts.place)
                val want = listOf(
                    star.text("name"), star.int("kind"), star.int("hand_made"), star.int("companions"), star.text("seed"),
                    star.bits("mass"), star.int("population"), star.text("kind_text"),
                ) + words(place(star, "place"))
                assertEquals(want, got, "$star")
            }
        }
        val labels = export.list("labels").map { it.obj }.map { listOf(it.int("zoom"), it.int("x"), it.int("y"), it.text("text")) }
        assertEquals(labels, galaxy.labels.map { listOf(it.zoom, it.x, it.y, plain(World.texts.expand(it.text))) })
        assertEquals(export.list("middle").map { it.int }, listOf(SOL_SQUARE.x, SOL_SQUARE.y))
        assertContentEquals(export.getValue("density").obj.getValue("cells").bytes, Original.at("el2m19:00a3", 128 * 128))
        assertContentEquals(export.getValue("grain").bytes, Original.at("el2m02:1b92", 0x120))
        assertEquals(export.list("variants").map { it.int }, Original.at("el2m02:1cb2", 32).map { it.toInt() and 0xFF })
        assertEquals(export.list("kinds").map { it.int }, Original.at("el2m02:1cd2", 32).map { it.toInt() and 0xFF })
    }

    @Test fun everyKnownSystem() {
        val export = Original.export("known")
        val rows = export.list("known").map { it.obj }
        fun line(number: Int) = plain(World.texts.expand(number))
        for ((i, both) in rows.zip(galaxy.known).withIndex()) {
            val (row, known) = both
            assertEquals(row.text("number"), known.number.bits.toUInt().toString(16).padStart(8, '0'))
            val want = listOf("people", "population", "b6", "b7", "b8", "b9", "b11", "traffic").map { row.int(it) } + row.list("goods").map { it.int }
            assertEquals(want, listOf(known.people, known.population, known.pirates, known.police, known.trade, known.unused, known.hardship, known.traffic) + known.goods.toList(), "$row")
            assertEquals(
                listOf("people_text", "government", "economy", "allegiance", "description", "story").map { row.text(it) },
                listOf(0x84D8 + known.people, 0x84C9 + known.government, 0x84BA + known.government, 0x84B7 + known.allegiance, known.description, known.story).map(::line),
            )
            assertEquals(row.getValue("name").takeIf { it != JsonNull }?.let { row.text("name") }, (if (i < 7) null else galaxy.facts(known.number))?.let { plain(it.name) })
        }
        assertEquals(listOf(331, 331), listOf(rows.size, galaxy.known.size))
    }

    @Test fun noStarWhereThereIsNone() {
        val sol = StarNumber(0xA925C600.toInt())
        assertEquals(SOL_SQUARE to 0, sol.square to sol.n)
        assertNotNull(galaxy.facts(StarNumber(sol.bits + galaxy.count(SOL_SQUARE) - 1)))
        assertNull(galaxy.facts(StarNumber(sol.bits + galaxy.count(SOL_SQUARE))))
        assertNull(galaxy.facts(StarNumber(0)))
        for (square in listOf(Square(-1, 0), Square(8192, 0), Square(0, -1), Square(0, 8192), Square(0, 0))) assertEquals(0, galaxy.count(square))
    }

    @Test fun findsNames() {
        for (name in listOf("sol", "SOL", " Sol ")) assertEquals(0xA925C600.toInt(), galaxy.find(name)?.bits)
        for (name in listOf("", " ", "nowhere")) assertNull(galaxy.find(name))
    }

    @Test fun nearAnEmptySquareIsNull() = assertNull(galaxy.near(StarNumber(0), 0, Dice()))
}
