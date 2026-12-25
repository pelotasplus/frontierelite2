package dev.pelotasplus.frontier.game

import dev.pelotasplus.frontier.galaxy.Facts
import dev.pelotasplus.frontier.galaxy.Place
import dev.pelotasplus.frontier.galaxy.SpaceObject
import dev.pelotasplus.frontier.rules.*

/** A new game (main:0c63): entry 0 of each module, one after the other. */
class NewGame(private val rules: Rules) {
    private val state = rules.state
    private val world = state.world
    private val data = world.data

    private fun put8(at: Int, value: Int) { data[at] = value.toByte() }
    private fun put16(at: Int, value: Int) { put8(at, value); put8(at + 1, value shr 8) }
    private fun put32(at: Int, value: Int) { put16(at, value); put16(at + 2, value shr 16) }
    private fun clear(vararg places: IntRange) { for (place in places) data.fill(0, place.first, place.last + 1) }

    /** Before any game (el2m10:0bd9): the switches of the page of preferences as they are at first. */
    fun first() {
        world.begin()
        state.program["el2m10"].copy(DEFAULTS, SWITCHES.count()).copyInto(data, SWITCHES.first)
        state.time.set(TimeWords.NORMAL, 0)
        state.law.trust = 0x5555370
        put8(ANSWERED, 0xFF)
    }

    /** The [choice] 1, 2 or 3: Ross 154, Mars or Lave. */
    fun start(choice: Int) {
        val start = checkNotNull(Starts.STARTS[choice]) { "No start $choice" }
        world.dice.a = 0x12345678
        world.dice.b = 0x89ABCDEF.toInt()
        world.clock = Starts.NOON.fraction
        world.day = Starts.NOON.day
        state.time.due = NEVER or (state.time.due and 0xFFFFFFFFL)
        state.time.thoughtAt = 0
        for (n in 0..<MODULES) state.program["el2m" + "$n".padStart(2, '0')].copy(WANTS, 4).copyInto(data, ROWS + 8 * n + 4)
        maps(choice)
        put16(START, choice - 1 shl 8 or 1)
        rules.jumps.newSystem(axis = 0)
        ship(start)
        view()
        panel()
        orbits(start)
        for (i in 0..3) rules.ports.missing[i] = 0
        rules.market.arrive()
        nobody()
        rules.traffic.isNewWeek = false
        rules.traffic.ordinary()
        commander()
    }

    /** el2m02:238e and el2m05:010c: we are at the star of the choice, and it is the goal too. */
    private fun maps(choice: Int) {
        val table = state.program["el2m02"]
        val at = STARS + 20 * (choice - 1)
        val place = Place(table.i32(at), table.i32(at + 4), table.i32(at + 8))
        state.here.x = place.x
        state.here.y = place.y
        state.here.z = place.z
        put32(LOOKED_AT, place.x)
        put32(LOOKED_AT + 4, place.y)
        put32(LOOKED_FROM, 100_000)
        // ORIGINAL BUG: the table gives the three starts the kind of the Sun, so the goal of the other two is told wrong until
        // another star is chosen. The system is a known one and does not mind.
        val star = checkNotNull(rules.scenery.galaxy.facts(checkNotNull(Starts.STARTS[choice]).star))
        val kind = table.u8(at + 16)
        val variant = table.u8(at + 17)
        rules.jumps.choose(
            Facts(star.number, star.name, kind, variant, star.place, star.seed, rules.scenery.galaxy.mass(kind, variant), star.description, star.story, star.population),
        )
        put16(SHOWN_ON_MAP, 0x61)
        put16(ZOOM, 1)
        put8(ZOOM - 1, 0)
    }

    /** el2m03:0895: our ship in its berth. */
    private fun ship(start: Starts.Start) {
        val here = state.here
        clear(0x2076..0x2076, 0x2056..0x2056)
        state.cockpit.pointerBefore = intArrayOf(0, 0x200)
        world.outsideAcross = 0
        world.outsideUp = 0x200
        world.outsideAway = 0xFF400000.toInt()
        here.before = 0
        here.before2 = 0
        here.before3 = 0
        val career = state.career
        career.forFederation = 0
        career.forEmpire = 0
        career.score = 0
        career.permits = 0
        career.money = 1000
        for (i in 0..2) state.law.fines[i] = 0
        val ship = newShip(start)
        state.hold.room -= start.taken
        rules.reach.shown = start.range
        state.hold.goods[Hold.HYDROGEN] = start.hydrogen
        state.hold.used = start.hydrogen
        ship.space = start.space
        ship.turning = 0xFF
        state.cockpit.portSlot = start.port
        val station = state.things[start.port]
        world.station = station
        if (start.space == start.port) {
            state.law.fines[2] = 700_000
            state.law.fines[1] = 700_000
            put16(SHIELDS, start.shield)
            put16(SHIELDS + 2, start.shield)
            station.put8(FIRST_BERTH, ship.number)
            world.pad = 0
            state.cockpit.hasNoBerth = false
            world.state = Doing.BERTHED
            ship.flag = 0x4B
            state.cockpit.height = -1
            return
        }
        rules.berths.town = station.number
        put8(TOWN_READY, 1)
        // From Mars the game begins with the weapons in the middle of the panel.
        if (start.drive == 1) state.loop.waitingKey = MIDDLE
        world.state = Doing.IN_BERTH
        station.bytes.copyInto(ship.bytes, 0, 0, 0x12)
        station.bytes.copyInto(ship.bytes, 0x2C, 0x2C, 0x44)
        station.put8(FIRST_BERTH + 1, 0xFF)
        val berth = checkNotNull(rules.berths.reserve(ship.number, station))
        station.put8(FIRST_BERTH + 1, 0)
        state.cockpit.hasNoBerth = false
        ship.putPlaces(0x2C, LongArray(3) { ship.place[it] + berth.place[it] })
        rules.contact.touching(ship, isHard = false)
    }

