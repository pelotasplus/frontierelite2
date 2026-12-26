package dev.pelotasplus.frontier.screens

import dev.pelotasplus.frontier.draw.Framebuffer
import dev.pelotasplus.frontier.draw.view.World
import dev.pelotasplus.frontier.galaxy.Leftovers
import dev.pelotasplus.frontier.galaxy.SpaceObject
import dev.pelotasplus.frontier.numbers.s16
import dev.pelotasplus.frontier.rules.DeskWords
import dev.pelotasplus.frontier.rules.desk.Counter
import dev.pelotasplus.frontier.rules.desk.Desk
import dev.pelotasplus.frontier.rules.desk.Row
import dev.pelotasplus.frontier.rules.trade.Yard
import dev.pelotasplus.frontier.texts.Argument
import dev.pelotasplus.frontier.texts.Values

/** The desk of a port on the screen (el2m12:0932 to 09e8, 4552): its rows, who sits there, and the ship that is for sale. */
class DeskPages(private val side: MapSide, private val desk: Desk, private val faces: Faces, private val ship: ShipPicture) : Page {
    private val state = side.state
    private val words = state.desk
    private val write = side.write
    private val code = state.program["el2m12"]
    private val drives = state.program["el2m16"]

    /** A message is younger than the needles, and covers their ends. */
    internal var isMessageNewer = false

    override fun open() = desk.open()
    override fun close() = desk.close()
    override fun key(code: Int) = desk.key(code)

    override val colours: ByteArray? get() = if (words.page == Desk.A_SHIP) null else faces.colours(words.face, words.faceKind)

    override fun draw(on: Framebuffer, leftovers: Leftovers) {
        side.panel.beside(TITLE, on)
        val page = words.page
        side.clear(if (page == Desk.A_SHIP) AIR_OF_A_SHIP else AIR, on)
        HEADS[page]?.let { write.text(it, Values(), 0x78, 2, on, HEAD_INK) }
        rows(page, on)
        money(on)
        if (code.u16(BACK + page) != 0) {
            write.picture(BUTTON, 0xC8, LAST_LINE, on)
            write.text(GO_BACK, Values(), 0xD2, LAST_LINE, on, ROW_INK)
        }
        if (page == Desk.A_SHIP) {
            numbers(on)
            forSale(on, leftovers)
        } else faces.at(side, on)
        side.finish(isMessageNewer, on)
    }

    // ------------------------------------------------------------------ rows

    private fun rows(page: Int, on: Framebuffer) {
        for ((n, ink) in intArrayOf(TITLE_INK, ROW_INK, HEAD_INK).withIndex()) state.panel.setTextInk(FIRST_INK + n, ink.toByte())
        write.text(words.title, Values(d = state.argument(words.face), e = side.here()), 4, 6, on, ROW_INK, width = 0x79)
        val most = code.u16(LAST_ROW + page) + 1
        var y = 0x0F
        for (n in words.first..<words.first + most) {
            row(page, desk.rows.at(n) ?: break, y, on)
            y += code.u16(STEP + page)
        }
        if (words.many > most) more(page, on)
    }

    private fun row(page: Int, row: Row, y: Int, on: Framebuffer) {
        write.picture(BUTTON, BUTTONS, y - 1, on)
        if (page in Desk.MARKET..Desk.A_SHIP) write.picture(BUTTON, SECOND_BUTTONS, y - 1, on)
        // ORIGINAL BUG: 18 parts have a name and a price for their repair. For the others what follows is taken, and may be no text at all; only then
        // the name is left out here.
        fun values(b: Int) = Values(row.a, b, row.c, state.argument(row.who), Argument(row.d shr 16), starY = row.d)
        val isNamed = row.text != Yard.PART || row.a < Yard.NAMED_PARTS || state.texts.isWhole(row.text, values(row.b))
        line(row.text, values(if (isNamed) row.b else NOTHING), code.u16(COLUMN + page), y, on)
    }

    /** el2m12:09e8. Buttons to turn the page, those of the two that lead anywhere. */
    private fun more(page: Int, on: Framebuffer) {
        if (s16(words.first + code.u16(ROWS_SEEN + page)) < words.many) write.picture(DOWN, BUTTONS, LAST_LINE - 1, on)
        if (words.first != 0) write.picture(UP, SECOND_BUTTONS, LAST_LINE - 1, on)
        line(MORE, Values(), code.u16(COLUMN - 2), LAST_LINE, on)
    }

    private fun line(text: Int, values: Values, x: Int, y: Int, on: Framebuffer) = write.text(text, values, x, y, on, ROW_INK, width = 0xB1)

    /** el2m12:4948. */
    private fun money(on: Framebuffer) {
        val hold = state.hold
        val values = Values(
            state.career.money, hold.room - hold.used and 0xFFFF, hold.freeCabins - hold.passengers and 0xFFFF, Argument(hold.used), Argument(hold.passengers),
        )
        write.text(MONEY, values, 1, 0x8A, on, HEAD_INK)
    }

    // ------------------------------------------------------------ a ship for sale

    /** el2m16:02a2: how far each of seven drives would take it; what is below 300 is nothing. */
    private fun ranges(model: Int) = IntArray(7) { n ->
        val at = DRIVES + 8 * (n + 2)
        val far = if (drives.u16(at + 4) < state.flightWord(model, ROOM)) (drives.i32(at).toUInt() / state.mass(model).toUInt()).toInt() else 0
        if (far >= LEAST_RANGE) far else 0
    }

