package dev.pelotasplus.frontier.screens

import dev.pelotasplus.frontier.draw.Framebuffer
import dev.pelotasplus.frontier.draw.model.ModelTable
import dev.pelotasplus.frontier.galaxy.Leftovers
import dev.pelotasplus.frontier.numbers.s16
import dev.pelotasplus.frontier.rules.*
import dev.pelotasplus.frontier.rules.desk.StatusBook
import dev.pelotasplus.frontier.rules.ships.Damage
import dev.pelotasplus.frontier.rules.ships.Reach
import dev.pelotasplus.frontier.rules.trade.Machines
import dev.pelotasplus.frontier.texts.Argument
import dev.pelotasplus.frontier.texts.Values

/** The pages about ourselves on the screen (el2m14): the ship, who we are, the crew, the hold, clients, contracts, machines. */
class StatusPages(private val side: MapSide, private val book: StatusBook, private val reach: Reach, private val machines: Machines, private val ship: ShipPicture) : Page {
    private val state = side.state
    private val world = state.world
    private val words = state.status
    private val write = side.write
    private val code = state.program["el2m14"]
    private val drives = state.program["el2m16"]
    private val rows = readAreas(code, AREAS)

    /** The whole page is to be painted; after that only the ship is, in its box. */
    internal var isFresh = true

    /** How often the ship is drawn: in the pass that opens a page the original does it twice. */
    internal var ships = 2

    /** A message is younger than the needles, and covers their ends. */
    internal var isMessageNewer = false

    override fun open() {
        book.open()
        isFresh = true
        ships = 2
    }

    override fun close() = book.close()
    override fun key(code: Int) = book.key(code)

    /** Something that is shown has changed. */
    fun again() { isFresh = true }

    override fun areas(): List<Area> = if (words.page in CLICKED) side.areas + rows else side.areas

    /** ORIGINAL BUG: a pass clears no more than the box of the ship; what of it stood out stays on the page. */
    override fun draw(on: Framebuffer, leftovers: Leftovers) {
        val page = words.page
        if (isFresh) {
            side.panel.beside(TITLE, on)
            write.picture(code.u16(ICONS + words.next), 0x20, Panel.BUTTONS, on)
            page(page, on)
        }
        if (page != StatusBook.CONTRACTS) {
            on.box(0xBD, 0x13D, 2, 0x82, 0)
            ourShip(on, leftovers)
        } else world.colours.air = world.air
        ships = 1
        side.finish(isMessageNewer, on, isFresh)
        isFresh = false
    }

    private fun page(page: Int, on: Framebuffer) {
        when (page) {
            StatusBook.OURSELVES -> ourselves(on)
            StatusBook.THE_CREW -> crew(on)
            StatusBook.THE_HOLD -> hold(on)
            StatusBook.CLIENTS -> clients(on)
            StatusBook.CONTRACTS -> contracts(on)
            StatusBook.MACHINES -> machines(on)
            else -> theShip(on)
        }
        if (page != StatusBook.OURSELVES && page != StatusBook.CONTRACTS) money(on)
    }

    // ------------------------------------------------------------------ parts

    private fun put(text: Int, values: Values, x: Int, y: Int, on: Framebuffer, width: Int = 0) = write.text(text, values, x, y, on, width = width)
    private fun button(x: Int, y: Int, on: Framebuffer) = write.picture(BUTTON, x, y, on)

    private fun heading(text: Int, values: Values, on: Framebuffer) {
        side.clear(AIR[words.page / 2], on)
        state.panel.setTextInk(FIRST_INK, side.ink(PanelWords.RED).toByte())
        put(text, values, 0x1E, 5, on)
    }

    /** el2m14:2d36. ORIGINAL BUG: more in the hold than there is room for is shown as 65,536 less. */
    private fun money(on: Framebuffer) {
        val hold = state.hold
        fun left(all: Int, gone: Int) = s16(all) and 0xFFFF.inv() or (all - gone and 0xFFFF)
        val used = Argument(s16(hold.used))
        val values = Values(state.career.money, left(hold.room, hold.used), left(hold.freeCabins, hold.passengers), used, Argument(s16(hold.passengers)))
        put(MONEY, values, 0xBE, 0x8A, on)
    }