    /** el2m03:0b80. */
    private fun newShip(start: Starts.Start): SpaceObject {
        val cockpit = state.cockpit
        val ship = checkNotNull(state.add(0x4F, SpaceObject(state.program["el2m03"].copy(TEMPLATE, SpaceObject.SIZE), 0, 0), start.model))
        ship.owner = 0xFF
        val pushes = ship.pushes
        for (i in 0..5) cockpit.pushes[i] = pushes[i]
        ship.farness = 0
        state.ourShip = ship
        state.hold.empty(ship.room)
        ship.room = 0
        world.target = 0
        cockpit.speaker = 0
        cockpit.speedSet = 0
        cockpit.heat = 0
        cockpit.speed = 0
        clear(0x2119..0x211A, 0x20E7..0x20EC)
        cockpit.warning = 0
        cockpit.mayGo = 0
        world.look = 0
        world.ship = ship.number
        ship.mover = 3
        world.stageLeft = -1
        put32(SERVICED, world.day - 1)
        put32(SERVICED + 4, world.day - 1)
        cockpit.partsAge = 500
        cockpit.driveAge = 500
        val seed = 0x4A0D * start.plate
        ship.seed = seed.rotateLeft(16)
        (state.names.of(Starts.PLATE, seed) + 0).copyInto(ship.bytes, 0xF6)
        ship.drive = start.drive
        ship.put8(0xA8, start.gun)
        ship.put32(0xAC, start.missiles)
        ship.fitted = start.equipment
        ship.tank = start.fuel
        return ship
    }

    /** The view is open (el2m03:0d55). */
    private fun view() {
        put16(SCREEN, VIEW)
        rules.middle.asBefore()
        state.cockpit.scene = 0xFF
        state.cockpit.isLive = true
    }

    /** el2m04:0126. */
    private fun panel() {
        state.panel.owner = 0
        state.panel.isScannerOn = false
        val inks = state.program["el2m04"]
        val colours = generateSequence(INKS) { it + 2 }.map { inks.u8(it) }.takeWhile { it != 0xFF }.toList()
        world.titled = true
        for ((i, colour) in colours.withIndex()) put8(PANEL_COLOURS + i, colour)
    }

    /** The map of the orbits. */
    private fun orbits(start: Starts.Start) {
        put8(ORBIT_SWITCHES, 0)
        put32(ORBIT_TIME, world.clock)
        put32(ORBIT_TIME + 4, world.day)
        state.travel.orbitMapAway = 0x2A7FFF
        state.travel.orbitMapBody = start.space
    }

    /** el2m12:078e, el2m14:1372, el2m17:053f: no page, no message, no fine, no crew, no contract, no machine. */
    private fun nobody() {
        state.law.fine = 0
        state.cockpit.handsWanted = 0
        state.cockpit.hands = 0
        state.contracts.count = 0
        clear(0x464A..0x464A, 0x46CF..0x46D2, 0x3FC..0x3FD, 0x4B75..0x4B76, 0x4BE7..0x4BE8, 0x4BFF..0x4C00, 0x4C1C..0x4C1C, 0x515B..0x515E,
            0x516F..0x5174, 0x518F..0x5192)
    }

    /** el2m10:139e: the name of the player, and the same in capitals, as others say it. */
    private fun commander() {
        val name = state.program["el2m10"].let { from -> generateSequence(COMMANDER) { it + 1 }.map { from.u8(it) }.takeWhile { it != 0 }.toList() } + 0
        for ((i, letter) in name.withIndex()) {
            put8(NAME + i, letter)
            put8(SHOUTED + i, if (letter in 'a'.code..'z'.code) letter - 0x20 else letter)
        }
    }

    private companion object {
        const val DEFAULTS = 0x917
        /** DS:4629: from how fine the picture is to which music there is, a byte each. */
        val SWITCHES = 0x4629..0x4649
        /** DS:219e: 0 after a wrong word of the manual; some advertisements are changed by it. */
        const val ANSWERED = 0x219E
        const val NEVER = -0x100000000L
        const val MODULES = 18
        /** DS:0396: 8 bytes for each module; its own two words come from its head. */
        const val ROWS = 0x396
        const val WANTS = 0x6A
        const val STARS = 0x20F8
        const val START = 0x207F
        /** The maps: where the galactic map looks and from how far, what it shows, and how many squares are a point. */
        const val LOOKED_AT = 0x2147
        const val LOOKED_FROM = 0x214F
        const val SHOWN_ON_MAP = 0x215B
        const val ZOOM = 0x2199
        const val ORBIT_SWITCHES = 0x2203
        const val ORBIT_TIME = 0x2209
        const val TEMPLATE = 0xA3
        const val FIRST_BERTH = 0xA6
        const val TOWN_READY = 0x2132
        /** DS:20e9: what the shields have, and could have. */
        const val SHIELDS = 0x20E9
        /** DS:211f: the days on which the ship was looked after. */
        const val SERVICED = 0x211F
        const val SCREEN = 0x390
        const val VIEW = 3
        const val MIDDLE = 0xF5
        const val INKS = 0xA2
        const val PANEL_COLOURS = 0x8934
        const val COMMANDER = 0xB2D
        const val NAME = 0x55A5
        const val SHOUTED = 0x2109
    }
}
