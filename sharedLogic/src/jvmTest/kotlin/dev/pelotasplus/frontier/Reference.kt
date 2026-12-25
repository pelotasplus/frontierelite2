package dev.pelotasplus.frontier

import java.util.zip.GZIPInputStream
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Recordings of the original game, made by tools/appcases.py. */
object Reference {
    fun cases(set: String, step: String = "step1"): List<JsonObject> {
        val file = Original.folder("frontier.reference.dir").resolve("$step/$set.json.gz")
        val text = GZIPInputStream(file.inputStream()).use { it.readBytes().decodeToString() }
        return Json.parseToJsonElement(text).obj.list("cases").map { it.jsonObject }.also { check(it.isNotEmpty()) { "$file is empty" } }
    }
}

/** A number of up to 32 bits without sign, as the bits of an Int. */
val JsonElement.bits: Int get() = jsonPrimitive.content.toLong().toInt()
fun JsonObject.bits(name: String): Int = getValue(name).bits
