package dev.pelotasplus.frontier.rules.own

import dev.pelotasplus.frontier.galaxy.SpaceObject
import dev.pelotasplus.frontier.rules.*

/** el2m03:0b80: the ship with which a game begins, and the one that is given for a capsule. */
class NewShip(private val state: State) {
    /** [like] tells its place and all else that is not made anew. There is always room: for a game that begins, and where a capsule was. */
    fun make(like: SpaceObject, model: Int, plate: Int): SpaceObject {
        val cockpit = state.cockpit
        val world = state.world
        val ship = checkNotNull(state.add(0x4F, like, model))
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
        state.career.reputation = 0
        for (side in 0..2) state.law.records[side] = 0
        cockpit.warning = 0
        cockpit.mayGo = 0
        world.look = 0
        world.ship = ship.number
        ship.mover = 3
        world.stageLeft = -1
        cockpit.served = world.day - 1
        cockpit.driveServed = world.day - 1
        cockpit.partsAge = 500
        cockpit.driveAge = 500
        val seed = 0x4A0D * plate
        ship.seed = seed.rotateLeft(16)
        (state.names.of(PLATE, seed) + 0).copyInto(ship.bytes, 0xF6)
        return ship
    }

    companion object {
        /** The kind of name that a registration is. */
        const val PLATE = 15
    }
}
