package dev.pelotasplus.frontier

import dev.pelotasplus.frontier.data.SaveFile
import dev.pelotasplus.frontier.game.NewGame
import dev.pelotasplus.frontier.game.Rules
import dev.pelotasplus.frontier.rules.State
import dev.pelotasplus.frontier.rules.files.*
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonNull

/** A disk as a recording has it: what is on it, what fails, how much room is left, and all that was asked of it. */
class RecordedDisk(json: JsonObject, files: List<ByteArray>, override val drives: String, override val drive: Char) : Disk {
    val folders = json.getValue("folders").obj.mapValues { (_, rows) ->
        rows.list.map { row -> row.list.let { DiskEntry(it[0].text, it[1].bits, it[2].text == "true") } }.toMutableList()
    }
    val data = json.getValue("data").obj.mapValues { files[it.value.bits] }.toMutableMap()
    private val fail = json.getValue("fail").obj.map { (call, error) -> call.toInt() to error.bits }.toMap()
    private val room = json.getValue("room").takeIf { it !is JsonNull }?.bits
    private val here = json.getValue("here").text
    val calls = ArrayList<Pair<Int, String>>()

    private fun asked(what: Int, name: String = "") {
        calls += what to name
        fail[what]?.let { throw DiskError(it) }
    }

    private fun folder(name: String) = folders[name.uppercase().substringBeforeLast('\\', "") + "\\"]
    private fun last(name: String) = name.uppercase().substringAfterLast('\\')

    override fun current(): String { asked(0x47); return here.drop(3).removeSuffix("\\") }
    override fun isThere(name: String): Boolean {
        try { asked(0x4E, name) } catch (_: DiskError) { return false }
        return folders[here].orEmpty().any { it.name == name.uppercase() }
    }
    override fun find(path: String, folders: Boolean): List<DiskEntry> {
        asked(0x4E, "$path*.*")
        return this.folders[path].orEmpty().filter { folders || !it.isFolder }.ifEmpty { throw DiskError(0x12) }
    }
    override fun open(name: String): Int {
        asked(0x3D, name)
        val rows = folder(name) ?: throw DiskError(3)
        return (rows.firstOrNull { it.name == last(name) && !it.isFolder } ?: throw DiskError(2)).size
    }
    override fun read(name: String, size: Int): ByteArray { asked(0x3F); return (data[name.uppercase()] ?: ByteArray(0)).let { it.copyOf(minOf(size, it.size)) } }
    override fun create(name: String) {
        asked(0x3C, name)
        (folder(name) ?: throw DiskError(3)) += DiskEntry(last(name), 0, false)
        data[name.uppercase()] = ByteArray(0)
    }
    override fun write(name: String, data: ByteArray): Int {
        asked(0x40)
        val kept = data.copyOf(minOf(data.size, room ?: data.size))
        this.data[name.uppercase()] = kept
        val rows = folder(name)!!
        rows.indices.filter { rows[it].name == last(name) }.forEach { rows[it] = DiskEntry(last(name), kept.size, false) }
        return kept.size
    }
    override fun close(name: String) { calls += 0x3E to "" }
    override fun delete(name: String) {
        asked(0x41, name)
        val rows = folder(name)
        val found = rows?.firstOrNull { it.name == last(name) && !it.isFolder } ?: throw DiskError(2)
        rows.remove(found)
        data.remove(name.uppercase())
    }
}

/** The preferences and the files of the original on 1,600 disks. */
class FilingTest {
    private val set = Reference.head("disk", "step4")
    private val base = unpack(set.getValue("base").text)
    private val files = set.list("files").map { unpack(it.text) }
    /** What drawing left, the second copy of the colour behind, and a word that the original never writes. */
    private val skip = ranges(set.list("skip")) + listOf(0x8931..0x8933, 0x5BEF..0x5BF0)

    @Test fun everyDiskCase() {
        val cases = set.list("cases").map { Case(it.obj) }
        assertEquals(1600, cases.size)
        val wrong = cases.mapNotNull { case ->
            val found = try { wrong(case) } catch (e: Exception) { e.stackTraceToString().lines().take(7).joinToString(" ") }
            found?.let { "${case.name} (${case.int("code").toString(16)}h): $it" }
        }
        assertTrue(wrong.isEmpty(), "${wrong.size} of ${cases.size}\n" + wrong.take(12).joinToString("\n"))
    }

