package dev.pelotasplus.frontier.rules.flight

import dev.pelotasplus.frontier.Made
import dev.pelotasplus.frontier.Made.standAt
import dev.pelotasplus.frontier.draw.view.Ray
import dev.pelotasplus.frontier.rules.*
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals

/** The laws with numbers at the ends of their range: a crash there would end the game for good on Wasm. */
class LawsTest {
    private val state = Made.state()
    private val laws = Laws(state)
    private val courses = Courses(state, laws, Ray(state.world, state.numbers, state.shapes))
    private val ship = state.things[5]
    private val sun = state.things[9].also {
        it.flag = 0x11
        it.mover = A_BODY
        it.put16(0x7A, 0x5000)
        it.put16(0x7C, 40)
    }

    @Test fun speedsAndStepsAtTheirLimits() {
        for (speed in Made.limits) for (step in Made.limits) {
            ship.space = 9
            ship.speed = intArrayOf(speed, -speed, step)
            ship.push = intArrayOf(speed, 0x7FFF, -0x8000)
            ship.speedWanted = intArrayOf(step, speed, 0)
            ship.turnWanted = intArrayOf(speed, step, -0x8000)
            ship.turnLeft = intArrayOf(step, speed, 0x7FFF)
            laws.turn(ship, step, speed)
            laws.push(ship, step)
            laws.pushFreely(ship, step)
            laws.gravity(ship, step)
            laws.limited(ship, laws.missingSpeed(ship, speed))
            laws.turnByPush(ship)
        }
    }

    @Test fun placesAtTheirLimits() {
        for (a in Made.longLimits) for (b in Made.longLimits) {
            ship.space = 9
            ship.standAt(a, b, a)
            sun.standAt(b, 0, a)
            laws.gravity(ship, 1000)
            laws.move(ship, b)
            laws.changeParent(ship)
            for (space in intArrayOf(0, 9)) {
                ship.space = space
                ship.way = intArrayOf(a.toInt(), b.toInt(), 1)
                courses.approach(ship, sun, 2)
                courses.flyTo(ship, sun, 2)
                courses.turnTowards(ship)
                courses.turnAway(ship)
                courses.rollLevel(ship)
                courses.levelWith(ship, sun, true)
            }
        }
    }

    @Test fun aMoveForwardAndBackAgain() {
        ship.standAt(0, 0, 0)
        ship.speed = intArrayOf(100, -100, 0)
        laws.move(ship, 1L shl 32)
        val there = longArrayOf(ship.x, ship.y, ship.z)
        assertEquals(there[0], -there[1])
        laws.move(ship, -(1L shl 32))
        assertContentEquals(longArrayOf(0, 0, 0), longArrayOf(ship.x, ship.y, ship.z))
    }
}
