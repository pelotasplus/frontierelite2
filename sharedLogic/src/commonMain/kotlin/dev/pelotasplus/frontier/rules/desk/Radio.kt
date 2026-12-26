package dev.pelotasplus.frontier.rules.desk

import dev.pelotasplus.frontier.audio.Effect
import dev.pelotasplus.frontier.draw.view.World
import dev.pelotasplus.frontier.galaxy.SpaceObject
import dev.pelotasplus.frontier.rules.*
import dev.pelotasplus.frontier.rules.own.Orders
import dev.pelotasplus.frontier.rules.ships.Damage
import dev.pelotasplus.frontier.rules.trade.Trade
import dev.pelotasplus.frontier.texts.Argument
import dev.pelotasplus.frontier.texts.Values

/** Whom we can speak to from the cockpit, four rows at a time (el2m12:0c2b to 1746). It shares its rows with the desk, whose [Desk.choose] finds the [talks]. */
class Radio internal constructor(private val counter: Counter, private val trade: Trade, private val orders: Orders) {
    private val state = counter.state
    private val words = counter.words
    val rows = counter.rows

    /** DS:4b2b: how long it stays open. */
    private var left by state.data.i32(0x4B2B)

    val isOpen get() = words.isRadioOn

    /** Whether the last pass took a key for a row: then the rows are not drawn. */
    var hasChosen = false
        private set

    /** [Desk.choose]. */
    internal var choose: (Int) -> Unit = {}

    val talks: Map<Int, Talk> = mapOf(
        STATION to Talk { row, _, _ -> askToDock(row) },
        SETTLEMENT to Talk { row, _, _ -> askToDock(row) },
        TO_ONE to Talk { row, _, _ -> toOne(row) },
        TO_ALL to Talk { _, _, _ -> toAll() },
        WHAT_DO_YOU_DO to Talk { row, _, _ -> spokenTo(row)?.let(::saysWhatItDoes) },
        WHERE_DO_YOU_GO to Talk { row, _, _ -> spokenTo(row)?.let(::saysWhereItGoes) },
        SURRENDER to Talk { row, _, _ -> spokenTo(row)?.let(::surrender) },
        PAY to Talk { _, _, _ -> pay() },
        AIM_AT_SENDER to Talk { _, _, _ ->
            state.world.target = state.cockpit.speaker
            state.sounds.effect(Effect.TARGET)
        },
        PRICES to Talk { row, _, _ -> prices(row) },
        HELP to Talk { _, _, _ -> callForHelp() },
        HELP + 1 to Talk { _, _, _ -> callForHelp() },
    )

    private fun begin(time: Int = LASTS) {
        words.isRadioOn = true
        left = time
        rows.clear()
    }

    private fun end() { words.isRadioOn = false }

    /** el2m12:1746, when we dock. */
    fun close() = end()

    /** el2m12:0c2b. */
    fun open() {
        val ship = state.ourShip ?: state.ship
        begin()
        rows.add(TO_ALL)
        if (state.world.target != 0) {
            val other = state.things[state.world.target]
            if (other.owner != Damage.PLAYERS && (other.traits and Trait.STATION != 0 || other.model in Damage.FIRST_SHIP..Damage.LAST_SHIP)) {
                rows.add(TO_ONE, who = counter.pointer(other))
            }
        }
        if (state.wordOf(ship.space, TRAITS) and Trait.STATION != 0) rows.add(STATION, who = counter.pointer(state.things[ship.space]))
        else for (other in state.things.reversed()) {
            if (other.flag == 0 || other.flag and State.PASSING != 0 || other.traits and Trait.STATION == 0) continue
            if (other.space != ship.space || other.farness and 0xFF > FAR) continue
            rows.add(if (other.traits and Trait.ON_THE_GROUND != 0) SETTLEMENT else STATION, who = counter.pointer(other))
        }
        if (state.law.fine != 0) rows.add(PAY, c = state.law.fine)
        if (state.cockpit.speaker != 0) rows.add(AIM_AT_SENDER)
    }

    /**
     * el2m12:112e, each pass after the thinking: the keys 1 to 4 choose, 5 shows the next four and starts the time again. Yes: the time
     * of the message does not go on in this pass, as with 5.
     */
    fun pass(code: Int): Boolean {
        hasChosen = false
        if (!isOpen) return false
        if (!state.cockpit.isOpen) {
            end()
            return false
        }
        if (code in '1'.code..'4'.code) {
            val n = code - '1'.code + words.first
            if (n < words.many) {
                hasChosen = true
                choose(n)
                return false
            }
        }
        if (code == '5'.code) {
            hasChosen = true
            words.first = if (words.first + ROWS < words.many) words.first + ROWS else 0
            left = LASTS
            return true
        }
        val now = left.toUInt().toLong() - state.time.plainStep.toUInt().toLong()
        left = now.toInt()
        if (now < 0) end()
        return false
    }

