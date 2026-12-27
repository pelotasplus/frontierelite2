package dev.pelotasplus.frontier.draw.model

import dev.pelotasplus.frontier.draw.model.Paints.Companion.deep
import dev.pelotasplus.frontier.draw.model.Paints.Companion.tint
import dev.pelotasplus.frontier.draw.model.Paints.Companion.unlit
import dev.pelotasplus.frontier.draw.paint.Canvas
import dev.pelotasplus.frontier.draw.paint.Item
import dev.pelotasplus.frontier.draw.paint.NONE
import dev.pelotasplus.frontier.draw.paint.Path
import dev.pelotasplus.frontier.draw.paint.Round
import dev.pelotasplus.frontier.draw.paint.Rounds
import dev.pelotasplus.frontier.draw.paint.idiv
import dev.pelotasplus.frontier.draw.paint.s16

/** Two thirds of an upper word, for the curves of a half circle; it is below nought. */
private const val THIRD = -21846

internal fun third(v: Int): Int = (v * THIRD shl 2) shr 16

/** 01: a ball. */
internal fun Program3D.ball(word: Int, size: Int, flags: Int) {
    val p = point(flags shr 8)
    var radius = scaled(wide(size) shr 1, 7)
    val (x, y, z) = p.camera
    if (z < NEAREST) return
    val colour = deep(word)
    if ((z shr 3) - (radius.toUInt().toLong()) >= 0) return round(p, p.x, p.y, over(radius, z), colour, flags, radius)
    radius = radius ushr 1
    if (z <= radius) return
    close(x, y, z, radius)?.let { (x, y, size) -> round(p, x, y, size, colour, flags, radius) { Round(p.exact(), 2 * radius, p.depth, isNear = true, light = null) } }
}

/** main:4a4e: a ball so near that its outline is wider than itself: x, y and size. */
private fun Program3D.close(x: Int, y: Int, z: Int, radius: Int): IntArray? {
    val most = size(x) or size(y) or size(z) or radius
    var up = 0
    while (most shl up and 0x40000000 == 0) up++
    fun top(v: Int) = v shl up shr 16
    fun square(v: Int) = v * v shl 1
    val clear = square(top(z)) - square(top(radius))
    val under = clear ushr 16
    if (under == 0) return null
    val scale = ((z shl up) shr 8).toUInt() / under.toUInt()
    val size = ((radius shl up) shr 5).toUInt() / under.toUInt()
    if (scale > 0xFFFFu || size > 0xFFFFu) return null
    val px = high(top(x), s16(scale.toInt()))
    val py = high(top(y), s16(scale.toInt()))
    val whole = clear + square(top(x)) + square(top(y)) ushr 1
    return intArrayOf(s16(px + MIDDLE_X), s16(MIDDLE_Y - py), (numbers.squareRoot(whole) shr 1) * s16(size.toInt()) shr 16)
}

/**
 * main:4bd0: a ball on the screen: a disc, a dot, a star that shines, or two halves with the light from the side. The [middle] tells where
 * it is in space, when that is not simply at [p], [radius] wide.
 */
internal fun Program3D.round(
    p: Spot, atX: Int, atY: Int, given: Int, own: Int, flags: Int = 0, radius: Int = 0,
    middle: () -> Round = { Round(p.exact(), radius, p.depth, isNear = false, light = null) },
) {
    val size = given and 0xFFFF
    val half = size shr 1
    if (atX < 0 && s16(atX + half) < 0 || atX >= Canvas.WIDTH && s16(atX - half) >= Canvas.WIDTH) return
    if (atY < 0 && s16(atY + half) <= 0 || atY >= Canvas.HEIGHT && s16(atY - half) >= Canvas.HEIGHT) return
    var colour = paints.flat(tint(own and 0xFFFFFEFE.toInt(), frame.bits))
    if (own and 0x100 == 0) {
        val light = frame.sky[2]
        val small = s16(size) < 9
        if (!small && light in -0x7D00..0x7D00) return twoTone(p, atX, atY, half, colour, middle)
        if (light > 0x7D00 || small && light >= -0x7000) colour = colour + frame.shades[0] and 0xFFFF
    }
    val x = s16(atX - 1)
    val y = s16(atY - 1)
    val shines = flags and 0x80 != 0
    if (size == 0 && shines) {
        val tiny = over(radius, p.depth shr 8) and 0xFFFF
        if (tiny != 0) return dot(p, x, y, kit.main.s8(0x50C4 + (tiny shr 3)), colour, true, middle)
    }
    if (size != 0 && s16(size) <= 9) return dot(p, x, y, s16(size), colour, shines, middle)
    put(p.camera, 0xA, Item.Disc(x, y, size, ask(colour)).of(middle))
}

