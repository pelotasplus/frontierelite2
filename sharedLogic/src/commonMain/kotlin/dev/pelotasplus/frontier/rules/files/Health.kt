package dev.pelotasplus.frontier.rules.files

import dev.pelotasplus.frontier.data.Program
import dev.pelotasplus.frontier.data.SaveFile
import dev.pelotasplus.frontier.draw.model.ModelTable
import dev.pelotasplus.frontier.draw.view.Look
import dev.pelotasplus.frontier.galaxy.SpaceObject
import dev.pelotasplus.frontier.rules.*
import dev.pelotasplus.frontier.rules.own.Messages
import dev.pelotasplus.frontier.rules.own.Middle
import dev.pelotasplus.frontier.rules.ships.Berths
import dev.pelotasplus.frontier.rules.trade.Machines

/**
 * Whether a saved game that can be read can also be played. The original asks nothing and goes wrong anywhere in its memory; here such a
 * file is refused. Each question is about what would lead us out of a table.
 */
class Health(private val program: Program) {
    fun isGood(save: SaveFile): Boolean = trouble(save) == null

    /** What is wrong with it, for the tests. */
    fun trouble(save: SaveFile): String? = Questions(State.of(program).apply { take(save) }).run {
        ask()
        first
    }
}

private class Questions(private val state: State) {
    var first: String? = null
        private set
    private val world = state.world

    private fun must(isGood: Boolean, what: () -> String) { if (!isGood && first == null) first = what() }

    fun ask() {
        for (questions in listOf(::ourShip, ::things, ::detail, ::slots, ::lists)) if (first == null) questions()
    }

    private fun things() {
        for (thing in state.things) if (thing.flag != 0) {
            fun must(isGood: Boolean, at: String) = must(isGood) { "thing ${thing.slot} + $at" }
            must(state.shapes.has(ModelTable.GAME, thing.model) || thing.model == 0 && thing.flag and SEEN == 0, "5ah: model ${thing.model}")
            must(isSlot(thing.parent), "44h: counted from ${thing.parent}")
            must(thing.bytes.drop(NAME).take(NAME_SIZE).any { it.toInt() == 0 }, "f6h: a name without an end")
            must(isInTheOpen(thing), "44h: counted from itself")
            if (thing.mover == ANOTHERS || thing.mover == OURS) must(isSlot(thing.goal) && isSlot(thing.goalInTheEnd), "d2h: it flies to ${thing.goal} and ${thing.goalInTheEnd}")
            must(thing.mover != OURS || thing.slot == world.ship, "5eh: a second ship of ours")
            must(thing.mover == A_BODY || thing.flag and HAS_SPACE == 0, "flag: only a body has a space around it")
            if (thing.mover == ANOTHERS && thing.order == Order.ARRIVE) {
                must(state.shapes.has(ModelTable.GAME, thing.kindBefore), "bah: becomes the model ${thing.kindBefore}")
            }
            if (thing.traits and Trait.STATION != 0) must(thing.u16(Berths.LAST) < BERTHS, "a4h: ${thing.u16(Berths.LAST)} berths")
        }
    }

    private fun ourShip() {
        must(world.state <= Doing.UP && world.state % 4 == 0) { "DS:2075: state ${world.state}" }
        if (!isSlot(world.ship)) return must(false) { "DS:2053: our ship is ${world.ship}" }
        must(state.ship.flag != 0 && state.ship.mover == OURS) { "${world.ship} + 5eh: not our ship" }
        must(state.ourShip == state.ship) { "DS:2057: our ship is another" }
        must(world.station != null || world.state !in AT_A_PORT) { "DS:205b: no port" }
        must(world.look <= Look.OUTSIDE) { "DS:2077: a view ${world.look}" }
    }

    /** How fine the picture is: one of four. */
    private fun detail() = must(DETAILS.any { it.contentEquals(world.detail) }) { "DS:1fd1: detail ${world.detail.toList()}" }

    private fun slots() {
        must(isSlot(world.target)) { "DS:2079: aims at ${world.target}" }
        must(isSlot(state.cockpit.portSlot)) { "DS:2055: at the port ${state.cockpit.portSlot}" }
        must(isSlot(state.here.town)) { "DS:2131: near the town ${state.here.town}" }
        must(isSlot(state.cockpit.speaker)) { "DS:2091: ${state.cockpit.speaker} speaks" }
        must(isSlot(state.orbitMap.middle)) { "DS:21e3: ${state.orbitMap.middle} in the middle" }
        must(isSlot(state.travel.orbitMapBody)) { "DS:2204: body ${state.travel.orbitMapBody}" }
    }

    private fun lists() {
        must(state.ports.count in 0..PortList.MOST) { "DS:2247: ${state.ports.count} ports" }
        if (first == null) for (port in state.ports.all) must(isSlot(port.slot)) { "a port at ${port.slot}" }
        must(state.contracts.count in 0..Contracts.MOST) { "DS:4fe1: ${state.contracts.count} contracts" }
        must(state.cockpit.hands <= StatusWords.MOST_HANDS) { "DS:50e1: ${state.cockpit.hands} hands" }
        must(state.status.clients <= StatusWords.MOST_CLIENTS) { "DS:4bff: ${state.status.clients} passengers and parcels" }
        val machines = Machines(state).count
        must(machines <= Machines.MOST) { "DS:518f: $machines machines" }
        must(state.notes.machinesAboard <= machines) { "DS:5191: ${state.notes.machinesAboard} machines aboard" }
        must(Messages(state, Middle(state)).isWhole) { "DS:4b75: messages that wait" }
    }

    /** What it is counted from is counted from something else, and so on up to the middle of all. */
    private fun isInTheOpen(thing: SpaceObject): Boolean {
        var at = thing.parent
        repeat(state.things.size) {
            if (at == 0) return true
            if (!isSlot(at)) return false
            at = state.things[at].parent
        }
        return false
    }

    private fun isSlot(n: Int) = n in state.things.indices

    private companion object {
        val DETAILS = listOf(intArrayOf(-2, -4, 0x4200), intArrayOf(-1, -2, 0x4100), intArrayOf(0, 0, 0x4030), intArrayOf(1, 2, 0))
        const val SEEN = 8
        const val HAS_SPACE = 0x10
        const val OURS = 3
        const val NAME = 0xF6
        const val NAME_SIZE = 0x14
        const val BERTHS = 8
        /** Where the rules ask the port something. */
        val AT_A_PORT = setOf(Doing.CLEARED, Doing.TO_PAD, Doing.TO_GATE, Doing.BESIDE, Doing.IN_DOCK, Doing.BERTHED, Doing.IN_BERTH) +
            (Doing.FIRST_STAGE..Doing.LAST_STAGE step 4)
    }
}
