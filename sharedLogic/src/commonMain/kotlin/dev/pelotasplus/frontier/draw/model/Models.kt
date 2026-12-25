package dev.pelotasplus.frontier.draw.model

import dev.pelotasplus.frontier.data.Bytes
import dev.pelotasplus.frontier.data.ImportException
import dev.pelotasplus.frontier.data.Program
import dev.pelotasplus.frontier.draw.Colours
import dev.pelotasplus.frontier.draw.model.Paints.Companion.deep
import dev.pelotasplus.frontier.draw.paint.DrawList
import dev.pelotasplus.frontier.galaxy.Leftovers
import dev.pelotasplus.frontier.numbers.Dice
import dev.pelotasplus.frontier.numbers.Numbers
import dev.pelotasplus.frontier.texts.BadText
import dev.pelotasplus.frontier.texts.Texts

/** What became of a thing: too far or beside the view, so far that a ball stands for it, or its model. */
enum class What { NOTHING, BALL, MODEL }

/** [place] is before the camera, in the model's units shifted by [coarse]; [shift] tells how large the numbers of its place were. */
class Seen(val what: What, val shift: Int, val fine: Int, val coarse: Int, val place: IntArray, val inside: Boolean, val innerModel: Boolean)

/** Puts models into a list of things to draw. */
class Models(program: Program, private val shapes: Shapes, numbers: Numbers, private val texts: Texts) {
    private val kit = Kit(program, numbers, Projection(program))
    private val paints = Paints(kit.main)

    /** main:3831: one thing in space. */
    fun put(
        list: DrawList, colours: Colours, shape: Shape, stand: Stand, sight: Sight, dice: Dice, day: Int, detail: IntArray,
        leftovers: Leftovers = Leftovers.NONE, watch: Watch? = null,
    ): Seen {
        val pass = Pass(kit, paints, shapes, texts, list, colours, day, detail, leftovers.frames)
        val frame = Frame.of(kit, shape, stand, sight, dice, pass.left(), watch)
        val inside = frame.inside()
        val what = when {
            frame.shift >= signed(shape.headWord(0x10)) || !inside -> What.NOTHING
            frame.shift >= signed(shape.headWord(0x14)) && frame.place[2] >= NEAREST -> What.BALL
            else -> What.MODEL
        }
        list.inner = false
        if (what == What.BALL) farAway(pass, frame)
        if (what == What.MODEL) run(pass, frame, list.stack - shape.head.pairs - shape.head.marks)
        return Seen(what, frame.shift, frame.fine, frame.coarse, frame.place, inside, list.inner)
    }

    /**
     * main:3e0b, 3e19 and 3ece: a model that stands ready before the camera, as its [record] says. The maps give it
     * [points] of their own.
     */
    fun putReady(
        list: DrawList, colours: Colours, shape: Shape, record: Bytes, sight: Sight, dice: Dice, day: Int, detail: IntArray,
        leftovers: Leftovers = Leftovers.NONE, points: List<ShapePoint>? = null,
    ): Seen {
        val pass = Pass(kit, paints, shapes, texts, list, colours, day, detail, leftovers.frames)
        val frame = Frame.ready(kit, if (points == null) shape else shape.with(points), record, sight, dice, pass.left(), null)
        val inside = frame.inside()
        list.inner = false
        if (inside) run(pass, frame, list.stack - (if (points == null) shape.head.pairs else 64 * points.size) - shape.head.marks)
        return Seen(if (inside) What.MODEL else What.NOTHING, 0, frame.fine, 0, frame.place, inside, list.inner)
    }

    private fun signed(v: Int) = v.toShort().toInt()

    /** A damaged program ends where the damage is; what it drew until then stays. */
    private fun run(pass: Pass, frame: Frame, stack: Int) {
        try {
            Program3D(pass, frame, stack).run(frame.shape.programs[0])
        } catch (_: Damaged) {
        } catch (_: ImportException) {
        } catch (_: BadText) {
        }
        pass.list.close()
    }

    /** main:3d6a: a model too far for its form is a ball. */
    private fun farAway(pass: Pass, frame: Frame) {
        val colour = frame.shape.headWord(0x12)
        val p = Spot()
        frame.place.copyInto(p.camera)
        frame.show(p)
        val radius = frame.shape.head.view shl frame.fine + 1
        Program3D(pass, frame, pass.list.stack).round(p, p.x, p.y, over(radius, p.depth), deep(colour), colour shr 8, radius)
    }
}
