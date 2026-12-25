package dev.pelotasplus.frontier.draw.model

import dev.pelotasplus.frontier.data.Bytes
import dev.pelotasplus.frontier.data.Program

/** The three lists of models: what stands in space, letters and small things, and the scenes of the opening. */
enum class ModelTable(internal val segment: String, internal val at: Int) { GAME("seg_42aa", 0x4), SMALL("seg_214b", 0x8106), INTRO("el2m08", 0x3B0) }

/** A pair of points, or one of a kind that is made from others. */
class ShapePoint(val kind: Int, val x: Int, val y: Int, val z: Int)

/** The direction a side looks in, and a point of that side. */
class ShapeNormal(val point: Int, val x: Int, val y: Int, val z: Int)

/** The words of the head by their meaning; what a short head does not have is null. */
class ShapeHead(
    val program: Int, val points: Int, val pairs: Int, val normals: Int, val marks: Int, val fine: Int, val coarse: Int, val view: Int, val nothing: Int?,
    val colour: Int?, val dot: Int?, val radius: Int?, val hullRadius: Int?, val hull: Int?, val flight: Int?,
)

/** One model. [programs] has its own program first; an alphabet has one for each letter instead. */
class Shape internal constructor(
    val table: ModelTable, val number: Int, val image: Bytes, val address: Int, val head: ShapeHead, val points: List<ShapePoint>, val normals: List<ShapeNormal>,
    val programs: List<List<Step>>,
) {
    /** A word of the head; past the end of a short head the original reads the points behind it. */
    fun headWord(at: Int): Int = image.u16(address + at)

    internal fun with(points: List<ShapePoint>) = Shape(table, number, image, address, head, points, normals, programs)

    companion object {
        private const val SHORT = 0x10
        private const val LETTERS = 0x20

        fun point(data: Bytes, at: Int) = ShapePoint(data.u8(at + 1), data.s8(at), data.s8(at + 3), data.s8(at + 2))

        /** The model at [at] in [image]. */
        fun read(image: Bytes, at: Int, table: ModelTable, number: Int, alphabet: Boolean = false): Shape {
            val size = image.u16(at + 2)
            fun word(i: Int) = image.u16(at + 2 * i)
            fun long(i: Int) = if (size == SHORT) null else word(i)
            val head = ShapeHead(word(0), size, word(2), word(3), word(4), word(5), word(6), word(7), long(8), long(9), long(10), long(11), long(12), long(13), long(14))
            val points = List(head.pairs shr 6) { point(image, at + size + 4 * it) }
            val normals = List(if (head.normals != 0) (head.marks - 4) / 4 else 0) {
                val n = at + head.normals + 4 * it
                ShapeNormal(image.u8(n + 1), image.s8(n), image.s8(n + 3), image.s8(n + 2))
            }
            val programs = if (alphabet) List((size - LETTERS) / 2 - 1) { readSteps(image, at + image.u16(at + LETTERS + 2 * it), at) }
                else listOf(readSteps(image, at + head.program, at))
            return Shape(table, number, image, at, head, points, normals, programs)
        }
    }
}

/** The models of the player's files, each read once. */
class Shapes(private val program: Program) {
    private val known = HashMap<Int, Shape>()

    /** Models count in twos. */
    val numbers: Map<ModelTable, List<Int>> = ModelTable.entries.associateWith { table ->
        (0..<2 * MOST step 2).filter { program[table.segment].u16(table.at + it) != 0 }
    }

    operator fun get(table: ModelTable, number: Int): Shape = known.getOrPut(number * ModelTable.entries.size + table.ordinal) {
        require(number in numbers.getValue(table)) { "No model ${number.toString(16)} in the table $table" }
        val image = program[table.segment]
        Shape.read(image, table.at + image.u16(table.at + number), table, number, table == ModelTable.SMALL && number < ALPHABETS)
    }

    fun has(table: ModelTable, number: Int) = number in numbers.getValue(table)

    private companion object {
        const val MOST = 240
        const val ALPHABETS = 4
    }
}
