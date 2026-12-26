package dev.pelotasplus.frontier.game

import dev.pelotasplus.frontier.audio.Silent
import dev.pelotasplus.frontier.audio.Slots
import dev.pelotasplus.frontier.draw.view.Ray
import dev.pelotasplus.frontier.draw.view.Scenery
import dev.pelotasplus.frontier.galaxy.Orbits
import dev.pelotasplus.frontier.galaxy.SystemBuilder
import dev.pelotasplus.frontier.galaxy.Systems
import dev.pelotasplus.frontier.rules.Doing
import dev.pelotasplus.frontier.rules.State
import dev.pelotasplus.frontier.rules.careers.*
import dev.pelotasplus.frontier.rules.desk.*
import dev.pelotasplus.frontier.rules.files.*
import dev.pelotasplus.frontier.rules.fitted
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
class Rules(val state: State, val scenery: Scenery, disk: Disk = SaveFolder(), sounds: Slots = Silent) {
    internal val laws = Laws(state)
    internal val contact = Contact(state, laws)
    internal val ray = Ray(state.world, state.numbers, state.shapes)
    internal val courses = Courses(state, laws, ray)
    val reach = Reach(state, scenery.galaxy)
    internal val berths = Berths(state)
    internal val endings = Endings(state, berths)
    private val upkeep = Upkeep(state, laws)
    internal val loose = Loose(state, laws, contact, upkeep, endings)
    internal val damage = Damage(state, loose, endings)
    internal val guns = Guns(state, ray, contact, loose, upkeep, damage)
    internal val missiles = Missiles(state, laws, courses, contact, upkeep, loose, endings, damage)
    internal val fights = Fights(state, laws, courses, upkeep, missiles)
    internal val ships =
        Ships(state, laws, courses, contact, Autopilot(state, laws, courses, contact, upkeep, berths, reach, endings), fights, loose, guns, missiles)
    internal val trigger = Trigger(state, guns)
    val helm = Helm(state)
    internal val ourShip = OurShip(
        state, laws, courses, contact, ray, berths, loose, upkeep, ships, damage, helm, Around(state, laws, contact, ray, loose),
    )
    val middle = Middle(state)
    internal val machines = Machines(state)
    internal val capsule = Capsule(state, middle, machines, contact)
    internal val stages = Stages(state, laws, contact, berths, ourShip, capsule)
    internal val ports = Ports(state, scenery.galaxy)
    internal val boards = Boards(state, scenery.galaxy, ports)
    internal val offers = Offers(state, scenery.galaxy)
    internal val market = Market(state, ports, boards, offers)
    val trade = Trade(state)
    val yard = Yard(state, trade, machines) { contact.touching(it, isHard = false) }
    val cargo = Cargo(state)
    internal val days = Days(state, ports)
    internal val orbits = Orbits(state.program, state.numbers)
    internal val afar = Afar(state, orbits)
    internal val shipyard = Shipyard(state, ports)
    internal val traffic = Traffic(state, scenery.galaxy, laws, contact, berths, endings, reach, afar, shipyard)
    internal val police = Police(state, traffic, berths)
    internal val ranks = Ranks(state)
    internal val roster = Roster(state, traffic, ranks)
    internal val crew = Crew(state)
    internal val missions = Missions(state, traffic, berths, orbits, ranks)
    internal val mining = Mining(state, machines, contact, scenery.galaxy, endings)
    internal val careers = Careers(roster, crew, missions, state)
    val jumps = Hyperspace(state, scenery, orbits, reach, afar, loose, endings, days)
    val messages = Messages(state, middle)
    val orders = Orders(state, berths, ourShip, middle, messages, days, missiles, capsule)
    val timeControl = TimeControl(state)
    /** Which screen is open; the rules may open another. */
    internal val turner = PageTurner(state)
    private val counter = Counter(state)
    internal val elsewhere = Elsewhere(state, with(scenery) { Systems(galaxy, SystemBuilder(state.program, numbers, names)) }, orbits)
    private val killings = Killings(counter, elsewhere, missions, ports)
    private val policeman = PoliceDesk(counter, trade)
    val radio = Radio(counter, trade, orders)
    val status = StatusBook(state, cargo, machines, ranks, crew, mining) { turner.to(it) }
    val desk = Desk(
        counter,
        Trading(counter, trade, ports, policeman).talks + YardTalk(counter, trade, yard).talks + Board(counter, trade).talks + Passages(counter, trade, roster).talks +
            Hiring(counter, crew).talks + Searches(counter, trade, roster, ports).talks + killings.talks +
            Forces(counter, elsewhere, killings, missions, roster, offers).talks + policeman.talks + radio.talks +
            (Desk.LAUNCH to Talk { _, _, _ -> if (orders.mayStart()) counter.isOver = true }),
        says = {
            messages.put()
            messages.ended() && days.prison()
        },
        screen = turner::to,
    )
    val filing = Filing(state, disk, Health(state.program), timeControl, messages, turner::to)
    val events = Events(state, reach, jumps, market, traffic, days, careers, mining, desk, radio, capsule)

    /** Somebody was taken to prison. */
    val isOver get() = events.isOver || desk.isOver

    init {
        state.sounds = sounds
        state.world.heard = { effect, loudness -> state.sounds.loud(effect, loudness) }
        radio.choose = desk::choose
        turner.whenClosed(Desk.MODULE, desk::close)
        turner.whenClosed(StatusBook.MODULE, status::close)
        turner.whenClosed(Filing.MODULE, filing::close)
        filing.view = ::view
        endings.lost = stages
        endings.wrecked = mining
        orders.atHand = AtHand(::atHand)
        stages.jumps = jumps
        orders.jumps = jumps
        contact.hurts = Hurts(damage::hurt)
        state.events = events::send
        state.offences = { number, station -> police.note(number, station) }
    }

    /** el2m03:0d55, the key F1: the view opens; when it is open already the next one. */
    fun view() {
        if (state.panel.screen == Middle.VIEW) return helm.nextView()
        turner.to(Middle.VIEW)
        middle.asBefore()
        state.cockpit.scene = 0xFF
        state.cockpit.isLive = true
    }

    /** el2m03:4159, the key D: the mining machine beside us, one of ours on board, or else the camera. */
    private fun atHand() {
        if (state.notes.isMachineNear) mining.load()
        else if (state.notes.machinesAboard != 0 && state.world.state == Doing.LANDED) mining.setDown()
        else if (state.ship.fitted and CAMERA != 0) missions.photograph()
    }

    /** With a game that was loaded. */
    fun goOn() {
        filing.goOn()
        messages.asLoaded()
    }

    private companion object {
        const val CAMERA = 4
    }
}
