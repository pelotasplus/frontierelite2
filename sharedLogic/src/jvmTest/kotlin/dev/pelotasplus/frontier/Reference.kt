package dev.pelotasplus.frontier

import java.util.Base64
import java.util.zip.GZIPInputStream
import java.util.zip.InflaterInputStream
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Recordings of the original game, made by tools/appcases.py. */
object Reference {
    fun cases(set: String, step: String = "step1"): List<JsonObject> =
        head(set, step).list("cases").map { it.jsonObject }.also { check(it.isNotEmpty()) { "$set is empty" } }

    /** The whole file of a set. */
    fun head(set: String, step: String): JsonObject {
        val file = Original.folder("frontier.reference.dir").resolve("$step/$set.json.gz")
        val text = GZIPInputStream(file.inputStream()).use { it.readBytes().decodeToString() }
        return Json.parseToJsonElement(text).obj
    }

    fun stream(set: String, step: String = "step2"): Sequence<Case> = cases(set, step).asSequence().map(::Case)
}

/** One case of step 2. Long pieces of bytes are packed; [bytes] reads both kinds. */
class Case(val json: JsonObject) {
    val name: String get() = text("name")

    fun has(key: String) = json[key] != null && json[key] !is JsonNull
    fun text(key: String) = json.getValue(key).jsonPrimitive.content
    fun int(key: String) = json.getValue(key).bits
    fun ints(key: String) = json.getValue(key).numbers()
    fun longs(key: String) = json.getValue(key).jsonArray.map { it.jsonPrimitive.content.toLong() }.toLongArray()
    fun list(key: String) = json.getValue(key).jsonArray
    fun cases(key: String) = list(key).map { Case(it.jsonObject) }
    fun bytes(key: String): ByteArray = unpack(text(key))
}

fun JsonElement.numbers(): IntArray = jsonArray.map { it.bits }.toIntArray()

fun unpack(text: String): ByteArray = if (text.startsWith("z")) InflaterInputStream(Base64.getDecoder().decode(text.substring(1)).inputStream()).readBytes()
    else ByteArray(text.length / 2) { text.substring(2 * it, 2 * it + 2).toInt(16).toByte() }

/** A number of up to 32 bits without sign, as the bits of an Int. */
val JsonElement.bits: Int get() = jsonPrimitive.content.toLong().toInt()
fun JsonObject.bits(name: String): Int = getValue(name).bits
val JsonElement.list: List<JsonElement> get() = jsonArray
val JsonElement.text: String get() = jsonPrimitive.content