private fun Program3D.dot(p: Spot, x: Int, y: Int, size: Int, colour: Int, shines: Boolean, middle: () -> Round) {
    if (!onView(x, y)) return
    val entry = ask(colour)
    val rim = ask((colour and 0xEEE shr 1) + 0x222)
    put(p.camera, 12, (if (shines) Item.Beacon(x - 1, y - 1, size, entry, rim) else Item.Dot(x, y, size, entry, rim)).of(middle))
}

/** Light from the side: a curve parts the bright from the dark. */
private fun Program3D.twoTone(p: Spot, x: Int, y: Int, half: Int, colour: Int, middle: () -> Round) {
    val (lx, ly, lz) = frame.sky
    val n = s16(numbers.squareRoot(lx * lx + ly * ly) + 8)
    val bright = ask(colour)
    val dark = ask(colour + frame.shades[3])
    fun share(v: Int, sign: Int): Int {
        val q = idiv(v shl 15, n)
        return high(if (q != NONE) q else if (sign < 0) -0x8000 else 0x7FFF, half)
    }
    val a = share(lx, lx)
    // ORIGINAL BUG: when it comes straight from above or below and the quotient has no room, the wrong half is the bright one.
    val b = share(s16(-ly), ly)
    val from = if (b < 0 != -ly < 0 && b != 0) intArrayOf(lx, -ly, lz) else frame.sky
    val sideX = third(a)
    val sideY = third(b)
    val flatX = high(sideX, s16(-lz))
    val flatY = high(sideY, s16(-lz))
    val x1 = s16(x + b)
    val y1 = s16(y + s16(-a))
    val x2 = s16(x - b)
    val y2 = s16(y - s16(-a))
    val path = Path()
    val back = intArrayOf(x2, y2, s16(x2 + flatX), s16(y2 + flatY), s16(x1 + flatX), s16(y1 + flatY), x1, y1)
    path.curve(intArrayOf(x1, y1, s16(x1 - sideX), s16(y1 - sideY), s16(x2 - sideX), s16(y2 - sideY), x2, y2))
    path.curve(back)
    path.fill(bright)
    path.curve(intArrayOf(x1, y1, s16(x1 + sideX), s16(y1 + sideY), s16(x2 + sideX), s16(y2 + sideY), x2, y2))
    path.curve(back)
    path.fill(dark)
    put(p.camera, 0x4A + 8, Item.Outlined(path).of { middle().let { Round(it.middle, it.across, it.depth, it.isNear, from) } })
}

/** 18: many discs of one size and colour. */
internal fun Program3D.row(w: IntArray) {
    val colour = paints.flat(unlit(deep(w[0] shr 4), frame.bits))
    val given = wide(w[1])
    var size = given
    val z = frame.place[2]
    if (size and 0x8000 != 0) size = size and 0x7FFF else {
        if (z <= 0) return
        size = over(scaled(size, 7), z)
    }
    val entry = ask(colour)
    val at = IntArray(4 * (w.size - 2))
    val middles = LongArray(if (list.hasForms) 6 * (w.size - 2) else 0)
    var n = 0
    for (i in 0..<2 * (w.size - 2)) {
        val number = w[2 + (i shr 1)] shr (if (i and 1 == 0) 8 else 0) and 0xFF
        if (number == 0x7F) break
        val p = point(number)
        val x = p.x - 1
        val y = p.y - 1
        if (p.depth < NEAREST || x !in 0..<Canvas.WIDTH - 1 || y !in 0..<Canvas.HEIGHT - 1) continue
        if (list.hasForms) p.copyExact(middles, n / 2 * 3)
        at[n++] = x
        at[n++] = y
    }
    put(frame.place, 8 + 2 * n, Item.Discs(at.copyOf(n), size and 0xFFFF, entry).of {
        val isFixed = given and 0x8000 != 0
        Rounds(middles.copyOf(n / 2 * 3), if (isFixed) size else scaled(given, 7), z, isFixed)
    })
}