    /** el2m12:2063. */
    private fun numbers(on: Framebuffer) {
        val model = words.shipModel
        fun of(at: Int) = state.flightWord(model, at)
        fun put(text: Int, values: Values, x: Int, y: Int) = write.text(text, values, x, y, on, ROW_INK)
        put(NUMBERS, Values(state.mass(model), of(ROOM), of(MOUNTINGS) and 15, Argument(of(0x12)), Argument(of(0x10))), 0x87, 0x1C)
        val far = ranges(model)
        put(NUMBERS + 2, Values(far[0], far[1], far[2]), 0x85, 0x78)
        put(NUMBERS + 3, Values(far[3], far[4], far[5]), 0xD7, 0x8C)
        val back = -s16(of(REVERSE)) and 0xFFFF
        put(NUMBERS + 1, Values(of(0) / A_G, back / A_G, far[6], Argument(code.u16(DRIVE_TEXTS + 2 * (of(DRIVE) and 0xFF))), Argument(0, plate())), 0x87, 0x4E)
    }

    private fun plate() = state.argument((World.DATA shl 16) or DeskWords.SHIP_NAME).text ?: ByteArray(0)

    /** el2m12:4ab8: the ship, and below it 20 metres of a ruler. */
    private fun forSale(on: Framebuffer, leftovers: Leftovers) {
        on.box(Faces.LEFT, Faces.RIGHT, Faces.TOP, Faces.BOTTOM, 0)
        val ink = side.ink(RULER_INK)
        val end = 4 + words.shipScale
        on.line(4, 0x85, 4, 0x82, ink)
        on.line(end, 0x85, end, 0x82, ink)
        on.line(4, 0x84, end, 0x84, ink)
        val record = SpaceObject(code.copy(RECORD, SpaceObject.SIZE), 0, 0)
        record.put32(SEED, words.shipSeed.rotateLeft(16))
        record.put32(FITTED, -1)
        record.put32(GUNS, 0x88888888.toInt())
        record.put32(GUNS + 4, 0x82828282.toInt())
        record.put16(MODEL, words.shipModel)
        plate().let { (it + 0).copyInto(record.bytes, Counter.NAME) }
        ship.draw(record, on, leftovers, STACK)
    }

    /** ORIGINAL BUG: a policeman's page takes the places of the panel away, and his question about the manual has none at all. */
    override fun areas(): List<Area> {
        val own = readAreas(code, AREAS.getValue(words.page))
        if (words.faceKind == POLICEMAN) return if (words.page == Desk.ANSWERS) own else emptyList()
        return side.areas + own
    }

    companion object {
        /** What the panel calls it. */
        private const val TITLE = 0x98C4
        private const val AIR = 0x171327
        private const val AIR_OF_A_SHIP = 0x0F0B17
        private const val TITLE_INK = 0x7C
        const val ROW_INK = 0x7D
        private const val HEAD_INK = 0x7E
        private const val FIRST_INK = 0x0B
        private const val RULER_INK = 1
        private const val POLICEMAN = 0x3A

        private const val BUTTON = 0x65
        private const val UP = 0x66
        private const val DOWN = 0x67
        private const val BUTTONS = 0x7C
        private const val SECOND_BUTTONS = 0x88
        private const val LAST_LINE = 0x9D

        // A word for each page.
        private const val ROWS_SEEN = 0x6C7
        private const val LAST_ROW = 0xA9
        private const val STEP = 0xBB
        private const val COLUMN = 0xCF
        private const val BACK = 0x6D7
        private val HEADS = mapOf(
            Desk.ANSWERS to 0x98C3, Desk.MARKET to 0x98C9, Desk.UPGRADES to 0x98DE, Desk.SHIPS to 0x98DF, Desk.A_SHIP to 0x98DF,
            Desk.OFFERS to 0x98C3, Desk.REPAIRS to 0x98DD,
        )
        private const val FOUR = 0x115
        private const val FOURTEEN_PAIRS = 0x153
        private const val FOURTEEN = 0x1DF
        private val AREAS = mapOf(
            Desk.SERVICES to FOUR, Desk.ADVERTS to FOUR, Desk.OFFERS to FOUR, Desk.ANSWERS to FOURTEEN, Desk.REPAIRS to FOURTEEN,
            Desk.MARKET to FOURTEEN_PAIRS, Desk.UPGRADES to FOURTEEN_PAIRS, Desk.SHIPS to FOURTEEN_PAIRS, Desk.A_SHIP to FOURTEEN_PAIRS,
        )
        private const val NOTHING = 0x3000
        private const val MONEY = 0x98D1
        private const val MORE = 0x98D2
        private const val GO_BACK = 0x98D3
        private const val NUMBERS = 0x98FC

        // What a model has to fly with.
        private const val REVERSE = 2
        private const val MOUNTINGS = 4
        private const val ROOM = 8
        private const val DRIVE = 0x14
        private const val A_G = 0x36
        private const val DRIVE_TEXTS = 0x707
        private const val DRIVES = 0xA3
        private const val LEAST_RANGE = 300

        /** The ship that is shown is made from this one. */
        private const val RECORD = 0x5A9
        private const val SEED = 0x76
        private const val FITTED = 0x9E
        private const val GUNS = 0xA8
        private const val MODEL = 0x5A
        private const val STACK = 0xF726
    }
}
