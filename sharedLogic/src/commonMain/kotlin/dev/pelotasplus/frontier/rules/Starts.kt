package dev.pelotasplus.frontier.rules

import dev.pelotasplus.frontier.data.Program
import dev.pelotasplus.frontier.draw.Colours
import dev.pelotasplus.frontier.draw.view.Scenery
import dev.pelotasplus.frontier.draw.view.World
import dev.pelotasplus.frontier.galaxy.Orbits
import dev.pelotasplus.frontier.galaxy.SpaceObject
import dev.pelotasplus.frontier.galaxy.StarNumber
import dev.pelotasplus.frontier.galaxy.SystemBuilder
import dev.pelotasplus.frontier.galaxy.Systems
import dev.pelotasplus.frontier.galaxy.takeModel
import dev.pelotasplus.frontier.numbers.Dice
import dev.pelotasplus.frontier.numbers.Moment
import dev.pelotasplus.frontier.rules.flight.Contact
import dev.pelotasplus.frontier.rules.flight.Laws
import dev.pelotasplus.frontier.rules.ships.Berths

/** The starts of a game (el2m03:0895): the system, and our ship in its port. The ships of others come with later steps. */
class Starts(private val program: Program, private val scenery: Scenery) {
    val orbits = Orbits(program, scenery.numbers)
    private val systems = with(scenery) { Systems(galaxy, SystemBuilder(program, numbers, names)) }
    private val template = program["el2m03"].copy(0xA3, SpaceObject.SIZE)

    /**
     * What is different: the [star], our model, the [plate]'s seed, what our ship is in the space of, its port, and what is fitted;
     * then how much room that takes, the [hydrogen] in the hold, how far the ship goes with it, and its [shield].
     */
    internal class Start(
        val star: StarNumber, val model: Int, val plate: Int, val space: Int, val port: Int, val drive: Int, val gun: Int, val missiles: Int,
        val equipment: Int, val fuel: Int, val taken: Int, val hydrogen: Int, val range: Int, val shield: Int,
    )

    /** 1 Ross 154, 2 Mars, 3 Lave, each on the first day of the year 3200 at noon. */
    fun world(start: Int, colours: Colours = Colours(), dice: Dice = Dice()): World {
        val s = requireNotNull(STARTS[start]) { "No start $start" }
        val things = Array(SLOTS) { SpaceObject(ByteArray(SpaceObject.SIZE), it, 0) }
        for (body in orbits.objects(checkNotNull(systems.at(s.star)), NOON)) things[body.slot] = body
        val slot = things.indices.last { things[it].flag == 0 }
        val ship = ship(s, slot)
        things[slot] = ship
        val world = World(things, colours, dice)
        return world.apply {
            this.ship = slot
            clock = NOON.fraction
            day = NOON.day
            listTop = LIST_TOP
            outsideUp = 0x200
            outsideDistance = 0xFF40
            outsideTurns = true
            stageLeft = -1
            sky = true
            station = things[s.port]
            if (s.space == s.port) {
                state = IN_THE_HALL
                ship.flag = 0x4B
                things[s.port].put8(BERTHS, slot)
            } else {
                state = IN_THE_PORT
                pad = intoPort(world, ship, things[s.port])
            }
        }
    }

    /** el2m03:0b80: the ship as it is made, with its number plate. */
    private fun ship(s: Start, slot: Int) = SpaceObject(template.copyOf(), slot, 0x4F).also {
        it.put8(0x5D, slot)
        it.put32(0x7E, NOON.fraction)
        it.put32(0x82, NOON.day)
        takeModel(program, it, s.model)
        it.put8(0xEC, 0xFF)
        it.put8(0x5F, 0)
        it.put8(0x5E, 3)
        it.put16(0xEA, 0)
        val seed = 0x4A0D * s.plate
        it.put32(0x76, seed.rotateLeft(16))
        (scenery.names.of(PLATE, seed) + 0).copyInto(it.bytes, 0xF6)
        it.put8(0xA6, s.drive)
        it.put8(0xA8, s.gun)
        it.put32(0xAC, s.missiles)
        it.put32(0x9E, s.equipment)
        it.put32(0xF2, s.fuel)
        it.put8(0x44, s.space)
        it.put8(0x45, 0xFF)
        it.put8(0xD3, DOCKED)
    }

    /** el2m03:0a4d: into a free berth, never number 1, and down onto the ground. The number of the berth. */
    private fun intoPort(world: World, ship: SpaceObject, port: SpaceObject): Int {
        ship.put16s(0, port.axes)
        port.put8(BERTHS + 1, 0xFF)
        val state = State(program, world)
        val berths = Berths(state)
        val berth = checkNotNull(berths.take(port, ship.slot))
        port.put8(BERTHS + 1, 0)
        val away = berths.place(port, berth)
        ship.putPlaces(0x2C, LongArray(3) { port.place[it] + away[it] })
        Contact(state, Laws(state)).touching(ship, isHard = false)
        return berth
    }

    internal companion object {
        const val SLOTS = 115
        const val PLATE = 15
        const val DOCKED = 0x84
        const val BERTHS = 0xA6
        const val IN_THE_PORT = 0x60
        const val IN_THE_HALL = 0x54
        const val LIST_TOP = 0x0E
        val NOON = Moment(0x11D5A0, Int.MIN_VALUE)
        val STARTS = mapOf(
            1 to Start(StarNumber(0xA925C5C1.toInt()), 0x20, 0xDE27, 0x6F, 0x6E, 2, 0x88, 0x8282, 0x40240000, 0x20000000, 0x10, 1, 0x320, 0),
            2 to Start(StarNumber(0xA925C600.toInt()), 0x20, 0x4A0D, 0x60, 0x5F, 1, 0xA1, 0x82820000.toInt(), 0x40000000, 0x40000000, 0x0C, 0, 0, 0),
            3 to Start(StarNumber(0xA8F5C540.toInt()), 0x34, 0x941A, 0x70, 0x70, 3, 0x88, 0x82828282.toInt(), 0x40000, 0x40000000, 0x1F, 4, 0x320, 0x1F4),
        )
    }
}
