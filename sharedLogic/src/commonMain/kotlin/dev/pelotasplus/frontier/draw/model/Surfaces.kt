package dev.pelotasplus.frontier.draw.model

import dev.pelotasplus.frontier.draw.model.Frame.Companion.UNSEEN
import dev.pelotasplus.frontier.draw.model.Paints.Companion.brighter
import dev.pelotasplus.frontier.draw.model.Paints.Companion.deep
import dev.pelotasplus.frontier.draw.model.Paints.Companion.lit
import dev.pelotasplus.frontier.draw.model.Paints.Companion.tint
import dev.pelotasplus.frontier.draw.paint.Canvas
import dev.pelotasplus.frontier.draw.paint.Corners
import dev.pelotasplus.frontier.draw.paint.Item
import dev.pelotasplus.frontier.draw.paint.Path

internal fun onView(x: Int, y: Int) = x in 0..<Canvas.WIDTH && y in 0..<Canvas.HEIGHT

private const val INSIDE = 4

private fun side(v: Int, limit: Int) = if (v == BEHIND) 0x10 else if (v < 0) 2 else if (v < limit) INSIDE else 8

/** Whether all of them are past the same edge of the view. */
internal fun missed(vararg places: Int): Boolean {
    for (axis in 0..1) {
        val limit = if (axis == 0) Canvas.WIDTH else Canvas.HEIGHT
        val first = side(places[axis], limit)
        if (first != INSIDE && (axis + 2..<places.size step 2).all { side(places[it], limit) == first }) return true
    }
    return false
}

/** 03 and 07. */
internal fun Program3D.triangle(colour: Int, one: Int, two: Int) {
    val light = light(two and 0xFF)
    if (light == UNSEEN) return
    val b = point(one)
    val c = point(two shr 8)
    val a = point(one shr 8)
    surface(deep(colour), light, arrayOf(a, b, c), 0xA)
}

/** 04 and 08. */
internal fun Program3D.quad(colour: Int, one: Int, two: Int, normal: Int) {
    val light = light(normal)
    if (light == UNSEEN) return
    val b = point(one)
    val c = point(two shr 8)
    val d = point(one shr 8)
    val a = point(two)
    surface(deep(colour), light, arrayOf(a, b, c, d), 0xE)
}

/** [corners] go around; the first gives the depth. */
private fun Program3D.surface(colour: Int, light: Int, corners: Array<Spot>, least: Int) {
    val at = IntArray(2 * corners.size) { corners[it shr 1].run { if (it and 1 == 0) x else y } }
    val plain = paints.flat(lit(colour, light, frame.bits))
    val camera = corners[0].camera
    if (pass.detail[0] == 1 && hasPicture(colour, at, least)) return textured(colour, light, at, corners)
    val inside = corners.count { onView(it.x, it.y) }
    if (inside == corners.size) {
        if (at.size == 6) return put(camera, 0x10, Item.Triangle(at, ask(plain)).of { Corners(places(*corners)) })
        at[4] = corners[3].x
        at[5] = corners[3].y
        at[6] = corners[2].x
        at[7] = corners[2].y
        return put(camera, 0x14, Item.Quad(at, ask(plain)).of { Corners(places(*corners)) })
    }
    if (inside == 0 && missed(*at)) return
    cutSurface(corners, plain)
}

private fun Program3D.hasPicture(colour: Int, at: IntArray, least: Int): Boolean {
    for (i in at.indices step 2) if (at[i] !in -0x7D0..0x910 || at[i + 1] !in -0x7D0..0x878) return false
    if (tint(colour, frame.bits) ushr 16 == 0) return false
    // ORIGINAL BUG: of a surface with four corners it measures the two diagonals and only two of the sides.
    val order = if (at.size == 6) THREE else FOUR
    for (axis in 0..1) {
        var sum = 0
        for (i in order.indices) sum += size(at[2 * order[i] + axis] - at[2 * order[(i + 1) % order.size] + axis])
        if (sum >= least) return true
    }
    return false
}

private val THREE = intArrayOf(0, 1, 2)
private val FOUR = intArrayOf(0, 1, 3, 2)

private fun Program3D.textured(colour: Int, light: Int, at: IntArray, corners: Array<Spot>) {
    var where = 0
    for (i in at.indices step 2) {
        where = where or (if (at[i] < 0) 1 else if (at[i] >= Canvas.WIDTH) 4 else 2) or (if (at[i + 1] < 0) 8 else if (at[i + 1] >= Canvas.HEIGHT) 0x20 else 0x10)
    }
    if (kit.main.u8(0x2824 + where) == 0) return
    val own = tint(colour, frame.bits)
    val more = light + own and 0xFFFF
    val entries = paints.inks(own).map { ask(brighter(it, more)) }.toIntArray()
    put(corners[0].camera, if (at.size == 6) 0x1E else 0x22, Item.Textured(at, paints.picture(own), entries).of { Corners(places(*corners)) })
}

/** main:64e9. ORIGINAL BUG: with every corner nearer than 40h it never ends; here nothing is drawn then. */
private fun Program3D.cutSurface(corners: Array<Spot>, colour: Int) {
    // Of three corners the last one counts twice.
    val n = 4
    fun corner(i: Int) = corners[minOf(i % n, corners.size - 1)]
    val first = (0..<n).firstOrNull { corner(it).depth >= NEAREST } ?: return
    val path = Path()
    path.at(corner(first).x, corner(first).y)
    for (i in first..<first + n) {
        val a = corner(i)
        val b = corner(i + 1)
        val behind = b.depth < NEAREST
        if (a.depth < NEAREST) {
            if (behind) continue
            projection.cut(a.camera, b.camera)
            path.to(projection.x, projection.y)
        } else if (behind) {
            projection.cut(b.camera, a.camera)
            path.to(projection.x, projection.y)
        }
        if (!behind) path.to(b.x, b.y)
    }
    path.bytes += 4
    path.fill(ask(colour))
    put(corners[0].camera, path.bytes, Item.Outlined(path).of { Corners(places(*corners)) })
}
