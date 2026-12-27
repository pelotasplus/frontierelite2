package dev.pelotasplus.frontier.draw.sharp

import dev.pelotasplus.frontier.data.Program
import dev.pelotasplus.frontier.draw.Colours
import dev.pelotasplus.frontier.draw.model.Air
import dev.pelotasplus.frontier.draw.model.Globe
import dev.pelotasplus.frontier.draw.paint.Art
import dev.pelotasplus.frontier.draw.paint.Corners
import dev.pelotasplus.frontier.draw.paint.DrawList
import dev.pelotasplus.frontier.draw.paint.Item
import dev.pelotasplus.frontier.draw.paint.Outline3D
import dev.pelotasplus.frontier.draw.paint.Path
import dev.pelotasplus.frontier.draw.paint.Round
import dev.pelotasplus.frontier.draw.paint.Rounds
import dev.pelotasplus.frontier.draw.paint.Spike
import dev.pelotasplus.frontier.draw.paint.Tree
import dev.pelotasplus.frontier.draw.paint.Tube
import dev.pelotasplus.frontier.numbers.Numbers
import dev.pelotasplus.frontier.texts.Font
import dev.pelotasplus.frontier.texts.letters

/**
 * Paints a complete list with triangles, the farthest thing first as the original does, but from what each was made from and as fine as the window. It
 * reads the list and the colours it got, and changes neither.
 */
class SharpPainter(program: Program, art: Art, private val font: Font) {
    private val main = program["main"]
    private val beacons = art.beacons
    private val mesh = Weaver()
    private val pen = Pen(mesh)
    private val solids = Solids(pen)
    private val globes = Globes(pen, Numbers(program), art)
    private val skins = Skins(art, pen)
    private val inks = IntArray(8)

    /** For a window that has [rows] for the 200 of the original. Lines are [lineWidth] points wide, but never less than one row of the window. */
    fun paint(list: DrawList, colours: Colours, rows: Int, lineWidth: Float = 0.5f): Mesh {
        pen.fine = maxOf(rows, 1) / 200.0
        pen.lineWidth = lineWidth.toDouble()
        tree(list.root, colours)
        return mesh.done(skins.sheet.done())
    }

    private fun tree(tree: Tree, colours: Colours): Unit = tree.eachFarToNear { item(it, colours) }

    private fun item(item: Item, colours: Colours) {
        val form = item.form
        when (item) {
            is Item.Triangle -> solids.surface(form as? Corners ?: return, colours.shade(item.entry))
            is Item.Quad -> solids.surface(form as? Corners ?: return, colours.shade(item.entry))
            is Item.Line -> solids.line(form as? Corners ?: return, colours.shade(item.entry))
            is Item.Textured -> {
                inks.fill(0)
                for ((i, entry) in item.entries.withIndex()) inks[i] = colours.shade(entry)
                skins.surface((form as? Corners ?: return).places, item.picture, inks)
            }
            is Item.Outlined -> outlined(item.path, form ?: return, colours)
            is Item.Banded -> if (item.entries.isNotEmpty()) globes.paint(form as? Globe ?: return, item.path, IntArray(item.entries.size) { colours.shade(item.entries[it]) })
            is Item.Curve -> solids.curve(form as? Corners ?: return, item, colours.shade(item.entry))
            is Item.Disc -> solids.disc(form as? Round ?: return, item, colours.shade(item.entry))
            is Item.Discs -> solids.discs(form as? Rounds ?: return, colours.shade(item.entry))
            is Item.Dot -> {
                val at = solids.middle(form as? Round ?: return)
                pen.disc(at.x, at.y, Pen.widthOf(main.u8(0x28DA + item.size and 0xFFFF).toDouble()), colours.shade(item.rim))
                pen.disc(at.x, at.y, Pen.widthOf(main.u8(0x28D1 + item.size and 0xFFFF).toDouble()), colours.shade(item.entry))
            }
            is Item.Beacon -> {
                val at = solids.middle(form as? Round ?: return)
                beacon(at, item.size shl 5, colours.shade(item.rim))
                beacon(at, (item.size shl 5) + 16, colours.shade(item.entry))
            }
            is Item.Label -> label(item)
            is Item.Group -> for (inner in item.items) item(inner, colours)
            is Item.Branch -> tree(item.tree, colours)
        }
    }

    private fun outlined(path: Path, form: Any, colours: Colours) {
        val shades = ArrayList<Int>(4)
        var i = 0
        while (i < path.size) when (path.parts[i]) {
            Path.LINE -> i += 6
            Path.CURVE -> i += 10
            else -> {
                shades += colours.shade(path.parts[i + 1])
                i += 2
            }
        }
        when (form) {
            is Corners -> solids.surface(form, shades[0])
            is Outline3D -> solids.outline(form, shades[0])
            is Spike -> solids.spike(form, shades[0])
            is Round -> solids.halves(form, shades[0], shades[1])
            is Tube -> solids.tube(form, shades)
            is Air -> globes.air(form, shades[0])
        }
    }

    /** One of the original's shapes, half a width for each row, with straight sides between their middles. */
    private fun beacon(at: Point, size: Int, shade: Int) {
        val wide = DoubleArray(ROWS)
        var first = -1
        var last = -1
        for (i in 0..<ROWS) {
            val half = beacons.getOrElse(0xE0 + size + i) { break }.toInt()
            if (half < 0) break
            if (half == 0) continue
            wide[i] = half - 0.5
            if (first < 0) first = i
            last = i
        }
        if (first < 0) return
        val top = at.y - 8 + 0.5
        val sweep = pen.sweep
        sweep.reset()
        for (side in intArrayOf(-1, 1)) {
            sweep.edge(at.x, top + first - 0.5, at.x + side * wide[first], top + first)
            for (i in first..<last) sweep.edge(at.x + side * wide[i], top + i, at.x + side * wide[i + 1], top + i + 1)
            sweep.edge(at.x + side * wide[last], top + last, at.x, top + last + 0.5)
        }
        pen.fill(shade)
    }

    /** The original's letters, point for point. */
    private fun label(item: Item.Label) {
        for (letter in letters(item.text, item.x, item.y, WHITE, NO_INKS, font, shadow = false)) {
            val rows = font.rows(letter.code)
            for (j in rows.indices) {
                val row = rows[j].toInt() and 0xFF
                var i = 0
                while (i < 8) {
                    var n = 0
                    while (i + n < 8 && row and (0x80 shr i + n) != 0) n++
                    if (n > 0) box(letter.x + i, letter.y + j, n, letter.colour)
                    i += n + 1
                }
            }
        }
    }

    private fun box(x: Int, y: Int, wide: Int, colour: Int) {
        val left = maxOf(x, 0).toDouble()
        val right = minOf(x + wide, 320).toDouble()
        if (right > left && y in 0..<168) mesh.plain(left, y.toDouble(), right, y.toDouble(), right, y + 1.0, left, y + 1.0, colour)
    }

    private companion object {
        const val WHITE = 15
        const val ROWS = 32
        val NO_INKS = ByteArray(0)
    }
}