    /** el2m12:173a: a sound and nothing else. */
    private fun callForHelp() = state.sounds.effect(Effect.CALL)

    /** Whom a row is about. */
    private fun spokenTo(row: Row): SpaceObject? = state.things.firstOrNull { World.pointerTo(it.slot) == row.who }

    private fun askToDock(row: Row) {
        spokenTo(row)?.let(orders::askToDock)
        end()
    }

    /** el2m12:1541. */
    private fun pay() {
        val fine = state.law.fine
        if (trade.pay(fine)) {
            state.law.fine = 0
            counter.tell(FINE_PAID, c = fine)
        } else counter.tell(YardTalk.NO_CASH, c = fine)
        end()
    }

    /** el2m12:1570. Nobody hears it. */
    private fun toAll() {
        begin()
        rows.add(HELP)
        rows.add(HELP + 1)
    }

    /** el2m12:158a. */
    private fun toOne(row: Row) {
        val station = spokenTo(row) ?: return
        begin()
        val texts = if (station.traits and Trait.STATION != 0) intArrayOf(SURRENDER, PRICES) else intArrayOf(WHAT_DO_YOU_DO, WHERE_DO_YOU_GO, HELP, HELP + 1, SURRENDER)
        for (text in texts) rows.add(text, who = row.who)
    }

    /** el2m12:1614: [about] is the name that the text has a place for. */
    private fun reply(who: SpaceObject, text: Int, about: SpaceObject? = null) {
        state.sounds.effect(Effect.CALL)
        state.cockpit.speaker = who.number
        val name = about?.let { Argument(0, it.name) }
        state.say(text, values = Values(c = who.seed.rotateLeft(16), d = name, e = name), sender = who.name)
    }

    /** el2m12:15cd. */
    private fun saysWhatItDoes(other: SpaceObject) = reply(other, when (other.owner) {
        POLICE -> WE_ARE_POLICE
        in TALKATIVE -> MERCHANT + (if (other.model <= LAST_FIGHTER) 1 else 0) + if (other.order == Order.DOCKED) 2 else 0
        else -> MIND_YOUR_BUSINESS
    })

    /** el2m12:164e. */
    private fun saysWhereItGoes(other: SpaceObject) {
        when (other.owner) {
            SECRETIVE, HUNTER -> reply(other, MIND_YOUR_BUSINESS)
            POLICE -> reply(other, WE_ARE_POLICE)
            else -> if (other.goalInTheEnd != 0) reply(other, I_FLY_TO, state.things.getOrNull(other.goalInTheEnd))
                else reply(other, if (other.order == Order.DOCKED) I_AM_DOCKED else I_LEAVE)
        }
    }

    /** el2m12:16b4: a station takes it for piracy. */
    private fun surrender(other: SpaceObject) {
        if (other.traits and Trait.STATION != 0) state.offences(PIRACY, other) else reply(other, NEVER)
    }

    /** el2m12:16e5: the prices of a port, for one credit. */
    private fun prices(row: Row) {
        val station = spokenTo(row) ?: return
        if (!trade.pay(10)) {
            counter.tell(YardTalk.NO_CASH, c = 10)
            return end()
        }
        begin(LIST_LASTS)
        rows.add(LISTING, c = 10, who = (World.DATA shl 16) or (counter.recordOf(station).at - Counter.NAME and 0xFFFF))
        callForHelp()
    }

    companion object {
        const val ROWS = 4
        const val LISTING = 0x8E1F
        private const val LASTS = 0x54F42
        private const val LIST_LASTS = 0x16C164
        private const val TRAITS = 0x118
        private const val FAR = 0x13

        private const val STATION = 0x9800
        private const val SETTLEMENT = 0x9801
        private const val TO_ONE = 0x9802
        private const val TO_ALL = 0x9803
        private const val WHAT_DO_YOU_DO = 0x9804
        private const val WHERE_DO_YOU_GO = 0x9805
        private const val SURRENDER = 0x9806
        private const val HELP = 0x9807
        private const val PAY = 0x9809
        private const val AIM_AT_SENDER = 0x982F
        private const val PRICES = 0x9830
        private const val FINE_PAID = 0x993A

        private const val MERCHANT = 0x99B5
        private const val MIND_YOUR_BUSINESS = 0x99B9
        private const val WE_ARE_POLICE = 0x99BA
        private const val I_FLY_TO = 0x99BB
        private const val I_LEAVE = 0x99BC
        private const val I_AM_DOCKED = 0x99BD
        private const val NEVER = 0x99BE

        private const val POLICE = 0x0A
        private const val SECRETIVE = 8
        private const val HUNTER = 0xFB
        private val TALKATIVE = setOf(1, 9, 0x0C)
        private const val LAST_FIGHTER = 0x30
        private const val PIRACY = 0x0A
    }
}
