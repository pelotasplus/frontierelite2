package dev.pelotasplus.frontier.draw.model

import dev.pelotasplus.frontier.draw.model.Frame.Companion.UNSEEN
import dev.pelotasplus.frontier.draw.model.Paints.Companion.deep
import dev.pelotasplus.frontier.draw.model.Paints.Companion.lit
import dev.pelotasplus.frontier.draw.paint.Item
import dev.pelotasplus.frontier.draw.paint.Outline3D
import dev.pelotasplus.frontier.draw.paint.Part
import dev.pelotasplus.frontier.draw.paint.Path
import dev.pelotasplus.frontier.draw.paint.s16

/** main:67e7, step 05: a surface of lines, curves and circles. */
internal fun Program3D.outline(w: IntArray) {
    val light = light(w[1] and 0x7F)
    if (light == UNSEEN) return
    val colour = paints.flat(lit(deep(w[0] shr 4), light, frame.bits))
    val first = point(w[2])
    val made = Pieces(this, w, wholeOnly = w[1] and 0x80 != 0)
    if (!made.run()) return put(first.camera, 2, null)
    made.path.fill(ask(colour))
    put(first.camera, made.path.bytes, Item.Outlined(made.path).of { Outline3D(made.parts) })
}

/** The pieces of an outline, cut where they go behind the view. */
private class Pieces(private val program: Program3D, private val words: IntArray, private val wholeOnly: Boolean) {
    val path = Path()
    /** The same in space, whole. */
    val parts = ArrayList<Part>()
    private var begun = false
    private var i = 2
    private var open = false
    private var behind = false
    private var gone = false
    private var entryX = 0
    private var entryY = 0
    private var first = Spot()
    private var last = first
    private var around = -1
    private var direction = IntArray(3)

    /** False when a part behind the view gives up the whole. */
    fun run(): Boolean {
        while (!gone) {
            val word = words[i++]
            when (word shr 9 and 7) {
                0 -> {
                    close()
                    return !gone
                }
                1 -> {
                    val one = words[i++]
                    first = program.point(one shr 8)
                    bend(first, one)
                }
                2 -> {
                    first = program.point(word)
                    from(first, program.point(words[i++]))
                }
                3 -> to(program.point(word))
                4 -> if (last.depth < NEAREST) to(program.point(words[i++])) else bend(last, word)
                5 -> close()
                else -> circle(word)
            }
        }
        return false
    }

    private fun cut(a: Spot, b: Spot) = program.projection.cut(a.camera, b.camera)

    private fun piece(kind: Int, vararg spots: Spot) {
        begun = true
        if (program.list.hasForms) parts += Part(kind, program.places(*spots))
    }

    private fun from(a: Spot, b: Spot) {
        piece(Part.LINE, a, b)
        last = b
        open = true
        val projection = program.projection
        if (a.depth < NEAREST) {
            if (wholeOnly) { gone = true; return }
            behind = b.depth < NEAREST
            if (behind) {
                open = false
                return
            }
            cut(a, b)
            entryX = projection.x
            entryY = projection.y
            path.line(entryX, entryY, b.x, b.y)
        } else if (b.depth < NEAREST) {
            if (wholeOnly) { gone = true; return }
            behind = true
            cut(b, a)
            path.line(a.x, a.y, projection.x, projection.y)
        } else {
            behind = false
            path.line(a.x, a.y, b.x, b.y)
        }
    }

    private fun to(p: Spot) {
        val before = last
        piece(Part.LINE, before, p)
        last = p
        val projection = program.projection
        if (behind) {
            if (p.depth < NEAREST) return
            behind = false
            cut(before, p)
            if (open) {
                path.to(projection.x, projection.y)
                path.to(p.x, p.y)
            } else {
                open = true
                entryX = projection.x
                entryY = projection.y
                path.line(entryX, entryY, p.x, p.y)
            }
        } else if (p.depth < NEAREST) {
            if (wholeOnly) { gone = true; return }
            behind = true
            cut(p, before)
            path.to(projection.x, projection.y)
        } else path.to(p.x, p.y)
    }

    private fun close() {
        // All of it so far is behind the view: only the whole one is closed.
        if (!open) {
            if (begun) piece(Part.LINE, last, first)
            return
        }
        to(first)
        if (behind) path.to(entryX, entryY)
    }

    private fun bend(a: Spot, word: Int) {
        val two = words[i++]
        val b = program.point(word)
        val c = program.point(two shr 8)
        val d = program.point(two)
        if (minOf(a.depth, b.depth, minOf(c.depth, d.depth)) < NEAREST) return from(a, d)
        piece(Part.BEND, a, b, c, d)
        path.curve(intArrayOf(a.x, a.y, b.x, b.y, c.x, c.y, d.x, d.y))
        last = d
        open = true
        behind = false
    }

    private fun circle(word: Int) {
        val p = program.point(word)
        val more = words[i++]
        open = false
        begun = false
        if (p.depth <= NEAREST) return
        val n = more and 0xFF
        if (around != n) {
            val normal = program.frame.shape.normals.getOrNull((n shr 1) - 1) ?: throw Damaged("normal $n")
            fun both(v: Int) = s16((v and 0xFF) * 0x101)
            val x = both(normal.x)
            // ORIGINAL BUG: the lower half of y is z.
            val y = s16((normal.y and 0xFF shl 8) or (normal.z and 0xFF))
            around = n
            direction = turn(if (n and 1 != 0) s16(-x) else x, y, both(normal.z), program.frame.axes)
        }
        val radius = (more shr 8) shl program.frame.fine
        val ring = program.ringAround(p.camera, direction, radius) ?: return
        if (program.list.hasForms) parts += Part(Part.CIRCLE, program.places(p), direction, radius and 0xFFFF)
        path.curve(ring.one)
        path.curve(ring.two)
    }
}