    private fun wrong(case: Case): String? {
        val before = Changes.of(case.list("before")).over(base)
        val state = State.of(Original.program)
        state.load(before)
        case.bytes("stack").copyInto(state.stack)
        case.bytes("rest").copyInto(state.rest)
        val disk = RecordedDisk(case.json.getValue("disk").obj, files, state.world.data.drop(0x8921).takeWhile { it.toInt() != 0 }.map { it.toInt().toChar() }.joinToString(""), state.world.data[0x892A].toInt().toChar())
        val heard = Heard()
        val rules = Rules(state, Recorded.scenery, disk, heard)
        val filing = rules.filing
        filing.load(case.bytes("table"), case.int("count"), case.int("error"))
        val shown = ArrayList<List<Int?>>()
        fun look() { filing.notice?.takeIf { it.text != Filing.DELETING }?.let { shown += listOf(it.text, it.error) } }
        val code = case.int("code")
        var out = After.STAY
        when (case.text("entry")) {
            "el2m10:0ebc" -> {
                state.loop.waitingKey = 0
                out = filing.pass(code)
                if (out == After.NOT_TAKEN) state.loop.waitingKey = code
            }
            "el2m10:0e27" -> filing.escape()
            "el2m10:0ded" -> filing.close()
            "main:2422" -> filing.goOn()
            else -> if (code != 0) out = filing.openFrom(code) else filing.first()
        }
        look()
        val letters = case.ints("letters").iterator()
        while (filing.isWaiting) {
            assertEquals(After.STAY, out)
            filing.pass(0)
            out = filing.pass(letters.nextInt())
            if (filing.isWaiting && !filing.isTyping) look()
        }
        if (case.name in WILD) {
            // The original writes over all of its memory; ours refuses the file and changes nothing but the name of the last one.
            val changed = Performer.differences(state.snapshot(), before, skip + listOf(0x5BDB..0x5BF4, 0x8908..0x8908))
            return if (shown == listOf(listOf(Filing.NOT_A_SAVE, null)) && changed.isEmpty()) null else "$shown, $changed"
        }
        val wanted = if (case.has("out")) mapOf("loaded" to After.LOADED, "ended" to After.ENDED).getValue(case.text("out")) else After.STAY
        if ((if (out == After.NOT_TAKEN) After.STAY else out) != wanted) return "it ends with $out, not $wanted"
        val theirs = Changes.of(case.list("after")).over(before)
        Performer.differences(state.snapshot(), theirs, skip).let { if (it.isNotEmpty()) return "${it.size}: ${it.take(20)}" }
        if (wanted == After.LOADED) {
            val (stack, rest) = case.list("loaded").map { unpack(it.text) }
            if (!stack.contentEquals(state.stack) || !rest.contentEquals(state.rest)) return "the line about the star, or what is behind the things"
        }
        fun pairs(key: String) = case.list(key).map { row -> row.list.map { if (it is JsonNull) null else it.bits } }
        val calls = heard.calls.map { listOf(it.slot, it.given.firstOrNull()?.and(0xFFFF)) }
        if (calls != pairs("heard")) return "heard $calls, not ${pairs("heard")}"
        if (shown != pairs("shown")) return "said $shown, not ${pairs("shown")}"
        val rows = filing.rows.map { listOf(it.sort.ordinal * 2, it.name, if (it.sort == Sort.FILE) it.size else 0) }
        val listed = case.list("rows").map { row -> row.list.let { listOf(it[0].bits, unpack(it[1].text).decodeToString(), it[2].bits) } }
        if (rows != listed) return "rows $rows, not $listed"
        return wrongDisk(disk, case)
    }

    private fun wrongDisk(disk: RecordedDisk, case: Case): String? {
        val json = case.json.getValue("disk after").obj
        val after = RecordedDisk(json, files, "", 'C')
        val calls = json.list("calls").map { it.list[0].bits to it.list[1].text }
        if (disk.calls != calls) return "asked ${disk.calls}, not $calls"
        fun Map<String, List<DiskEntry>>.told() = mapValues { (_, rows) -> rows.map { Triple(it.name, it.size, it.isFolder) } }
        if (disk.folders.told() != after.folders.told()) return "other files"
        if (disk.data.keys != after.data.keys) return "contents of ${disk.data.keys}"
        // A save's odd byte is whatever stood behind it.
        fun isSame(a: ByteArray, b: ByteArray) = a.contentEquals(b) || SaveFile.read(a)?.parts.orEmpty().zip(SaveFile.read(b)?.parts.orEmpty())
            .let { it.isNotEmpty() && it.all { (x, y) -> x.contentEquals(y) } }
        return disk.data.keys.firstOrNull { !isSame(disk.data.getValue(it), after.data.getValue(it)) }?.let { "$it has other bytes" }
    }

