package dev.pelotasplus.frontier.draw.model

import dev.pelotasplus.frontier.draw.model.Frame.Companion.UNSEEN
import dev.pelotasplus.frontier.draw.model.Paints.Companion.deep
import dev.pelotasplus.frontier.draw.model.Paints.Companion.lit
import dev.pelotasplus.frontier.draw.model.Paints.Companion.unlit
import dev.pelotasplus.frontier.draw.paint.Clip
import dev.pelotasplus.frontier.draw.paint.Corners
import dev.pelotasplus.frontier.draw.paint.Item
import dev.pelotasplus.frontier.draw.paint.NONE
import dev.pelotasplus.frontier.draw.paint.Path
import dev.pelotasplus.frontier.draw.paint.Round
import dev.pelotasplus.frontier.draw.paint.Spike
import dev.pelotasplus.frontier.draw.paint.half
import dev.pelotasplus.frontier.draw.paint.idiv
import dev.pelotasplus.frontier.draw.paint.s16

/** 02: from [p] to [q]; what is outside the view is cut off here. */
internal fun Program3D.line(colour: Int, q: Spot, p: Spot) {
    val from = End(p)
    val to = End(q)
    var depth = p
    var first = from
    var second = to
    if (onView(p.x, p.y)) {
        if (!onView(q.x, q.y) && !cutEnd(to, from)) return
    } else if (onView(q.x, q.y)) {
        if (!cutEnd(from, to)) return
    } else {
        if (missed(p.x, p.y, q.x, q.y)) return
        if (q.depth < NEAREST) {
            depth = q
            first = to
            second = from
        }
        if (!cutEnd(first, second) || !cutEnd(second, first)) return
    }
    put(depth.camera, 12, Item.Line(first.x, first.y, second.x, second.y, ask(colour)).of { Corners(places(first.spot, second.spot)) })
}

private class End(val spot: Spot) {
    var x = spot.x
    var y = spot.y
}

/** Brings one end into the view; false when nothing of the line is in it. */
private fun Program3D.cutEnd(a: End, b: End): Boolean {
    if (a.spot.depth < NEAREST) {
        if (b.spot.depth < NEAREST) return false
        projection.cut(a.spot.camera, b.spot.camera)
        a.x = projection.x
        a.y = projection.y
    }
    val clip = Clip()
    clip.move(a.x, a.y, b.x, b.y)
    a.x = clip.x
    a.y = clip.y
    return onView(a.x, a.y)
}

/** 16. ORIGINAL BUG: nobody asks whether the third point is behind the view. */
internal fun Program3D.curve(w: IntArray) {
    val light = light(w[3])
    if (light == UNSEEN) return
    val colour = paints.flat(lit(deep(w[0] shr 4 and 0xFFE), light, frame.bits))
    val c = point(w[1])
    val a = point(w[1] shr 8)
    val d = point(w[2])
    val b = point(w[2] shr 8)
    if (minOf(a.depth, b.depth, d.depth) < NEAREST) return
    put(a.camera, 0x14, Item.Curve(intArrayOf(a.x, a.y, b.x, b.y, c.x, c.y, d.x, d.y), ask(colour)).of { Corners(places(a, b, c, d)) })
}

/** 09: a line that is thick where it begins and ends in a point. */
internal fun Program3D.spike(w: IntArray) {
    val colour = paints.flat(unlit(deep(w[0] shr 4), frame.bits))
    val a = point(w[1])
    if (a.depth <= 0x200) return
    val b = point(w[1] shr 8)
    if (b.depth <= 0x200) return
    val whole = scaled(w[2], 5)
    val size = over(whole, a.depth)
    if (size == 0) return
    if (size <= 8) return line(colour, b, a)
    val dx = a.x - b.x
    val dy = a.y - b.y
    if (s16(dx) != dx || s16(dy) != dy) return
    val length = numbers.squareRoot(dx * dx + dy * dy)
    val n = s16(length)
    if (n < size shr 4) {
        round(a, s16((b.x shr 1) + (a.x shr 1) + 1), s16((b.y shr 1) + (a.y shr 1) + 1), size shr 2, colour or 0x100, middle = { Round(half(a.exact(), b.exact(), NEAREST), whole ushr 2, a.depth, isNear = false, light = null) })
        if (n < size shr 6) return
    }
    fun part(v: Int): Int {
        val q = idiv((v shl 16 or 0x8000) shr 1, n)
        return if (q == NONE) (if (v >= 0) 0x7FFE else -0x7FFE) else q
    }
    val u = part(dx)
    val v = part(dy)
    val reach = s16((if (n >= 0) length / 3 else length) + (size shr 4) shl 1)
    val outX = s16(a.x + (reach * u shr 16))
    val outY = s16(a.y + (reach * v shr 16))
    val sideX = v * size shr 16
    val sideY = s16(-(u * size shr 16))
    val path = Path()
    path.curve(intArrayOf(b.x, b.y, s16(outX - sideX), s16(outY - sideY), s16(outX + sideX), s16(outY + sideY), b.x, b.y))
    path.fill(ask(colour))
    put(a.camera, 0x18, Item.Outlined(path).of { Spike(a.exact(), b.exact(), whole) })
}
