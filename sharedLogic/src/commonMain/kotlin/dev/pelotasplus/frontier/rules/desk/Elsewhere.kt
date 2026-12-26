package dev.pelotasplus.frontier.rules.desk

import dev.pelotasplus.frontier.draw.view.World
import dev.pelotasplus.frontier.galaxy.*
import dev.pelotasplus.frontier.numbers.Moment
import dev.pelotasplus.frontier.rules.*
import dev.pelotasplus.frontier.texts.Argument

/**
 * What a contract is about, in a system where we are not. ORIGINAL BUG: what is counted at DS:202d is of that system from now on, as if we
 * were there.
 */
internal class Elsewhere(private val state: State, private val systems: Systems, private val orbits: Orbits) {
    /** What was found last. */
    var target: SpaceObject? = null
        private set

    /** Its name for a text, by the place it has among the things of the maps. */
    val name: Argument get() = target?.let { Argument(World.pointerTo(it.slot) + MAPS + Counter.NAME, it.name) } ?: Argument(0, ByteArray(0))

    /** el2m12:2ab3 and 2c0b: any port of the system, by the victim's number. */
    fun port(star: Int, seed: Int): SpaceObject? = search(star) { things ->
        val many = state.system.ports.toByte().toInt()
        if (many == 0) return@search null
        var left = ((many and 0xFFFF).toUInt() * (seed and 0xFFFF).toUInt() shr 16).toInt() and 0xFF
        var found: SpaceObject? = null
        for (thing in things) if (thing.traits and Trait.STATION != 0) {
            left = left - 1 and 0xFF
            if (left and 0x80 != 0) {
                found = thing
                left = 0x7F
            }
        }
        state.system.ports = left
        found.also(::keep)
    }

    /** el2m12:38d6: what is to be photographed or destroyed: the first base, or a later one when two bits of the [seed] say so. */
    fun base(star: Int, seed: Int): SpaceObject? = search(star) { things ->
        var found: SpaceObject? = null
        var bits = seed
        fun next(): Boolean {
            bits = bits.rotateRight(1)
            return bits < 0
        }
        for (thing in things) if (thing.model in BASES && (found == null || next() && next())) found = thing
        found.also(::keep)
    }

    private fun search(star: Int, choose: (List<SpaceObject>) -> SpaceObject?): SpaceObject? {
        target = null
        state.listOfThings = MAPS
        val system = systems.at(StarNumber(star), Leftovers(state = state.system.kept())) ?: return null
        state.system.keep(system)
        val things = orbits.objects(system, Moment(state.world.day, state.world.clock)).filter { it.flag and State.PASSING == 0 }
        return choose(things.sortedByDescending { it.slot }).also { target = it }
    }

    /** Where there is no port at all, the one of the last search stays. */
    private fun keep(thing: SpaceObject?) { state.desk.targetPort = thing?.slot ?: 0 }

    private companion object {
        val BASES = setOf(0x7E, 0x80, 0x82)
        /** The list of the maps' things. */
        const val MAPS = 0x214B0004
    }
}
