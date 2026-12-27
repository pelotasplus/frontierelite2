package dev.pelotasplus.frontier.draw.model

import dev.pelotasplus.frontier.draw.model.Frame.Companion.UNSEEN
import dev.pelotasplus.frontier.draw.model.Paints.Companion.deep
import dev.pelotasplus.frontier.draw.model.Paints.Companion.lit
import dev.pelotasplus.frontier.draw.model.Paints.Companion.tint
import dev.pelotasplus.frontier.draw.paint.Item
import dev.pelotasplus.frontier.draw.paint.NONE
import dev.pelotasplus.frontier.draw.paint.Path
import dev.pelotasplus.frontier.draw.paint.Tube
import dev.pelotasplus.frontier.draw.paint.curveLines
import dev.pelotasplus.frontier.draw.paint.idiv
import dev.pelotasplus.frontier.draw.paint.s16

/** main:c168: a circle seen from the side as two curves of four points, [one] and [two], from its near end to its far one. */
internal class Ring(val one: IntArray, val two: IntArray) {
    val nearX get() = one[0]
    val nearY get() = one[1]
    val farX get() = one[6]
    val farY get() = one[7]
}

/** A circle around [centre] through its [a], [b] high; null when a part of it is behind the view. */
private fun Program3D.ring(centre: IntArray, a: IntArray, b: IntArray): Ring? {
    val one = IntArray(8)
    val two = IntArray(8)
    fun put(wayA: Int, wayB: Int, into: IntArray, at: Int): Boolean {
        fun part(k: Int) = centre[k] + s16(wayA * a[k]) + s16(wayB * b[k])
        if (!projection.ring(part(0), part(1), part(2))) return false
        into[at] = projection.x
        into[at + 1] = projection.y
        return true
    }
    if (!put(1, 0, one, 0) || !put(-1, 0, one, 6) || !put(1, 1, one, 2) || !put(-1, 1, one, 4) || !put(1, -1, two, 2) || !put(-1, -1, two, 4)) return null
    for (i in intArrayOf(0, 1, 6, 7)) two[i] = one[i]
    return Ring(one, two)
}

private fun Program3D.facingUs(centre: IntArray, radius: Int) =
    ring(centre, intArrayOf(s16(radius), 0, 0), intArrayOf(0, (0xAAAA * radius shl 1) shr 16, 0))

/** main:c092: a circle around [direction]; null when a part of it is behind the view. */
internal fun Program3D.ringAround(centre: IntArray, direction: IntArray, given: Int): Ring? {
    val radius = given and 0xFFFF
    val (dx, dy, dz) = direction
    val size = dx * dx + dy * dy
    if (size.toUInt() < 0x9C40u) return facingUs(centre, radius)
    val n = s16(numbers.squareRoot(size))
    val wide = s16(radius shl 1)
    val x = idiv(dx shl 14, n)
    val y = idiv(dy shl 14, n)
    val slantX = idiv(dx * dz, n)
    val slantY = idiv(dy * dz, n)
    if (x == NONE || y == NONE || slantX == NONE || slantY == NONE) return null
    val tall = s16((0x5554 * (wide and 0xFFFF) shl 1) ushr 16)
    return ring(centre, intArrayOf(s16(-high(y, wide)), high(x, wide), 0), intArrayOf(high(slantX, tall), high(slantY, tall), high(s16(-n), tall)))
}

/** main:be67: a circle around the axis of a tube whose widest place is turned to the view. */
private class TubeEnd(val radius: Int, val across: IntArray, val ring: Ring?, val isFlat: Boolean = false)

private fun Program3D.tubeEnd(axis: IntArray, centre: IntArray, size: Int): TubeEnd {
    val radius = size and 0xFFFF
    val down = fit(centre[0], centre[1], centre[2])
    val across = cross(IntArray(3) { s16(right(centre[it], down)) }, axis)
    val n = numbers.length(across[0], across[1], across[2])
    val q = if (n == 0) NONE else idiv((radius shl 16 or n) shr 1, s16(n))
    // ORIGINAL BUG: not only a tube that we look along ends like this, but every one so wide that the quotient has no room.
    if (q == NONE) return TubeEnd(radius, intArrayOf(s16(radius), 0, 0), facingUs(centre, radius), isFlat = true)
    for (k in 0..2) across[k] = high(across[k], q)
    val up = cross(axis, across)
    for (k in 0..2) up[k] = third(up[k])
    return TubeEnd(radius, across, ring(centre, across, up))
}

