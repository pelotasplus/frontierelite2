package dev.pelotasplus.frontier

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Bytes put over a snapshot of the state, each piece at its place. */
class Changes(private val pieces: List<Pair<Int, ByteArray>>) {
    val places: List<IntRange> get() = pieces.map { (at, bytes) -> at until at + bytes.size }

    fun over(snapshot: ByteArray): ByteArray = snapshot.copyOf().also { for ((at, bytes) in pieces) bytes.copyInto(it, at) }

    companion object {
        fun of(json: JsonArray) = Changes(json.map { it.list[0].bits to unpack(it.list[1].text) })
    }
}

/** Places in the data segment, first to last. */
fun ranges(json: JsonArray): List<IntRange> = json.map { it.list[0].bits until it.list[1].bits }

/** One call of a routine of the original: the state before it, what it changed, what it gave and [told]. [left] is what the original leaves open. */
class Call(val name: String, val call: String, val base: Int, val before: Changes, val after: Changes, val left: List<IntRange>, val args: List<Any?>,
           val told: Map<String, Any?>) {
    override fun toString() = "$name, $call $args"
}

class Calls(val bases: List<ByteArray>, val cases: List<Call>, val skipped: List<IntRange>) {
    fun before(call: Call) = call.before.over(bases[call.base])
}

/** One pass of a recorded flight at its three moments, each a whole snapshot; [left] is what stays open at each. */
class Passed(val moved: ByteArray, val drawn: ByteArray, val next: ByteArray, val left: List<List<IntRange>>)

/**
 * A recorded flight. [list] is what the builder of systems finds on the stack, [asked] the page, line and word of the manual
 * that lay there. Its [passes] are made one at a time.
 */
class Course(case: Case, val head: JsonObject) {
    val name = case.name
    val start = case.bytes("start")
    val list = case.bytes("list")
    val asked: IntArray? = if (case.has("asked")) case.ints("asked") else null
    private val rows = case.list("passes")
    /** What stays open at the end of the game. */
    val leftAtTheEnd = if (case.has("left")) ranges(case.list("left")) else emptyList()
    private val last: JsonArray? = if (case.has("end")) case.list("end").takeIf { it.isNotEmpty() } else null

    /** With the pass in which the game ends. */
    val size get() = rows.size + if (last != null) 1 else 0
    private var state = start

    private fun next(change: JsonElement) = Changes.of(change as JsonArray).over(state).also { state = it }

    val passes: Sequence<Passed> = sequence {
        state = start
        for (row in rows) {
            val states = row.list.take(3).map(::next)
            val left = row.list.getOrNull(3)?.list?.map { ranges(it as JsonArray) } ?: List(3) { emptyList() }
            yield(Passed(states[0], states[1], states[2], left))
        }
    }

    /** What was seen of the pass in which the game ends, and what it left; to be asked for after the [passes]. */
    val end: List<ByteArray>? get() = last?.map(::next)

    fun ranges(key: String) = ranges(head.list(key))
}

fun Reference.calls(set: String, step: String = "step3"): Calls {
    val file = head(set, step)
    return Calls(file.list("bases").map { unpack(it.text) }, file.list("cases").map { Case(it.obj) }.map { case ->
        Call(case.name, case.text("call"), case.int("base"), Changes.of(case.list("before")), Changes.of(case.list("after")),
            if (case.has("left")) ranges(case.list("left")) else emptyList(), plain(case.list("args")) as List<Any?>,
            case.json.getValue("told").obj.mapValues { plain(it.value) })
    }, ranges(file.list("skip")))
}

fun Reference.courses(name: String, step: String = "step3"): List<Course> {
    val file = head(name, step)
    return file.list("cases").map { Case(it.obj) }.map { Course(it, file) }
}

/** Numbers as Long, texts, yes and no, lists and maps. */
fun plain(json: kotlinx.serialization.json.JsonElement): Any? = when (json) {
    is JsonArray -> json.map(::plain)
    is JsonObject -> json.mapValues { plain(it.value) }
    is JsonPrimitive -> when {
        json.isString -> json.content
        json.content == "null" -> null
        json.content == "true" || json.content == "false" -> json.content == "true"
        else -> json.content.toLong()
    }
}
