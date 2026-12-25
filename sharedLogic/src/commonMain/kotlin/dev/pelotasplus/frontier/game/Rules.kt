package dev.pelotasplus.frontier.game

import dev.pelotasplus.frontier.draw.view.Ray
import dev.pelotasplus.frontier.draw.view.Scenery
import dev.pelotasplus.frontier.galaxy.Orbits
import dev.pelotasplus.frontier.rules.State
import dev.pelotasplus.frontier.rules.desk.*
import dev.pelotasplus.frontier.rules.files.*
import dev.pelotasplus.frontier.rules.flight.Contact
import dev.pelotasplus.frontier.rules.flight.Courses
import dev.pelotasplus.frontier.rules.flight.Hurts
import dev.pelotasplus.frontier.rules.flight.Laws
import dev.pelotasplus.frontier.rules.own.*
import dev.pelotasplus.frontier.rules.ships.*
import dev.pelotasplus.frontier.rules.trade.*
import dev.pelotasplus.frontier.rules.travel.*
import dev.pelotasplus.frontier.screens.PageTurner

/** All rules of one game, each given to those that ask it. */
class Rules(val state: State, val scenery: Scenery, disk: Disk = SaveFolder(), sounds: Sounds = { _, _ -> }) {
    internal val laws = Laws(state)
    internal val contact = Contact(state, laws)
    internal val ray = Ray(state.world, state.numbers, state.shapes)
    internal val courses = Courses(state, laws, ray)
    val reach = Reach(state, scenery.galaxy)
    internal val berths = Berths(state)
    internal val endings = Endings(state, berths)
    private val upkeep = Upkeep(state, laws)
    internal val loose = Loose(state, laws, contact, upkeep, endings)
    internal val fights = Fights(state, laws, courses, upkeep)
    internal val ships =
        Ships(state, laws, courses, contact, Autopilot(state, laws, courses, contact, upkeep, berths, reach, endings), fights, loose)
    internal val damage = Damage(state, loose, endings)
    val helm = Helm(state)
    internal val ourShip = OurShip(
        state, laws, courses, contact, ray, berths, loose, upkeep, ships, damage, helm, Around(state, laws, contact, ray, loose),
    )
    val middle = Middle(state)
    internal val capsule = Capsule(state, middle)
    internal val stages = Stages(state, laws, contact, berths, ourShip, capsule)
    internal val ports = Ports(state, scenery.galaxy)
    internal val boards = Boards(state, scenery.galaxy, ports)
    internal val offers = Offers(state, scenery.galaxy)
    internal val market = Market(state, ports, boards, offers)
    val trade = Trade(state)
    internal val machines = Machines(state)
    val yard = Yard(state, trade, machines) { contact.touching(it, isHard = false) }
    val cargo = Cargo(state)
    internal val days = Days(state, ports)
    internal val orbits = Orbits(state.program, state.numbers)
    internal val afar = Afar(state, orbits)
    internal val traffic = Traffic(state, scenery.galaxy, laws, contact, berths, endings, reach, afar, Shipyard(state, ports))
    val jumps = Hyperspace(state, scenery, orbits, reach, afar, loose, endings, days)
    val messages = Messages(state, middle)
    val orders = Orders(state, berths, ourShip, middle, messages, days)
    val timeControl = TimeControl(state)
    /** Which screen is open; the rules may open another. */
    internal val turner = PageTurner(state)
    private val counter = Counter(state)
    private val police = PoliceDesk(counter, trade)
    val radio = Radio(counter, trade, orders)
    val status = StatusBook(state, cargo, machines) { turner.to(it) }
    val desk = Desk(
        counter,
        Trading(counter, trade, ports, police).talks + YardTalk(counter, trade, yard).talks + Board(counter, trade).talks + police.talks + radio.talks +
            (Desk.LAUNCH to Talk { _, _, _ -> if (orders.mayStart()) counter.isOver = true }),
        says = {
            messages.put()
            messages.ended() && days.prison()
        },
        screen = turner::to,
    )
    val filing = Filing(state, disk, Health(state.program), timeControl, messages, sounds, turner::to)
    val events = Events(state, reach, jumps, market, traffic, days)

    /** UNTIL STEP 5: nobody hunts us, and who cannot pay is not fined. */
    var isPeaceful = false
        set(value) {
            field = value
            traffic.isPeaceful = value
            days.isPeaceful = value
        }

    init {
        radio.choose = desk::choose
        turner.whenClosed(Desk.MODULE, desk::close)
        turner.whenClosed(StatusBook.MODULE, status::close)
        turner.whenClosed(Filing.MODULE, filing::close)
        filing.view = {
            if (state.panel.screen == Middle.VIEW) helm.nextView()
            else {
                turner.to(Middle.VIEW)
                middle.asBefore()
                state.cockpit.scene = 0xFF
                state.cockpit.isLive = true
            }
        }
        endings.lost = stages
        stages.jumps = jumps
        orders.jumps = jumps
        contact.hurts = Hurts(damage::hurt)
        state.events = events::send
    }
}