    private fun theShip(on: Framebuffer) {
        val ship = state.ship
        heading(OF_THE_SHIP, Values(state.flightWord(ship.model, NAME_OF_MODEL)), on)
        var x = 5
        var y = FITTED_FROM
        // The upper halves come first.
        val fitted = ship.fitted.rotateLeft(16)
        val broken = ship.broken.rotateLeft(16)
        for (n in 0..31) if (fitted or broken ushr n and 1 != 0) {
            if (y >= 0x77) {
                x = 0x60
                y = FITTED_FROM
            }
            // The last three have no name; only where there is no text at all it is left out here.
            val name = code.u16(FITTED + 2 * n)
            if (!state.texts.isWhole(name, Values())) continue
            // ORIGINAL BUG: the last of 32 parts would always be broken.
            val isSound = n < 31 && broken ushr n and 1 == 0
            write.text(name, Values(), x, y, on, side.ink(if (isSound) WHITE_INK else PanelWords.RED))
            y += 9
        }
        val found = reach.measure(ship, 1)
        val hull = HULL * ship.hull / state.mass(ship.model) and 0xFFFF
        put(DRIVE, Values(hull, found.farthest, found.reach, Argument(ship.shieldMost ushr 6), Argument(drives.u16(DRIVES + 8 * ship.drive))), 5, 0x0F, on)
        for (k in 0..<ship.u8(MOUNTINGS)) {
            put(A_GUN, Values(FIRST_MOUNTING + k, code.u16(GUNS + 2 * (ship.u8(MOUNTINGS + 1 + k) and 0x78 shr 3))), 5, 0x7D + STEP * k, on)
        }
    }

    private fun ourselves(on: Framebuffer) {
        val career = state.career
        heading(OF_US, Values(d = Argument(0, career.shouted)), on)
        val (federal, imperial, others) = book.legal
        val allegiance = state.law.allegiance
        val whose = Argument(SIDES + allegiance)
        put(RATING, Values(RATINGS + book.rating, LEGAL + federal, LEGAL + imperial, Argument(LEGAL + others), whose), 2, 0x14, on)
        put(RANK, Values(FEDERAL_RANKS + book.rank(career.forFederation), IMPERIAL_RANKS + book.rank(career.forEmpire), LEGAL + imperial, Argument(LEGAL + others), whose), 2, 0x1E, on)
        for ((k, n) in bits(state.status.offences[allegiance] and 0xFFFF).withIndex()) {
            put(OFFENCES + n, Values(), if (k < 5) 4 else 0x6C, 0x4B + 9 * (if (k < 5) k else k - 5), on)
        }
        for ((k, n) in bits(career.permits).withIndex()) put(MEDALS + n, Values(), 4 + 0x4C * (k / 4), 0x84 + 9 * (k % 4), on)
    }

    private fun bits(value: Int) = (0..31).filter { value ushr it and 1 != 0 }

    private fun crew(on: Framebuffer) {
        heading(OF_THE_CREW, Values(), on)
        val many = s16(state.cockpit.hands)
        for (k in 0..<minOf(many, StatusBook.HANDS)) {
            val hand = words.hand(k)
            val y = ROWS + STEP * k
            button(6, y - 1, on)
            put(A_HAND, Values(c = hand.u16(4), d = Argument(hand.i32(0))), 0x18, y, on)
        }
        if (many > 0 && words.wagesOwed != 0) put(OWED, Values(words.wagesOwed), 6, 0x8C, on)
        val rest = (world.day and 0xFFFF) % 7
        put(PAY_DAY, Values(if (rest != 0) world.day - rest + 7 else world.day, s16(state.cockpit.handsWanted)), 6, 0x9B, on)
    }

    private fun hold(on: Framebuffer) {
        heading(OF_THE_HOLD, Values(), on)
        val goods = state.hold.goods
        for ((n, good) in (0..<goods.size).filter { goods[it] != 0 }.take(2 * A_COLUMN).withIndex()) {
            val isFirst = n < A_COLUMN
            val x = if (isFirst) 0x12 else 0x6A
            val y = ROWS + STEP * (n % A_COLUMN)
            button(x - 0x0C, y - 1, on)
            put(if (isFirst) A_GOOD else A_GOOD + 1, Values(Damage.GOODS + good, goods[good] and 0xFFFF), x, y, on)
        }
        button(0x78, 0x0F, on)
    }

    private fun clients(on: Framebuffer) {
        heading(OF_CLIENTS, Values(), on)
        for (k in 0..<minOf(s16(words.clients), A_COLUMN)) {
            val client = words.client(k)
            val what = client.u16(2)
            val seed = client.i32(0x0C)
            val isParcel = what and 0x2000 != 0
            val text = if (seed != 0) (if (isParcel) A_PARCEL else GUESTS) else if (what and 0x4000 != 0) FOR_THE_EMPIRE else FOR_THE_FEDERATION
            val b = if (seed != 0) (what and 0xFF shr 2) + 1 else client.i32(8)
            put(text, Values(client.i32(4), b, client.u16(0), Argument(seed)), 2, ROWS + STEP * k, on)
        }
    }