    // ------------------------------------------------------------- on our own disk

    private val good = Reference.head("saves", "step4").list("cases").map { Case(it.obj) }
    private fun save(name: String) = good.first { it.name == name }.bytes("file")

    private class Place(files: Map<String, ByteArray> = emptyMap()) {
        val changed = ArrayList<Pair<String, ByteArray?>>()
        val disk = SaveFolder(files) { name, data -> changed += name to data }
        val state = State.of(Original.program)
        val rules = Rules(state, Recorded.scenery, disk)
        val filing = rules.filing

        init { NewGame(rules).apply { first() }.start(1) }

        fun open(key: Int) {
            filing.escape()
            filing.escape()
            filing.pass(key)
        }
        fun press(vararg keys: Int) = keys.map(filing::pass).last()
        fun row(name: String) = 0x80 + filing.rows.indexOfFirst { it.name == name }
    }

    @Test fun savesAndLoadsAgain() {
        val place = Place()
        place.open(SAVE)
        assertEquals("C:", place.filing.rows[0].name)
        assertEquals(After.STAY, place.press(ENTER))
        assertNull(place.filing.notice)
        val (name, data) = place.changed.single()
        assertEquals("JAMESON._01", name)
        val before = assertNotNull(SaveFile.read(data!!))
        assertEquals("JAMESON._01", place.filing.rows.last().name)
        // The next one has another ending.
        place.press(ENTER)
        assertEquals(listOf("JAMESON._01", "JAMESON._02"), place.changed.map { it.first })
        place.state.career.money = 5
        place.press(LOAD)
        assertEquals(After.LOADED, place.press(place.row("JAMESON._01")))
        for ((n, part) in place.state.toSave().parts.withIndex()) if (n != GLOBALS) assertContentEquals(before.parts[n], part)
        assertEquals(1000, place.state.career.money)
    }

    /** A file that is there is never written over. */
    @Test fun neverWritesOver() {
        val place = Place(mapOf("JAMESON._01" to byteArrayOf(1, 2, 3)))
        place.open(SAVE)
        place.press(ENTER)
        assertEquals(0x940E, place.filing.notice?.text)
        assertTrue(place.changed.isEmpty())
        place.press(' '.code)
        assertNull(place.filing.notice)
    }

    @Test fun afterNinetyNineComesNought() {
        val place = Place()
        fun ending() = place.state.files.ending
        place.state.files.ending = "._98"
        place.open(SAVE)
        place.press(ENTER)
        assertEquals("._99", ending())
        place.press(ENTER)
        assertEquals("._00", ending())
        assertEquals(listOf("JAMESON._98", "JAMESON._99"), place.changed.map { it.first })
    }

    @Test fun typingAName() {
        val place = Place()
        place.open(SAVE)
        place.press(NAME)
        assertTrue(place.filing.isTyping)
        fun name() = place.state.career.name.decodeToString()
        assertEquals("Jameson", name())
        repeat(9) { place.press(8) }
        assertEquals("", name())
        for (c in "aZ_9é \u0001") place.press(c.code)
        assertEquals("aZ_9", name())
        for (c in "12345") place.press(c.code)
        assertEquals("aZ_91234", name())
        place.press(ENTER)
        assertTrue(!place.filing.isTyping)
        place.press(ENTER)
        assertEquals("AZ_91234._01", place.changed.single().first)
        assertEquals("AZ_91234", place.state.career.shouted.decodeToString())
    }

    /** A name without letters is an ending alone. */
    @Test fun anEmptyName() {
        val place = Place()
        place.open(SAVE)
        place.press(NAME, 8, 8, 8, 8, 8, 8, 8, ENTER, ENTER)
        assertEquals("._01", place.changed.single().first)
        place.press(LOAD)
        assertEquals(After.LOADED, place.press(place.row("._01")))
    }

    @Test fun noMoreThanSixtyFourRows() {
        val place = Place((1..90).associate { "A$it" to save("jameson._01") })
        place.open(LOAD)
        assertEquals(64, place.filing.rows.size)
        assertEquals(After.LOADED, place.press(0x80 + 63))
    }

