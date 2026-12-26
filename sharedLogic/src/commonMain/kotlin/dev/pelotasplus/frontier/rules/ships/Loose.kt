package dev.pelotasplus.frontier.rules.ships

import dev.pelotasplus.frontier.audio.Effect
import dev.pelotasplus.frontier.galaxy.SpaceObject
import dev.pelotasplus.frontier.rules.*
import dev.pelotasplus.frontier.rules.flight.Contact
import dev.pelotasplus.frontier.rules.flight.Laws
import dev.pelotasplus.frontier.texts.Values

/** What nobody steers: smoke, dust, stones, tufts on the ground, the cloud of an end, and cargo. */
class Loose(private val state: State, private val laws: Laws, private val contact: Contact, private val upkeep: Upkeep, private val endings: Endings) {
    /** DS:518d: how many stones there are about, and DS:518e: how many there may be. */
    internal var stones by state.data.u8(0x518D)
    internal var mostStones by state.data.u8(0x518E)

    internal fun spin(thing: SpaceObject, across: Int, up: Int) = thing.put16s(0, state.numbers.spun(across and 0xFFFF, up and 0xFFFF))

    /** By chance; it takes two numbers of the dice at once. */
    internal fun spin(thing: SpaceObject) = state.dice.raw().let { spin(thing, it, state.dice.second) }

    /** main:213e, slot 009c: one puff, half of the times unless it [isSure]. */
    internal fun smoke(from: SpaceObject, place: LongArray, isSure: Boolean = false, larger: Int = 0) {
        if (state.time.pace == 0 || !isSure && state.dice.raw() < 0) return
        val puff = state.add(0x29, from, PUFF) ?: return
        puff.putPlaces(0x2C, place)
        puff.mover = ANOTHERS
        puff.order = Order.SMOKE
        val a = state.dice.raw()
        puff.put16(0x7A, a or 0x8000)
        spin(puff, a, state.dice.second)
        puff.larger += larger
    }

    // ------------------------------------------------------- now and then

    internal fun think(thing: SpaceObject, units: Int) {
        when (thing.order) {
            Order.TUFT -> if (thing.farness >= 0x0F) state.remove(thing)
            Order.STONE -> if (thing.farness >= 0x10) {
                stones--
                endings.vanish(thing)
            }
            Order.DUST -> thinkDust(thing, units)
            Order.THROWN_OUT -> {
                val left = thing.burns - 1
                thing.burns = left
                if (left and 0x8000 != 0) thing.order = Order.DRIFTING
            }
            Order.DRIFTING -> {
                upkeep.common(thing, units)
                if (thing.farness >= 0x0D) endings.vanish(thing)
            }
        }
    }

    private fun thinkDust(dust: SpaceObject, units: Int) {
        if (dust.restsLeft == 0 && dust.farness <= 0x14) {
            dust.age += units shl 8
            if (dust.age.toUInt() < state.time.pace.toUInt()) return
        }
        state.remove(dust)
    }

    // -------------------------------------------------------- every pass

    internal fun pass(thing: SpaceObject, step: Long) {
        when (thing.order) {
            Order.SMOKE -> if (fades(thing, 15) && thing.farness > 0x0D) state.remove(thing)
            Order.STONE -> {
                fun turned(at: Int) = state.now.toInt() shl (thing.u16(at) and 7) + 6 ushr 16
                spin(thing, turned(0x76) + thing.u16(0x78), turned(0x78) + thing.u16(0x76))
            }
            Order.BURST -> if (fades(thing, 14)) {
                if (thing.u16(0x7A) in 0xBC00..<0xC800) smoke(thing, thing.place, larger = 2)
                laws.move(thing, step)
            }
            Order.THROWN_OUT -> {
                smoke(thing, thing.place, larger = -1)
                drifts(thing, step)
            }
            Order.DRIFTING -> drifts(thing, step)
        }
    }

    /** Whether something is left of it. */
    private fun fades(thing: SpaceObject, shift: Int): Boolean {
        val left = thing.fading.toUInt().toLong() - (state.world.step shl shift).toUInt().toLong()
        thing.fading = left.toInt()
        if (left < 0) state.remove(thing)
        return left >= 0
    }

    /** el2m11:103a: whatever touches it, it is gone; only we leave it there when there is no room. */
    private fun drifts(thing: SpaceObject, step: Long) {
        laws.move(thing, step)
        laws.gravity(thing, state.world.step)
        val touch = contact.touching(thing, isHard = true)
        if (touch.bits and TOUCHED == 0) return
        if (touch.other === state.ship && !isTakenIn(thing)) return
        endings.vanish(thing)
    }

    /** Cargo into the hold; ORIGINAL BUG: anything else that drifts, our old ship too, becomes a dummy mine on a free pylon. */
    private fun isTakenIn(thing: SpaceObject): Boolean {
        val hold = state.hold
        if (hold.used >= hold.room) return false
        if (thing.model == CARGO) {
            state.say(TAKEN_IN, values = Values(a = Damage.GOODS + thing.u16(0x74)))
            state.sounds.effect(Effect.LOADED)
            hold.used++
            hold.add(thing.u16(0x74), 1)
            state.events(CARGO_CAME, thing)
            return true
        }
        val ours = state.ourShip ?: return false
        val pylon = (state.flightWord(ours.model, 0x12) - 1 downTo 0).firstOrNull { ours.u8(PYLONS + it) == 0 } ?: return false
        ours.put8(PYLONS + pylon, DUMMY_MINE)
        hold.room--
        return true
    }

    internal companion object {
        const val PUFF = 0xC2
        const val CARGO = 0xB8
        private const val TOUCHED = 0x10
        private const val TAKEN_IN = 0x98EE
        private const val CARGO_CAME = 0x16
        private const val PYLONS = 0xAC
        private const val DUMMY_MINE = 0xC0
    }
}
