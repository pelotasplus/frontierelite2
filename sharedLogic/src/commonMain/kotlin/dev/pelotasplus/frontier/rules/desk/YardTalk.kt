package dev.pelotasplus.frontier.rules.desk

import dev.pelotasplus.frontier.numbers.s16
import dev.pelotasplus.frontier.rules.DeskWords
import dev.pelotasplus.frontier.rules.trade.Trade
import dev.pelotasplus.frontier.rules.trade.Yard

/** The shipyard: fittings, repairs and other ships (el2m12:1836 to 26bf). */
internal class YardTalk(private val counter: Counter, private val trade: Trade, private val yard: Yard) {
    private val state = counter.state
    private val words = counter.words
    private val rows = counter.rows

    /** Whether the mounting that is asked for is to be emptied. */
    private var isRemoving = false

    val talks: Map<Int, Talk> = mapOf(
        Desk.SHIPYARD to Talk { _, _, _ -> open() },
        POLICE_LEFT to Talk { _, _, _ -> open() },
        UPGRADES to Talk { _, _, _ -> upgrades() },
        A_FITTING to Talk { row, isSecond, _ -> upgrade(row.who and 0xFFFF, isSecond) },
        REPAIRS to Talk { _, _, _ ->
            counter.tell(WHAT_TO_MEND)
            repairs()
        },
        Desk.OTHER_SHIPS to Talk { _, _, _ -> ships() },
        A_SHIP to Talk(::ship),
        Desk.A_SHIP to Talk { row, _, _ -> view(row) },
    ) + (Yard.PART..Yard.EQUIPMENT_SERVICE).associateWith { Talk { row, _, _ -> repair(row) } } +
        (FIRST_MOUNTING..LAST_MOUNTING).associateWith { Talk { row, _, _ -> mounting(row) } }

    private fun open() {
        rows.clear()
        counter.show(counter.seed(21), MECHANIC, YARD_TITLE)
        for (text in intArrayOf(UPGRADES, REPAIRS, Desk.OTHER_SHIPS, POLICE)) rows.add(text)
        counter.tell(Desk.WHICH_SERVICE)
        words.page = Desk.SERVICES
    }

    // ------------------------------------------------------------------ upgrades

    /** el2m12:1892. */
    private fun upgrades() {
        counter.show(counter.seed(23), MECHANIC)
        counter.tell(FIT_OR_REMOVE)
        rows.clear()
        words.factor = yard.factor
        for (n in yard.onSale()) rows.add(A_FITTING, yard.price(n) / 10, yard.refund(n) / 10, s16(yard.tonnes(n)), who = FIRST_FITTING + n)
        words.page = Desk.UPGRADES
    }

    /** el2m12:193e. */
    private fun upgrade(item: Int, isSecond: Boolean) {
        words.isLoadNew = true
        val n = item - FIRST_FITTING
        val said = if (isSecond) yard.remove(n) else yard.fit(n)
        if (said != null) return done(said, item, 0, if (isSecond) Desk.SECOND_WORD else 0)
        isRemoving = isSecond
        rows.clear()
        for (k in 0..<minOf(yard.mountings, 4)) rows.add(FIRST_MOUNTING + k, item, yard.price(n), yard.refund(n), yard.tonnes(n))
        counter.tell(WHICH_MOUNTING)
        words.page = Desk.SERVICES
    }

    private fun done(said: Int, item: Int, place: Int, button: Int = 0) {
        val what = when (said) {
            Yard.MOUNTING_TAKEN -> FRONT + place
            // ORIGINAL BUG: the word of the row stands for the mounting.
            Yard.NO_MOUNTING -> FRONT + button
            else -> item
        }
        counter.tell(said, a = what)
        words.page = Desk.UPGRADES
    }

    /** el2m12:1c97 to 1cb5. */
    private fun mounting(row: Row) {
        val item = row.a and 0xFFFF
        val place = row.text - FIRST_MOUNTING
        upgrades()
        val n = item - FIRST_FITTING
        done(checkNotNull(if (isRemoving) yard.remove(n, place) else yard.fit(n, place)), item, place)
    }

    // ------------------------------------------------------------------- repairs

    /** el2m12:242d. */
    private fun repairs() {
        rows.clear()
        counter.show(counter.seed(14), MECHANIC, YARD_TITLE)
        for (it in yard.repairs()) when (it.text) {
            Yard.PART -> rows.add(it.text, checkNotNull(it.what), yard.partName(it.what), it.cost)
            Yard.DRIVE_SERVICE, Yard.EQUIPMENT_SERVICE -> rows.add(it.text, 0, checkNotNull(it.what), it.cost)
            else -> rows.add(it.text, it.what ?: 0, 0, it.cost)
        }
        words.page = Desk.REPAIRS
    }

