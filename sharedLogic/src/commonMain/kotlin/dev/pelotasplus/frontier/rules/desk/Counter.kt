package dev.pelotasplus.frontier.rules.desk

import dev.pelotasplus.frontier.draw.view.World
import dev.pelotasplus.frontier.galaxy.SpaceObject
import dev.pelotasplus.frontier.rules.*
import dev.pelotasplus.frontier.rules.trade.Boards
import dev.pelotasplus.frontier.texts.Argument
import dev.pelotasplus.frontier.texts.Values

/** A routine that a row leads to: the row, whether its second word was chosen (Sell, Remove, View), and its number. */
fun interface Talk {
    fun chosen(row: Row, isSecond: Boolean, n: Int)
}

/** What all talks at the desk do: rows, a face, and what is said below the page. */
class Counter(val state: State) {
    val words = state.desk
    val rows = Rows(state)

    /** The game is over: somebody was taken to prison. */
    var isOver = false

    /** The port we are in. */
    val here: SpaceObject get() = checkNotNull(state.world.station)

    /** Its seed, turned: everybody who works there has a face of his own. */
    fun seed(turns: Int) = here.i32(0x76).rotateLeft(turns)

    /** el2m12:0fc5: a line below the page. A number that points to a name stands for it. */
    fun tell(text: Int, a: Int? = null, b: Int? = null, c: Int? = null, d: Int? = null, e: Argument? = null) {
        state.said.addLast(Said(text, true, Values(a, b, c, d?.let(state::argument), e)))
    }

    /** el2m12:42c9: what we said, and the reply. */
    fun answer(row: Row, reply: Int, a: Int = row.a, c: Int = row.c, d: Int = row.who) = tell(ANSWER, a, row.text, c, d, Argument(reply))

    /** The lower half of a value of the talk; the original leaves the upper one as it was. */
    internal fun keep(k: Int, value: Int) { words.talk[k] = words.talk[k] and 0xFFFF.inv() or (value and 0xFFFF) }

    /** el2m12:445b: an advertisement that was answered; its place stays empty and is still counted. */
    fun gone(line: Int) = port.put16((words.port + Boards.LIST + Boards.SIZE * line and 0xFFFF) - words.port, 0)

    fun show(seed: Int, kind: Int, title: Int? = null, wait: Int = LONG_WAIT) {
        words.face = seed
        words.faceKind = kind
        words.faceIn = wait
        title?.let { words.title = it }
    }

    /** el2m12:4443: only one thing is left to do. */
    fun hangUp() {
        rows.clear()
        rows.add(HANG_UP)
        words.page = Desk.ANSWERS
    }

    /** el2m07:15a4: the market of a port; for one that is not in the list what lies behind the first unused record. */
    fun recordOf(station: SpaceObject): Port =
        state.ports.at((0..state.ports.count).firstOrNull { state.ports.slot(it) == station.number } ?: (state.ports.count + 1))

    /** Of the one we are in. */
    fun record(): Port = recordOf(here).also { words.port = it.at }

    /** The one that was looked up last. */
    val port get() = Port(state.world.data, words.port)

    /** A pointer to a thing, or to its name. */
    fun pointer(thing: SpaceObject, at: Int = 0) = World.pointerTo(thing.slot) + at

    companion object {
        const val LONG_WAIT = 0x8000
        const val NAME = 0xF6
        const val HANG_UP = 0x983E
        private const val ANSWER = 0x9916
    }
}
