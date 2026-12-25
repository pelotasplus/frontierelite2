package dev.pelotasplus.frontier

import dev.pelotasplus.frontier.data.GameFiles
import dev.pelotasplus.frontier.data.ImportException
import dev.pelotasplus.frontier.data.Program
import dev.pelotasplus.frontier.data.modelHead
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class ProgramTest {
    /** Programs the app does not read. */
    private fun left(address: String) = address.startsWith("el2rol:") || address.startsWith("el2setup:")

    @Test fun everyTable() {
        val sizes = mapOf("u8" to 1, "u16" to 2, "u32" to 4)
        val rows = Original.export("tables").list("tables").map { it.obj }.filterNot { left(it.text("at")) }
        for (row in rows) {
            val raw = row["raw"]?.bytes
            val size = sizes.getValue(row.text("type")) * row.int("many")
            if (raw == null) assertEquals("true", row.text("zero_at_start"), row.text("at")) else assertEquals(size, raw.size, row.text("at"))
            assertContentEquals(raw ?: ByteArray(size), Original.at(row.text("at"), size), row.text("at"))
        }
        assertEquals(1058, rows.size)
    }

    @Test fun everyModel() {
        val shapes = Original.export("shapes")
        val models = listOf("game", "small", "intro").flatMap { shapes.list(it) }.map { it.obj }
        for (model in models) {
            val bytes = model.getValue("bytes").bytes
            assertContentEquals(bytes, Original.at(model.text("address"), bytes.size), model.text("address"))
        }
        assertEquals(353, models.size)
    }

    @Test fun everyLooseText() {
        val texts = Original.export("texts").list("loose").map { it.obj }.filterNot { left(it.text("address")) }
        for (text in texts) {
            val bytes = text.getValue("bytes").bytes
            assertContentEquals(bytes, Original.at(text.text("address"), bytes.size), text.text("address"))
        }
        assertEquals(276, texts.size)
    }

    @Test fun headsOfModels() {
        val full = Original.export("shapes").list("game").map { it.obj }.filter { "radius" in it.getValue("head").obj }
        for (model in full) {
            val said = model.getValue("head").obj
            val head = Original.program.modelHead(model.text("number").toInt(16))
            assertEquals(said.int("radius"), head.radius, model.text("number"))
            assertEquals(said.int("hull_radius"), head.secondRadius, model.text("number"))
            assertEquals(said.int("fine") + said.int("coarse"), head.exponent, model.text("number"))
            assertEquals(said.int("flight") != 0, head.controls != null, model.text("number"))
        }
        assertEquals(122, full.size)
        val ships = Original.export("ships").list("ships").map { it.obj }
        for (ship in ships) {
            val controls = Original.program.modelHead(ship.text("model").toInt(16)).controls!!
            assertContentEquals(ship.getValue("raw").bytes.copyOf(22), controls.flatMap { listOf(it.toByte(), (it shr 8).toByte()) }.toByteArray(), ship.text("name"))
        }
        assertEquals(41, ships.size)
    }

    private fun same(program: Program) {
        assertEquals(Original.program.names, program.names)
        for (name in program.names - "el2m12") assertContentEquals(Original.program[name].data, program[name].data, name)
        assertContentEquals(Original.program.pictures, program.pictures)
    }

    @Test fun namesInCapitalsAndInAFolder() = same(GameFiles.open(Original.files.mapKeys { "C:\\Games/FRONTIER\\" + it.key.uppercase() }))

    @Test fun aZipOfTheFolder() {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            fun put(name: String, data: ByteArray) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(data)
                zip.closeEntry()
            }
            put("Frontier/", ByteArray(0))
            for ((name, data) in Original.files) {
                put("__MACOSX/Frontier/$name", byteArrayOf(1, 2))
                put("Frontier/${name.uppercase()}", data)
            }
        }
        same(GameFiles.open(mapOf("Frontier.zip" to out.toByteArray())))
    }

    @Test fun ofTwoFilesTheRightOneIsTaken() {
        val files = Original.files.filterKeys { it in GameFiles.needed }
        same(GameFiles.open(files.mapKeys { "old/${it.key}" }.mapValues { byteArrayOf(1) } + files + files.mapKeys { "z/${it.key}" }.mapValues { byteArrayOf(2) }))
    }

    @Test fun bothKindsOfEl2m12() {
        val clean = Original.folder("frontier.exports.dir").resolveSibling("clean/el2m12.ovl").readBytes()
        val shipped = Original.files.getValue("el2m12.ovl")
        assertTrue(!clean.contentEquals(shipped))
        for (data in listOf(clean, shipped)) assertEquals(0x4C70, GameFiles.open(Original.files + ("el2m12.ovl" to data))["el2m12"].size)
    }

    @Test fun oneByteChangedIsRefused() {
        fun open(name: String, at: Int) = GameFiles.open(Original.files + (name to Original.files.getValue(name).copyOf().also { it[at] = (it[at] + 1).toByte() }))
        for (name in GameFiles.needed) {
            val message = assertFailsWith<ImportException>(name) { open(name, 0x1200.coerceAtMost(Original.files.getValue(name).size - 1)) }.message!!
            assertTrue(name in message && "another release" in message, message)
        }
        for (at in listOf(0x52, 0x53, 0x4C70)) open("el2m12.ovl", 0x200 + at)
        for (at in listOf(0x51, 0x54, 0x4C6F)) assertFailsWith<ImportException> { open("el2m12.ovl", 0x200 + at) }
    }

    @Test fun namesAnyMissingFile() {
        for (name in GameFiles.needed) {
            val problem = assertFailsWith<ImportException> { GameFiles.open(Original.files.filterKeys { !it.equals(name, ignoreCase = true) }) }
            assertEquals("$name is missing.", problem.message)
        }
    }
}