    @Test fun whatIsNoSaveIsRefused() {
        val odd = save("lone-zero._01")
        val sick = assertNotNull(SaveFile.read(save("0OWN4._01"))).also { it.globals[0x2079 - 0x1FC1] = 200.toByte() }.write()
        val place = Place(mapOf("TEXT.TXT" to ByteArray(1000) { 65 }, "SMALL" to ByteArray(10), "LARGE" to ByteArray(60_000), "ODD" to odd, "SICK" to sick, "NONE" to ByteArray(0)))
        place.open(LOAD)
        for (name in listOf("TEXT.TXT", "SMALL", "LARGE", "ODD", "SICK", "NONE")) {
            val before = place.state.snapshot()
            assertEquals(After.STAY, place.press(place.row(name)), name)
            assertEquals(Filing.NOT_A_SAVE, place.filing.notice?.text, name)
            assertEquals(emptyList(), Performer.differences(place.state.snapshot(), before, listOf(0x5BDB..0x5BF4)), name)
            place.press(ENTER)
        }
    }

    @Test fun deletesWhenAsked() {
        val place = Place(mapOf("A._01" to save("jameson._01")))
        place.open(DELETE)
        place.press(place.row("A._01"))
        assertEquals("A._01", place.filing.notice?.name?.decodeToString())
        place.press('n'.code)
        assertTrue(place.changed.isEmpty())
        place.press(place.row("A._01"), 'y'.code)
        assertEquals(listOf<Pair<String, ByteArray?>>("A._01" to null), place.changed)
        assertTrue(place.filing.rows.none { it.name == "A._01" })
    }

    /** Out of the folder and back in; the root takes nothing. */
    @Test fun otherFolders() {
        val place = Place()
        place.open(SAVE)
        val parent = 0x80 + place.filing.rows.indexOfFirst { it.sort == Sort.PARENT }
        place.press(parent)
        assertEquals("C:\\", place.state.files.path)
        assertEquals(listOf("\\COMMANDR"), place.filing.rows.filter { it.sort == Sort.FOLDER }.map { it.name })
        place.press(parent)
        assertEquals("C:\\", place.state.files.path)
        place.press(ENTER)
        assertNotNull(place.filing.notice)
        assertTrue(place.changed.isEmpty())
        place.press(ENTER)
        place.press(place.row("\\COMMANDR"), ENTER)
        assertEquals(1, place.changed.size)
        place.press(place.row("C:"))
        assertEquals("C:\\", place.state.files.path)
    }

    // ------------------------------------------------------------- the switches

    @Test fun whatTheSwitchesDo() {
        val place = Place()
        val state = place.state
        place.filing.escape()
        place.filing.escape()
        fun turned(key: Int, get: () -> Boolean) {
            val before = get()
            place.press(key)
            assertEquals(!before, get(), key.toString(16))
            place.press(key)
            assertEquals(before, get(), key.toString(16))
        }
        val dust = state.things.first { it.flag == 0 }
        dust.flag = 0x29
        state.time.passing = 1
        turned(0x85) { state.preferences.hasDust }
        assertEquals(0, dust.flag)
        assertEquals(0, state.time.passing)
        turned(0x86) { state.world.sky }
        turned(0x87) { state.world.outsideTurns }
        turned(0x88) { state.preferences.isSideReversed }
        turned(0x89) { state.preferences.isUpReversed }
        turned(0xA9) { state.preferences.isTurningFlat }
        turned(0x9A) { state.preferences.hasSquares }
        turned(0x9B) { state.preferences.hasSquaresOnShips }
        turned(0x9C) { state.files.ending.isEmpty() }
        val details = (0x81..0x84).map { place.press(it); state.world.detail.toList() }
        assertEquals(listOf(listOf(-2, -4, 0x4200), listOf(-1, -2, 0x4100), listOf(0, 0, 0x4030), listOf(1, 2, 0)), details)
        assertEquals(After.NOT_TAKEN, place.press(0x90))
    }

    private companion object {
        /** A damaged file whose runs of zeros do not fit: one ends the original, the other leaves it running with a memory full of it. */
        val WILD = setOf("el2m10:0ebc 387", "el2m10:0ebc 809")
        const val LOAD = 0xF7
        const val SAVE = 0xF8
        const val DELETE = 0xF9
        const val NAME = 0xE0
        const val ENTER = 0x0D
        const val GLOBALS = 3
    }
}
