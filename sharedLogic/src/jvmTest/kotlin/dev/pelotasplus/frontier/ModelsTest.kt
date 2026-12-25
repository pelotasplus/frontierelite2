package dev.pelotasplus.frontier

import dev.pelotasplus.frontier.draw.model.ModelTable
import dev.pelotasplus.frontier.draw.model.Shapes
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ModelsTest {
    private val shapes by lazy { Shapes(Original.program) }

    @Test fun everySetOfThisStepIsRead() {
        val sets = Original.folder("frontier.reference.dir").resolve("step2").list()!!.map { it.removeSuffix(".json.gz") }
        assertEquals(20, sets.size)
        for (set in sets) assertEquals(Reference.cases(set, "step2").size, Reference.stream(set).count(), set)
    }

    @Test fun everyModel() {
        var steps = 0
        for (case in Reference.stream("models")) {
            val table = ModelTable.valueOf(case.text("table").uppercase())
            val name = "$table ${case.text("number")}"
            val shape = shapes[table, case.text("number").toInt(16)]
            assertEquals(case.text("address").substringAfter(':').toInt(16), shape.address, name)
            val h = shape.head
            val ours = mapOf("program" to h.program, "points" to h.points, "pairs" to h.pairs, "normals" to h.normals, "marks" to h.marks, "fine" to h.fine,
                "coarse" to h.coarse, "view" to h.view, "nothing" to h.nothing, "colour" to h.colour, "dot" to h.dot, "radius" to h.radius,
                "hull_radius" to h.hullRadius, "hull" to h.hull, "flight" to h.flight).filterValues { it != null }
            assertEquals(case.json.getValue("head").obj.mapValues { it.value.bits }, ours, name)
            assertEquals(case.cases("points").map { listOf(it.int("kind"), it.int("x"), it.int("y"), it.int("z")) }, shape.points.map { listOf(it.kind, it.x, it.y, it.z) }, name)
            assertEquals(case.cases("normals").map { listOf(it.int("point"), it.int("x"), it.int("y"), it.int("z")) }, shape.normals.map { listOf(it.point, it.x, it.y, it.z) }, name)
            val programs = case.list("programs").map { p -> p.list.map { Case(it.obj) } }
            assertEquals(programs.size, shape.programs.size, name)
            for ((theirs, mine) in programs.zip(shape.programs)) {
                assertEquals(theirs.size, mine.size, name)
                for ((a, b) in theirs.zip(mine)) {
                    assertEquals(a.int("at"), b.at, name)
                    assertContentEquals(a.list("words").map { it.text.toInt(16) }.toIntArray(), b.words, name)
                    assertEquals(if (a.has("next")) a.int("next") else null, if (b.next < 0) null else mine[b.next].at, name)
                    steps++
                }
            }
        }
        assertEquals(353, shapes.numbers.values.sumOf { it.size })
        assertEquals(true, steps > 10_000, "$steps steps")
    }

    @Test fun aShortHeadReadsOn() {
        val shape = shapes[ModelTable.GAME, 4]
        assertEquals(null, shape.head.nothing)
        val raw = shape.points.take(2).flatMap { listOf(it.x and 0xFF, it.kind, it.z and 0xFF, it.y and 0xFF) }
        assertEquals(listOf(0, 2, 4).map { raw[it] or (raw[it + 1] shl 8) }, listOf(0x10, 0x12, 0x14).map(shape::headWord))
    }

    @Test fun aModelThatIsNotThere() {
        val said = assertFailsWith<IllegalArgumentException> { shapes[ModelTable.SMALL, 0x1F0] }.message!!
        assertEquals(true, "1f0" in said && "SMALL" in said, said)
        assertFailsWith<IllegalArgumentException> { shapes[ModelTable.GAME, 3] }
    }
}