    /** ORIGINAL BUG: only the low 16 bits of a price are paid. */
    private fun repair(row: Row) {
        val cost = 10 * (row.c and 0xFFFF)
        if (!trade.pay(cost)) return counter.tell(NO_CASH, c = cost)
        val said = when (row.text) {
            Yard.BOTH_SERVICES -> yard.service(Yard.Service.BOTH)
            Yard.DRIVE_SERVICE -> yard.service(Yard.Service.DRIVE)
            Yard.EQUIPMENT_SERVICE -> yard.service(Yard.Service.EQUIPMENT)
            else -> yard.repair(row.text, row.a and if (row.text == Yard.HULL) -1 else 0xFFFF)
        }
        said?.let { counter.tell(it) }
        repairs()
    }

    // --------------------------------------------------------------------- ships

    /** el2m12:1e95. */
    private fun ships() {
        rows.clear()
        counter.show(counter.seed(8), MECHANIC, YARD_TITLE)
        counter.tell(BUY_OR_VIEW)
        val ours = yard.worth() and 0xFFFF
        val offered = yard.ships(counter.record())
        for (it in offered) rows.add(A_SHIP, it.price, it.toPay, it.tonnes, it.number shl 16 or it.model, it.name, ours)
        if (offered.isEmpty()) counter.tell(NO_SHIPS)
        words.page = Desk.SHIPS
    }

    /** el2m12:1fc3 and 499d: one ship by itself, and the light in which it is drawn. */
    private fun view(row: Row) {
        rows.clear()
        rows.add(row.text, row.a, row.b, row.c, row.d, row.who)
        val model = row.d and 0xFFFF
        val seed = Yard.PLATE * (row.d ushr 16)
        words.shipSeed = seed
        (state.names.of(Yard.PLATE_NAME, seed) + 0).copyInto(state.world.data, DeskWords.SHIP_NAME)
        state.cockpit.handsShown = state.flightWord(model, HANDS)
        val size = state.flightWord(model, SIZE)
        words.shipModel = model
        yard.driveThere = state.flightWord(model, USUAL_DRIVE)
        words.shipScale = if (size == 0) 0 else SCALE / size
        for ((n, way) in PLACE.withIndex()) words.shipPlace[n] = way * s16(size)
        state.world.keepsView = true
        state.world.light = LIGHT
        state.world.shades = SHADES
        words.page = Desk.A_SHIP
    }

    /** el2m12:1fb9: ours is given for it. */
    private fun ship(row: Row, isSecond: Boolean, n: Int) {
        if (isSecond) return view(row)
        if (state.hold.passengers != 0) return counter.tell(WITH_GUESTS)
        val cost = 10 * row.b
        if (cost < 0) trade.earn(-cost) else if (!trade.pay(cost)) return counter.tell(NO_CASH, c = cost)
        view(row)
        words.isLoadNew = true
        counter.tell(yard.exchange(counter.port, row.d and 0xFFFF, row.d ushr 16))
        rows.clear()
    }

    companion object {
        const val NO_CASH = 0x9939
        const val POLICE = 0x9810
        const val A_FITTING = 0x986E
        const val A_SHIP = 0x9811
        private const val UPGRADES = 0x980D
        private const val REPAIRS = 0x980E
        private const val POLICE_LEFT = 0x9851
        private const val FIRST_MOUNTING = 0x986F
        private const val LAST_MOUNTING = 0x9872
        private const val FIRST_FITTING = 0x9873
        private const val FRONT = 0x8600
        private const val MECHANIC = 0x0C
        private const val YARD_TITLE = 0x98BC
        private const val FIT_OR_REMOVE = 0x98D4
        private const val BUY_OR_VIEW = 0x98D5
        private const val NO_SHIPS = 0x98D6
        private const val WITH_GUESTS = 0x98D8
        private const val WHAT_TO_MEND = 0x98D9
        private const val WHICH_MOUNTING = 0x98EB

        // The words of a hull, and where the ship stands on its page.
        private const val SIZE = 0x0C
        private const val HANDS = 0x10
        private const val USUAL_DRIVE = 0x14
        private const val SCALE = 0x1194
        private val PLACE = intArrayOf(s16(0xFE8D), 7, 1000)
        private val LIGHT = intArrayOf(0xB619, 0xB619, 0x49E7)
        private val SHADES = intArrayOf(0x777, 0x777, 0x666, 0x555, 0x444, 0x333, 0x222, 0x111)
    }
}
