package dev.pelotasplus.frontier.draw.paint

import dev.pelotasplus.frontier.data.Program
import dev.pelotasplus.frontier.draw.Colours
import dev.pelotasplus.frontier.texts.Font
import dev.pelotasplus.frontier.texts.letters

/** Paints a complete list, the farthest first (main:2a35). */
class Painter(program: Program, private val font: Font) {
    private val main = program["main"]
    private val outline = Outline()
    private val bands = Bands()
    private val inks = IntArray(8)
    private val shades = IntArray(64)
    private val curve = IntArray(8)

    fun paint(list: DrawList, colours: Colours, canvas: Canvas) = tree(list.root, colours, canvas)

    private fun tree(tree: Tree, colours: Colours, canvas: Canvas) = tree.eachFarToNear { item(it, colours, canvas) }

    private fun item(item: Item, colours: Colours, canvas: Canvas) {
        when (item) {
            is Item.Triangle -> canvas.triangle(item.corners, colours.shade(item.entry))
            is Item.Quad -> canvas.quad(item.corners, colours.shade(item.entry))
            is Item.Line -> canvas.line(item.x1, item.y1, item.x2, item.y2, colours.shade(item.entry))
            is Item.Textured -> {
                inks.fill(0)
                for ((i, entry) in item.entries.withIndex()) inks[i] = colours.shade(entry)
                if (item.corners.size == 6) canvas.texturedTriangle(item.corners, item.picture, inks) else canvas.texturedQuad(item.corners, item.picture, inks)
            }
            is Item.Outlined -> outlined(item.path, colours, canvas)
            is Item.Banded -> banded(item, colours, canvas)
            is Item.Curve -> canvas.thinCurve(item.points, colours.shade(item.entry))
            is Item.Disc -> canvas.discChecked(item.x, item.y, item.size, colours.shade(item.entry))
            is Item.Discs -> for (i in item.places.indices step 2) canvas.disc(item.places[i], item.places[i + 1], item.size, colours.shade(item.entry))
            is Item.Dot -> {
                canvas.discChecked(item.x, item.y, main.u8(0x28DA + item.size and 0xFFFF), colours.shade(item.rim))
                canvas.discChecked(item.x, item.y, main.u8(0x28D1 + item.size and 0xFFFF), colours.shade(item.entry))
            }
            is Item.Beacon -> {
                canvas.beacon(item.x, item.y, item.size shl 5, colours.shade(item.rim))
                canvas.beacon(item.x, item.y, (item.size shl 5) + 16, colours.shade(item.entry))
            }
            is Item.Label -> label(item, canvas)
            is Item.Group -> for (inner in item.items) item(inner, colours, canvas)
            is Item.Branch -> tree(item.tree, colours, canvas)
        }
    }

    private fun outlined(path: Path, colours: Colours, canvas: Canvas) {
        val p = path.parts
        outline.reset()
        var i = 0
        while (i < path.size) when (p[i]) {
            Path.LINE -> {
                outline.line(p[i + 2], p[i + 3], p[i + 4], p[i + 5])
                i += 6
            }
            Path.CURVE -> {
                p.copyInto(curve, 0, i + 2, i + 10)
                outline.curve(curve)
                i += 10
            }
            else -> {
                outline.fill(canvas, colours.shade(p[i + 1]))
                outline.reset()
                i += 2
            }
        }
    }

    private fun banded(item: Item.Banded, colours: Colours, canvas: Canvas) {
        val p = item.path.parts
        bands.reset()
        var i = 0
        while (i < item.path.size) when (p[i]) {
            Path.LINE -> {
                bands.line(p[i + 2], p[i + 3], p[i + 4], p[i + 5], p[i + 1])
                i += 6
            }
            Path.CURVE -> {
                p.copyInto(curve, 0, i + 2, i + 10)
                bands.curve(curve, p[i + 1])
                i += 10
            }
            else -> {
                bands.left(p[i + 2], p[i + 1])
                i += 3
            }
        }
        if (item.entries.isEmpty()) return
        for ((k, entry) in item.entries.withIndex()) shades[k] = colours.shade(entry)
        bands.fill(canvas, shades)
    }

    private fun label(item: Item.Label, canvas: Canvas) {
        for (letter in letters(item.text, item.x, item.y, WHITE, NO_INKS, font, shadow = false)) {
            val rows = font.rows(letter.code)
            for (j in rows.indices) for (i in 0..7) if (rows[j].toInt() and (0x80 shr i) != 0) {
                val at = Canvas.WIDTH * (letter.y + j) + letter.x + i
                if (at in 0..<Canvas.WIDTH * Canvas.HEIGHT) canvas.pixels[at] = letter.colour.toByte()
            }
        }
    }

    private companion object {
        const val WHITE = 15
        val NO_INKS = ByteArray(0)
    }
}
