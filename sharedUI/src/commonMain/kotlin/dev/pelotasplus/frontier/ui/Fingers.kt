package dev.pelotasplus.frontier.ui

import dev.pelotasplus.frontier.draw.Framebuffer
import dev.pelotasplus.frontier.screens.Choice
import kotlin.math.sqrt

/** What is under the fingers, and what they can do there. Places are points of the picture. */
internal interface Table {
    fun choiceAt(x: Int, y: Int): Choice?
    val canTurn: Boolean
    val isAnyTap: Boolean

    /** Where a tap into a view goes. */
    fun aimedAt(x: Int, y: Int): Pair<Int, Int>

    /** One click, whatever else is held; it never fires. */
    fun choose(at: Pair<Int, Int>)

    /** For a choice with a key of its own. */
    fun key(code: Int)

    /** The left button is down there and stays down; null: up. */
    fun press(at: Pair<Int, Int>?)
    fun turn(across: Float, down: Float)
    fun turning(isOn: Boolean)
}

/** Where a finger is that chooses, and what it would choose. */
internal class Under(val x: Int, val y: Int, val choice: Choice?)

/**
 * Makes clicks, turns and presses out of fingers. What a finger is for is settled when it goes down. The left and the right button are
 * never down together because of fingers: that is the original's shot.
 */
internal class Fingers(private val table: Table) {
    private enum class Kind { TAP, CHOOSING, PRESSING, BAR, VIEW, TURNING, NOBODYS }

    private class Finger(var x: Float, var y: Float, var kind: Kind) {
        /** Where it began, or was when its last way was counted. */
        var fromX = x
        var fromY = y
        var choice: Choice? = null

        /** For how many passes it has been on that. */
        var rested = 0
    }

    private val all = LinkedHashMap<Long, Finger>()
    private fun first(vararg kinds: Kind) = all.values.firstOrNull { it.kind in kinds }

    /** For the loupe. */
    val shown: Under? get() = first(Kind.CHOOSING, Kind.PRESSING)?.let { Under(it.x.toInt(), it.y.toInt(), it.choice) }

    fun down(id: Long, x: Float, y: Float) {
        val finger = Finger(x, y, Kind.NOBODYS)
        all[id] = finger
        if (isBeside(x, y)) return
        val choice = table.choiceAt(x.toInt(), y.toInt())
        when {
            table.isAnyTap -> finger.kind = Kind.TAP
            choice != null || !table.canTurn -> {
                if (first(Kind.CHOOSING, Kind.PRESSING, Kind.BAR) != null) return
                finger.choice = choice
                finger.kind = if (choice?.isBar == true && first(Kind.TURNING) == null) Kind.BAR else Kind.CHOOSING
                if (finger.kind == Kind.BAR) table.press(choice!!.place)
            }
            first(Kind.VIEW, Kind.TURNING) == null -> finger.kind = Kind.VIEW
        }
    }

    fun move(id: Long, x: Float, y: Float) {
        val finger = all[id] ?: return
        finger.x = x
        finger.y = y
        when (finger.kind) {
            Kind.CHOOSING -> look(finger)
            Kind.PRESSING -> if (!finger.choice!!.isSame(choiceOf(finger))) letGo(finger)
            Kind.BAR -> finger.choice!!.let { table.press(x.toInt().coerceIn(it.area.left, it.area.right) to it.place.second) }
            Kind.VIEW -> {
                val across = x - finger.fromX
                val down = y - finger.fromY
                val way = sqrt(across * across + down * down)
                if (way < A_WAY) return
                first(Kind.PRESSING, Kind.BAR)?.let(::letGo)
                finger.kind = Kind.TURNING
                table.turning(true)
                finger.fromX += across * A_WAY / way
                finger.fromY += down * A_WAY / way
                turned(finger)
            }
            Kind.TURNING -> turned(finger)
            else -> {}
        }
    }

    private fun turned(finger: Finger) {
        table.turn(finger.x - finger.fromX, finger.y - finger.fromY)
        finger.fromX = finger.x
        finger.fromY = finger.y
    }

    fun up(id: Long) {
        val finger = all[id] ?: return
        val at = finger.x.toInt() to finger.y.toInt()
        when (finger.kind) {
            Kind.TAP -> if (table.isAnyTap) table.choose(at)
            Kind.CHOOSING -> {
                look(finger)
                finger.choice?.let { choice -> choice.key?.let(table::key) ?: table.choose(choice.place) }
            }
            Kind.VIEW -> if (table.canTurn) table.choose(table.aimedAt(at.first, at.second))
            else -> letGo(finger)
        }
        all.remove(id)
    }

    /** Nothing stays down, nothing is chosen, and what these fingers do from now on is for nobody. */
    fun cancel() {
        all.values.forEach(::letGo)
        all.clear()
    }

    private fun letGo(finger: Finger) {
        when (finger.kind) {
            Kind.PRESSING, Kind.BAR -> table.press(null)
            Kind.TURNING -> table.turning(false)
            else -> {}
        }
        finger.kind = Kind.NOBODYS
    }

    /** Before each pass of the game: the screen may be another one than when the finger went down. */
    fun pass() {
        for (finger in all.values) when (finger.kind) {
            Kind.CHOOSING -> {
                look(finger)
                val choice = finger.choice
                if (choice == null || choice.key != null || choice.area.code in NEVER_BY_REST || first(Kind.TURNING) != null) finger.rested = 0
                else if (++finger.rested >= A_REST) {
                    finger.kind = Kind.PRESSING
                    table.press(choice.place)
                }
            }
            Kind.PRESSING -> if (!finger.choice!!.isSame(choiceOf(finger))) letGo(finger)
            Kind.BAR -> finger.choice!!.let { if (!it.isSame(table.choiceAt(it.place.first, it.place.second))) letGo(finger) }
            Kind.VIEW, Kind.TURNING -> if (!table.canTurn) letGo(finger)
            else -> {}
        }
    }

    /** Beside the picture nothing is meant, however near. */
    private fun choiceOf(finger: Finger) = if (isBeside(finger.x, finger.y)) null else table.choiceAt(finger.x.toInt(), finger.y.toInt())

    private fun isBeside(x: Float, y: Float) = x < 0 || y < 0 || x >= Framebuffer.WIDTH || y >= Framebuffer.HEIGHT

    private fun look(finger: Finger) {
        val now = choiceOf(finger)
        if (finger.choice?.isSame(now) != true) finger.rested = 0
        finger.choice = now
    }

    private companion object {
        /** So many points are no tap any more. */
        const val A_WAY = 5f

        /** 0.6 seconds. */
        const val A_REST = 15

        /** The energy bomb and the escape capsule: they can not be taken back. */
        val NEVER_BY_REST = setOf(0x62, 0x78)
    }
}