/** 10 and 11: a tube or a cone between two points; 11 may have a lid at each end. */
internal fun Program3D.tube(w: IntArray) {
    val colour = paints.flat(deep(w[0] shr 4 and 0xFFE))
    val p = point(w[1])
    if (p.depth <= NEAREST) return
    val q = point(w[1] shr 8)
    if (q.depth <= NEAREST) return
    val n = w[2] and 0xFF
    val normal = frame.shape.normals.getOrNull((n shr 1 and 0x3F) - 1) ?: throw Damaged("normal $n")
    val x = if (n and 1 != 0) -normal.x else normal.x
    val axis = turn(s16(x shl 8), s16(normal.y shl 8), s16(normal.z shl 8), frame.axes)
    val one = tubeEnd(axis, p.camera, (w[2] shr 8) shl frame.fine)
    if (one.ring == null) return
    val two = tubeEnd(axis, q.camera, (w[3] shr 8) shl frame.fine)
    if (two.ring == null) return
    val middle = IntArray(3) { p.camera[it] + q.camera[it] shr 1 }
    val path = Path()
    val parted = sides(path, one, one.ring, two.ring, axis, colour)
    var lids = 0
    for (i in 0..<w.size - 4) {
        val flag = w[2 + i]
        if (flag and 0x80 == 0) continue
        val light = light(flag and 0x7F)
        if (light == UNSEEN) continue
        val ring = if (i == 0) one.ring else two.ring
        lids = lids or (1 shl i)
        path.curve(ring.one)
        path.curve(ring.two)
        path.fill(ask(paints.flat(lit(deep(w[4 + i]), light, frame.bits))))
    }
    put(middle, path.bytes, Item.Outlined(path).of {
        Tube(p.exact(), q.exact(), axis, one.radius, two.radius, if (parted != null) frame.sky else null, lids, isWhole = parted == 0, flat = (if (one.isFlat) 1 else 0) or (if (two.isFlat) 2 else 0))
    })
}

/** What share of it lies behind the border when light and dark part it, of 10000h; ORIGINAL BUG: all of it is none of it. */
private fun Program3D.sides(path: Path, end: TubeEnd, one: Ring, two: Ring, axis: IntArray, colour: Int): Int? {
    val bright = paints.flat(tint(deep(colour) and 0xFFFFFEFE.toInt(), frame.bits))
    if (colour and 0x100 == 0) {
        val away = cross(axis, frame.sky)
        val n = numbers.length(away[0], away[1], away[2])
        if (n >= 0x1000) {
            return twoSides(path, end, one, two, away, n, bright)
        }
    }
    path.curve(one.one)
    path.to(two.farX, two.farY)
    path.curve(two.one)
    path.line(one.nearX, one.nearY, two.nearX, two.nearY)
    path.fill(ask(bright))
    return null
}

/** Light from the side: the bright part ends where the surface looks along it. */
private fun Program3D.twoSides(path: Path, end: TubeEnd, one: Ring, two: Ring, away: IntArray, n: Int, colour: Int): Int {
    val across = end.across
    var bright = colour
    var dark = colour + frame.shades[(n shr 11 xor 0xE) shr 1 and 7] and 0xFFFF
    val over = s16((n * end.radius shl 1) ushr 16) + 3
    val total = away[0] * across[0] + away[1] * across[1] + away[2] * across[2]
    val q = share(total, over) and 0xFFFF
    var share = kit.data.u16(0x6CFF + (q shr 8 and 0xFFFE)) shl 1
    if (across[0] * frame.sky[0] + across[1] * frame.sky[1] + across[2] * frame.sky[2] < 0) {
        share = -share
        bright = dark
        dark = colour
    }
    share = share and 0xFFFF
    path.line(one.nearX, one.nearY, two.nearX, two.nearY)
    val first = Parts(two.one)
    val second = Parts(one.one)
    first.go(path, share)
    path.move(one.nearX, one.nearY)
    second.go(path, share)
    path.to(first.x, first.y)
    path.fill(ask(bright))
    path.line(first.x, first.y, second.x, second.y)
    second.rest(path)
    path.to(two.farX, two.farY)
    path.move(first.x, first.y)
    first.rest(path)
    path.fill(ask(dark))
    return share
}

/** A curve drawn a part at a time. */
private class Parts(points: IntArray) {
    private val ends = IntArray(64)
    private var count = 0
    private var next = 0
    var x = points[0]
        private set
    var y = points[1]
        private set

    init {
        curveLines(points) { _, _, x, y ->
            ends[2 * count] = x
            ends[2 * count + 1] = y
            count++
        }
    }

    /** Lines until fewer than [share] of the whole, which is 10000h, are left. */
    fun go(path: Path, share: Int) = until(path, share * count shr 16)

    fun rest(path: Path) = until(path, 0)

    private fun until(path: Path, last: Int) {
        while (next < count) {
            x = ends[2 * next]
            y = ends[2 * next + 1]
            next++
            path.to(x, y)
            if (last > count - 1 - next) break
        }
    }
}
