@file:OptIn(ExperimentalWasmJsInterop::class)

package dev.pelotasplus.frontier.measure

private fun fetched(name: String, done: (JsAny, Int) -> Unit): Unit = js("{ fetch(name).then(a => a.arrayBuffer()).then(b => done(new Int8Array(b), b.byteLength)); }")

private fun at(data: JsAny, place: Int): Byte = js("data[place]")

/** measure.bin lies beside the page. */
fun main() = fetched("measure.bin") { data, size -> measure(ByteArray(size) { at(data, it) }) }
