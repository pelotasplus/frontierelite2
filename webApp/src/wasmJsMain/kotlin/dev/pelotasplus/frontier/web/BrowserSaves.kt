@file:OptIn(ExperimentalWasmJsInterop::class)

package dev.pelotasplus.frontier.web

import dev.pelotasplus.frontier.ui.SaveStore
import org.khronos.webgl.Int8Array

/** Saves in this browser; they come and go as files. */
internal object BrowserSaves : SaveStore {
    override val takesFiles = true
    override fun load(onDone: (Map<String, ByteArray>?) -> Unit) = readKept("saves", onDone)
    override fun add(name: String, data: ByteArray, onDone: (Boolean) -> Unit) = keepSave(name, data, onDone)
    override fun delete(name: String, onDone: (Boolean) -> Unit) = deleteSave(name, onDone)

    override fun pick(onPicked: (String, ByteArray) -> Unit) = choose(false) { chosen ->
        // What the browser can not read is no save either.
        chosen.firstOrNull()?.let { file -> read(listOf(file)) { onPicked(file.name, it?.values?.firstOrNull() ?: ByteArray(0)) } }
    }

    override fun give(name: String, data: ByteArray) = download(name, data.toInt8Array())
}

private fun download(name: String, data: Int8Array): Unit = js(
    """{
    const address = URL.createObjectURL(new Blob([data], { type: "application/octet-stream" }));
    const link = document.createElement("a");
    link.href = address;
    link.download = name;
    document.body.appendChild(link);
    link.click();
    link.remove();
    setTimeout(() => URL.revokeObjectURL(address), 60000);
}"""
)
