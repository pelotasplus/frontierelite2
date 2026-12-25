package dev.pelotasplus.frontier

import dev.pelotasplus.frontier.data.GameFiles
import dev.pelotasplus.frontier.data.Program
import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assume

/** The player's game and what was taken out of it, for tests. They skip where a folder is missing. */
object Original {
    fun folder(property: String): File {
        val folder = File(System.getProperty(property) ?: "missing")
        if (!folder.isDirectory) {
            println("Skipped: no folder $folder ($property)")
            Assume.assumeTrue("no folder $folder", false)
        }
        return folder
    }

    val files: Map<String, ByteArray> by lazy { folder("frontier.game.dir").listFiles()!!.filter { it.isFile }.associate { it.name to it.readBytes() } }
    val program: Program by lazy { GameFiles.open(files) }

    fun export(name: String): JsonObject = Json.parseToJsonElement(folder("frontier.exports.dir").resolve("$name.json").readText()).jsonObject

    /** The [size] bytes at an address of the documentation, like "data:09e8". */
    fun at(address: String, size: Int): ByteArray {
        val (segment, place) = address.split(':')
        return program[segment].copy(place.toInt(16), size)
    }
}

fun JsonObject.list(name: String): JsonArray = getValue(name).jsonArray
fun JsonObject.text(name: String): String = getValue(name).jsonPrimitive.content
fun JsonObject.int(name: String): Int = text(name).toInt()
val JsonElement.obj: JsonObject get() = jsonObject
val JsonElement.int: Int get() = jsonPrimitive.content.toInt()

@OptIn(ExperimentalStdlibApi::class)
val JsonElement.bytes: ByteArray get() = jsonPrimitive.content.hexToByteArray()