    private fun contracts(on: Framebuffer) {
        heading(OF_CONTRACTS, Values(), on)
        for (k in 0..<minOf(s16(state.contracts.count), Contracts.MOST)) {
            val one = state.contracts[k]
            val y = 0x1B + 0x18 * k
            val kind = one.u8(0) and 15
            val who = one.u8(0) shr 4
            val star = one.i32(2)
            val seed = one.i32(6)
            val day = one.i32(0x0A)
            val pay = one.u16(0x10)
            val home = one.i32(0x26)
            val place = Argument(0, one.text(Contracts.PLACE))
            if (kind <= 2) {
                put(A_KILLING + kind, Values(home, (if (kind != 0) VICTIMS + 8 else VICTIMS) + who, d = Argument(seed)), 2, y, on, 0x78)
                put(AT, Values(star, e = place), 2, y, on)
                val plate = Argument(0, state.names.of(PLATE, seed))
                val model = one.u16(0x0E)
                val ship = if (state.shapes.has(ModelTable.GAME, model)) state.flightWord(model, NAME_OF_MODEL) else 0
                // Only of a ship that is none it is left out here.
                if (state.texts.isWhole(ship, Values())) put(AT + 1, Values(seed, day, pay, plate, Argument(ship)), 2, y, on)
            } else if (kind <= 6) {
                put(AT + kind, Values(home, BASES + who), 2, y, on, 0x78)
                put(A_BASE, Values(star, day, pay, e = place), 2, y, on)
            }
            if (one.u8(1) != 0) put(DONE, Values(), 2, y, on)
        }
    }

    private fun machines(on: Framebuffer) {
        heading(OF_MACHINES, Values(), on)
        for (k in 0..<minOf(s16(machines.count), Machines.MOST)) {
            val one = machines[k]
            val star = one.i32(0)
            val y = ROWS + STEP * k
            button(6, y - 1, on)
            put(if (star != 0) A_MACHINE else A_MACHINE + 1, Values(star, Machines.DOING + one.u8(Machines.WHICH), d = Argument(0, one.text(Machines.NAME))), 0x18, y, on)
        }
    }

    /** el2m14:172c: our ship, as far away as fits it. */
    private fun ourShip(on: Framebuffer, leftovers: Leftovers) {
        val record = state.ship.copy()
        for (n in 0..2) record.put32(FROM_PARENT + 4 * n, 0)
        record.put32(PUSH, 0)
        record.put16(PUSH + 4, 0)
        if (ships == 2) ship.draw(record, on, leftovers, STACK - 2, STACK) else ship.draw(record, on, leftovers, STACK)
    }

    private companion object {
        const val TITLE = 0x9C09
        const val ICONS = 0x1177
        const val BUTTON = 0x70
        const val AREAS = 0x1FB
        const val FIRST_INK = 0x0E
        const val WHITE_INK = 1
        const val STACK = 0xF72E
        const val ROWS = 0x23
        const val STEP = 0x0A
        const val A_COLUMN = 13
        val AIR = intArrayOf(0x131323, 0x131313, 0x1B1B1B, 0x2B1313, 0x231303, 0x131B1B, 0x132313)
        val CLICKED = setOf(StatusBook.THE_CREW, StatusBook.THE_HOLD, StatusBook.MACHINES)

        const val OF_THE_SHIP = 0x9C02
        const val OF_THE_HOLD = 0x9C03
        const val OF_CLIENTS = 0x9C04
        const val OF_US = 0x9C05
        const val OF_THE_CREW = 0x9C06
        const val OF_CONTRACTS = 0x9C07
        const val OF_MACHINES = 0x9C08
        const val A_GUN = 0x9C0A
        const val DRIVE = 0x9C0F
        const val A_GOOD = 0x9C10
        const val GUESTS = 0x9C12
        const val A_PARCEL = 0x9C13
        const val FOR_THE_FEDERATION = 0x9C14
        const val FOR_THE_EMPIRE = 0x9C15
        const val A_HAND = 0x9C16
        const val OWED = 0x9C17
        const val PAY_DAY = 0x9C18
        const val A_KILLING = 0x9C1B
        const val AT = 0x9C1E
        const val DONE = 0x9C20
        const val A_BASE = 0x9C25
        const val MONEY = 0x9C38
        const val RATING = 0x9C39
        const val RANK = 0x9C3A
        const val RATINGS = 0x9C3C
        const val LEGAL = 0x9C46
        const val FEDERAL_RANKS = 0x9C4A
        const val IMPERIAL_RANKS = 0x9C57
        const val SIDES = 0x9C67
        const val MEDALS = 0x9C6B
        const val OFFENCES = 0x9E02
        const val VICTIMS = 0x999D
        const val BASES = 0x994F
        const val A_MACHINE = 0xA200
        const val FIRST_MOUNTING = 0x986F
        const val PLATE = 15

        const val NAME_OF_MODEL = 0x0E
        const val MOUNTINGS = 0xA7
        const val FITTED = 0x1C1
        const val FITTED_FROM = 0x2F
        const val GUNS = 0x1E7
        const val DRIVES = 0xA9
        const val HULL = 0xFA
        const val FROM_PARENT = 0x20
        const val PUSH = 0x8C
    }
}
