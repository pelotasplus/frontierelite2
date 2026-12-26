package dev.pelotasplus.frontier.rules.files

import dev.pelotasplus.frontier.audio.Tune
import dev.pelotasplus.frontier.data.Program
import dev.pelotasplus.frontier.data.SaveFile
import dev.pelotasplus.frontier.draw.model.ModelTable
import dev.pelotasplus.frontier.draw.view.Look
import dev.pelotasplus.frontier.galaxy.SpaceObject
import dev.pelotasplus.frontier.numbers.s16
import dev.pelotasplus.frontier.rules.*
import dev.pelotasplus.frontier.rules.careers.Missions
import dev.pelotasplus.frontier.rules.own.Messages
import dev.pelotasplus.frontier.rules.own.Middle
import dev.pelotasplus.frontier.rules.ships.Berths
import dev.pelotasplus.frontier.rules.ships.Damage
import dev.pelotasplus.frontier.rules.trade.Boards
import dev.pelotasplus.frontier.rules.trade.Machines
import dev.pelotasplus.frontier.rules.trade.OfferList
import dev.pelotasplus.frontier.rules.trade.Yard
import dev.pelotasplus.frontier.rules.travel.Traffic
import dev.pelotasplus.frontier.texts.Argument
import dev.pelotasplus.frontier.texts.Font
import dev.pelotasplus.frontier.texts.Values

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
        for (questions in listOf(::slots, ::ourShip, ::things, ::detail, ::lists, ::carried, ::offered)) if (first == null) questions()
    }

    private fun things() {
        for (thing in state.things) if (thing.flag != 0) {
            fun must(isGood: Boolean, at: String) = must(isGood) { "thing ${thing.slot} + $at" }
            must(state.shapes.has(ModelTable.GAME, thing.model) || thing.model == 0 && thing.flag and SEEN == 0, "5ah: model ${thing.model}")
            must(isSlot(thing.parent) && (thing.parent == 0 || state.things[thing.parent].flag != 0), "44h: counted from ${thing.parent}")
            must(thing.bytes.drop(NAME).take(NAME_SIZE).any { it.toInt() == 0 }, "f6h: a name without an end")
            must(thing.name.all { it.toInt() and 0xFF in LETTERS }, "f6h: a name that can not be written")
            if (thing.mover == ANOTHERS || thing.mover == OURS) must(thing.drive < DRIVES, "a6h: the drive ${thing.drive}")
            if (thing.mover == ANOTHERS || thing.mover == OURS) must(thing.number == thing.slot, "5dh: it takes itself for ${thing.number}")
            must(isInTheOpen(thing), "44h: counted from itself")
            if (thing.mover == ANOTHERS || thing.mover == OURS) must(isSlot(thing.goal) && isSlot(thing.goalInTheEnd), "d2h: it flies to ${thing.goal} and ${thing.goalInTheEnd}")
            must(thing.mover != OURS || thing.slot == world.ship, "5eh: a second ship of ours")
            must(thing.mover == A_BODY || thing.flag and HAS_SPACE == 0, "flag: only a body has a space around it")
            // A ship that is a cloud now: it arrives, or it comes along when we jump.
            val isHidden = thing.mover == ANOTHERS && (thing.order == Order.ARRIVE || thing.model == Traffic.CLOUD)
            if (isHidden && (thing.order == Order.ARRIVE || thing.owner == Traffic.FOLLOWS || thing.s16(IS_ON_ITS_WAY) < 0)) {
                must(state.shapes.has(ModelTable.GAME, thing.kindBefore), "bah: becomes the model ${thing.kindBefore}")
            }
            if ((thing.mover == ANOTHERS || thing.mover == OURS) && (isShip(thing.model) || isHidden && isShip(thing.kindBefore))) {
                must(isGun(thing.u8(GUNS + 1)), "a8h: the gun ${thing.u8(GUNS + 1)}")
                for (n in 0..<PYLONS) must(thing.u8(FIRST_PYLON + n) and 7 < ARMS, "ach: ${thing.u8(FIRST_PYLON + n)} at the pylon ${n + 1}")
            }
            if (thing.mover == ANOTHERS && isAMissiles(thing.order)) must(isMissile(thing.model), "5ah: the model ${thing.model} flies as a missile")
            if (isHidden && isAMissiles(thing.orderThen)) must(isMissile(thing.kindBefore), "bah: the model ${thing.kindBefore} will fly as a missile")
            if (thing.traits and Trait.STATION != 0 && first == null) must(state.shapes[ModelTable.GAME, thing.model].head.hull != null, "5ah: a station ${thing.model} without a hull")
            if (thing.traits and Trait.STATION != 0) must(thing.u16(Berths.LAST) < BERTHS, "a4h: ${thing.u16(Berths.LAST)} berths")
        }
    }

    private fun ourShip() {
        must(world.state <= Doing.UP && world.state % 4 == 0) { "DS:2075: state ${world.state}" }
        if (!isSlot(world.ship)) return must(false) { "DS:2053: our ship is ${world.ship}" }
        must(state.ship.flag != 0 && state.ship.mover == OURS) { "${world.ship} + 5eh: not our ship" }
        must(isShip(state.ship.model)) { "${world.ship} + 5ah: ours is no ship" }
        if (first != null) return
        val guns = state.ship.u8(GUNS)
        must(guns <= MOST_GUNS && (1..MOST_GUNS).all { isGun(state.ship.u8(GUNS + it)) }) { "${world.ship} + a7h: $guns guns" }
        for (n in 0..<SIDES) must(state.status.offences[n] and 0xFFFF < 1 shl OFFENCES) { "DS:516f: offences ${state.status.offences[n]}" }
        must(state.career.permits ushr PERMITS == 0) { "DS:515f: permits ${state.career.permits}" }
        for (name in listOf(state.career.name, state.career.shouted)) must(name.all { it.toInt() and 0xFF in LETTERS }) { "DS:2109: a name that can not be written" }
        must(world.state !in AT_A_PORT || state.things[state.cockpit.portSlot].let { it.flag != 0 && it.traits and Trait.STATION != 0 }) { "DS:2055: ${state.cockpit.portSlot} is no port" }
        must(state.cockpit.armed <= PYLONS) { "DS:2054: pylon ${state.cockpit.armed}" }
        if (state.law.isPoliceCalled || state.law.policeOut != 0) {
            must(state.policeStation?.let { it.flag != 0 && it.traits and Trait.STATION != 0 } == true) { "DS:516b: no station sends the police" }
        }
        must(state.files.tune <= Tune.LAST) { "DS:53a3: tune ${state.files.tune}" }
        must(world.look <= Look.OUTSIDE) { "DS:2077: a view ${world.look}" }
    }

    /** How fine the picture is: one of four. */
    private fun detail() = must(Switches.DETAILS.any { it.contentEquals(world.detail) }) { "DS:1fd1: detail ${world.detail.toList()}" }

    private fun slots() {
        must(isSlot(world.target)) { "DS:2079: aims at ${world.target}" }
        must(isSlot(state.cockpit.portSlot)) { "DS:2055: at the port ${state.cockpit.portSlot}" }
        must(isSlot(state.here.town)) { "DS:2131: near the town ${state.here.town}" }
        must(isSlot(state.cockpit.speaker)) { "DS:2091: ${state.cockpit.speaker} speaks" }
        must(isSlot(state.orbitMap.middle)) { "DS:21e3: ${state.orbitMap.middle} in the middle" }
        must(isSlot(state.notes.machineNear)) { "DS:539b: the machine ${state.notes.machineNear} beside us" }
        must(isSlot(state.travel.orbitMapBody)) { "DS:2204: body ${state.travel.orbitMapBody}" }
    }

    private fun lists() {
        must(state.ports.count in 0..PortList.MOST) { "DS:2247: ${state.ports.count} ports" }
        if (first == null) for (port in state.ports.all) {
            must(isSlot(port.slot)) { "a port at ${port.slot}" }
            goods(port)
        }
        must(state.law.allegiance < SIDES) { "DS:2243: allegiance ${state.law.allegiance}" }
        must(state.contracts.count in 0..Contracts.MOST) { "DS:4fe1: ${state.contracts.count} contracts" }
        must(state.cockpit.hands <= StatusWords.MOST_HANDS) { "DS:50e1: ${state.cockpit.hands} hands" }
        must(state.status.clients <= StatusWords.MOST_CLIENTS) { "DS:4bff: ${state.status.clients} passengers and parcels" }
        val machines = Machines(state).count
        must(machines <= Machines.MOST) { "DS:518f: $machines machines" }
        must(state.notes.machinesAboard <= machines) { "DS:5191: ${state.notes.machinesAboard} machines aboard" }
        must(Messages(state, Middle(state)).isWhole) { "DS:4b75: messages that wait" }
    }

    /** What the pages about ourselves tell of our contracts and machines. */
    private fun carried() {
        fun isName(name: ByteArray) = name.size < NAME_SIZE && name.all { it.toInt() and 0xFF in LETTERS }
        for (n in 0..<state.contracts.count) {
            must(isName(state.contracts[n].text(Contracts.PLACE))) { "contract $n: a name that can not be written" }
            Missions.trouble(state.contracts[n], state)?.let { must(false) { "contract $n: $it" } }
        }
        val machines = Machines(state)
        for (n in 0..<machines.count) {
            val one = machines[n]
            must(state.texts.isWhole(Machines.DOING + one.u8(Machines.WHICH), Values())) { "machine $n: does ${one.u8(Machines.WHICH)}" }
            must(one.u8(Machines.WHICH) < Machines.GRADES) { "machine $n: digs for ${one.u8(Machines.WHICH)}" }
            must(isSlot(one.u8(Machines.OBJECT))) { "machine $n: is the thing ${one.u8(Machines.OBJECT)}" }
            must(isName(one.text(Machines.NAME))) { "machine $n: a name that can not be written" }
        }
    }

    /** What the forces want. */
    private fun offered() {
        val offers = OfferList(state)
        val all = offers.all
        // Who takes one out looks for a whole 0 at the end, who reads them only for the half of it.
        must(all.size <= OfferList.MOST && offers.numbers[6 * all.size] == 0) { "DS:43a7: offers without an end" }
        for ((n, it) in all.withIndex()) {
            must(it.what and 0xFFFF in (OfferList.ABOUT[it.text] ?: IntRange.EMPTY)) { "offer $n: ${it.text.toString(16)} about ${it.what.toString(16)}" }
            if (first == null) must(state.texts.isWhole(it.text, Values(it.star, it.date, it.pay, state.argument(it.what), Argument(it.person shr 16), starY = it.person))) { "offer $n: ${it.text.toString(16)}" }
        }
    }

    /** What a port has for sale besides goods, and what is on its board. */
    private fun goods(port: Port) {
        val ships = s16(port.shipsForSale)
        val adverts = s16(port.adverts)
        must(ships in 0..SHIPS && adverts in 0..ADVERTS) { "a port at ${port.slot}: $ships ships and $adverts advertisements" }
        if (first != null) return
        for (n in 0..<ships) port.u16(Yard.SHIPS + 4 * n).let { must(isShip(it) && it >= Damage.FIRST_SHIP) { "a port at ${port.slot}: the model $it for sale" } }
        for (n in 0..<adverts) {
            val at = Boards.LIST + Boards.SIZE * n
            val text = port.u16(at)
            val who = Argument(0)
            must(text == 0 || text in Boards.OFFERS && state.texts.isWhole(text, Values(port.i32(at + 8), port.u16(at + 2), port.u16(at + 4), state.argument(port.i32(at + 12)), who))) {
                "a port at ${port.slot}: the advertisement ${text.toString(16)}"
            }
        }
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

    /** Other models have something else where a ship has the numbers it flies by. */
    private fun isShip(model: Int) = model in CAPSULE..Damage.LAST_SHIP && state.isShip(model)

    private fun isAMissiles(order: Int) = order == Order.MISSILE || order == Order.MINE

    private fun isMissile(model: Int) = model in FIRST_MISSILE..LAST_MISSILE && model % 2 == 0

    private fun isGun(code: Int) = code and 0x78 shr 3 < KINDS_OF_GUNS

    private fun isSlot(n: Int) = n in state.things.indices

    private companion object {
        const val SEEN = 8
        const val HAS_SPACE = 0x10
        const val OURS = 3
        /** Below 0 in a cloud: a ship on its way to another star. */
        const val IS_ON_ITS_WAY = 0x74
        const val NAME = 0xF6
        const val NAME_SIZE = 0x14
        const val BERTHS = 8
        const val DRIVES = 15
        const val CAPSULE = 0x12
        const val PYLONS = 8
        const val GUNS = 0xA7
        const val MOST_GUNS = 4
        const val FIRST_PYLON = 0xAC
        /** Kinds of missiles and mines, and their models. */
        const val ARMS = 6
        const val FIRST_MISSILE = 6
        const val LAST_MISSILE = 0x10
        const val KINDS_OF_GUNS = 10
        const val OFFENCES = 11
        const val PERMITS = 15
        /** Of one port. */
        const val SHIPS = 14
        const val ADVERTS = (0x19E - Boards.LIST) / Boards.SIZE
        /** Who can have a system: the Empire, the Federation or nobody. */
        const val SIDES = 3
        val LETTERS = Font.FIRST..<Font.FIRST + Font.CHARACTERS
        /** Where the rules ask the port something. */
        val AT_A_PORT = setOf(Doing.CLEARED, Doing.TO_PAD, Doing.TO_GATE, Doing.BESIDE, Doing.IN_DOCK, Doing.BERTHED, Doing.IN_BERTH) +
            (Doing.FIRST_STAGE..Doing.LAST_STAGE step 4)
    }
}
