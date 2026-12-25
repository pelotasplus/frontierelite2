@file:OptIn(ExperimentalWasmJsInterop::class)

package dev.pelotasplus.frontier.web

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.window.ComposeViewport
import dev.pelotasplus.frontier.data.GameFiles
import dev.pelotasplus.frontier.ui.App
import dev.pelotasplus.frontier.ui.GameStore
import kotlinx.browser.document
import kotlinx.browser.window
import org.khronos.webgl.ArrayBuffer
import org.khronos.webgl.Int8Array
import org.khronos.webgl.get
import org.khronos.webgl.set
import org.w3c.dom.Element
import org.w3c.dom.HTMLElement
import org.w3c.dom.HTMLInputElement
import org.w3c.files.File
import org.w3c.files.FileReader
import org.w3c.files.get
import org.w3c.xhr.ARRAYBUFFER
import org.w3c.xhr.XMLHttpRequest
import org.w3c.xhr.XMLHttpRequestResponseType

/** No file of the game comes near this; a wrong choice must not fill the memory. */
private const val LARGEST = 16 * 1024 * 1024

@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    val screen = document.createElement("div") as HTMLElement
    screen.style.width = "100%"
    screen.style.height = "100%"
    document.body!!.appendChild(screen)
    var isShown by mutableStateOf(true)
    ComposeViewport(screen) { if (isShown) App(BrowserStore, ::pickFiles) }
    withCanvas { canvas ->
        canvas.focus()
        // Browsers take the graphics away from tabs in the background, and Compose would stay blank for good.
        canvas.addEventListener("webglcontextlost", {
            isShown = false
            whenVisible {
                screen.remove()
                main()
            }
        })
    }
}

/** The development server's game-data/ first, then what the player gave this browser. */
private object BrowserStore : GameStore {
    /** For a browser that keeps nothing, when the page has to be shown again. */
    private var picked: Map<String, ByteArray>? = null

    override fun load(onDone: (Map<String, ByteArray>?) -> Unit) {
        picked?.let { return onDone(it) }
        served { files -> if (files != null) onDone(files) else kept(onDone) }
    }

    override fun save(files: Map<String, ByteArray>, onDone: (Boolean) -> Unit) {
        picked = files
        val names = JsArray<JsString>()
        val contents = JsArray<Int8Array>()
        files.entries.forEachIndexed { i, (name, data) ->
            names[i] = name.toJsString()
            contents[i] = Int8Array(data.size).also { for (at in data.indices) it[at] = data[at] }
        }
        writeKept(names, contents, onDone)
    }

    private fun kept(onDone: (Map<String, ByteArray>?) -> Unit) = readKept { names, contents ->
        onDone(
            if (names == null || contents == null || names.length == 0) null
            else (0 until names.length).associate { names[it]!!.toString() to contents[it]!!.toByteArray() }
        )
    }
}

/** Any error of the browser's store counts as not kept. */
private fun writeKept(names: JsArray<JsString>, contents: JsArray<Int8Array>, onDone: (Boolean) -> Unit): Unit = js(
    """{
    try {
        const opening = indexedDB.open("frontier", 1);
        opening.onupgradeneeded = () => opening.result.createObjectStore("files");
        opening.onerror = () => onDone(false);
        opening.onsuccess = () => {
            const db = opening.result;
            try {
                const change = db.transaction("files", "readwrite");
                change.oncomplete = () => { db.close(); onDone(true); };
                change.onabort = () => { db.close(); onDone(false); };
                const files = change.objectStore("files");
                files.clear();
                for (let i = 0; i < names.length; i++) files.put(contents[i], names[i]);
            } catch (e) { db.close(); onDone(false); }
        };
    } catch (e) { onDone(false); }
}"""
)

/** Null and null when there is nothing, or the browser refuses, as some do in a private window. */
private fun readKept(onDone: (JsArray<JsString>?, JsArray<Int8Array>?) -> Unit): Unit = js(
    """{
    try {
        const opening = indexedDB.open("frontier", 1);
        opening.onupgradeneeded = () => opening.result.createObjectStore("files");
        opening.onerror = () => onDone(null, null);
        opening.onsuccess = () => {
            const db = opening.result;
            try {
                const look = db.transaction("files", "readonly");
                const names = look.objectStore("files").getAllKeys();
                const contents = look.objectStore("files").getAll();
                look.oncomplete = () => { db.close(); onDone(names.result, contents.result); };
                look.onabort = () => { db.close(); onDone(null, null); };
            } catch (e) { db.close(); onDone(null, null); }
        };
    } catch (e) { onDone(null, null); }
}"""
)

/** The development server has the game in game-data/ (webpack.config.d); elsewhere this finds nothing. */
private fun served(onDone: (Map<String, ByteArray>?) -> Unit) {
    val files = LinkedHashMap<String, ByteArray>()
    fun next(at: Int) {
        val name = GameFiles.needed.getOrNull(at) ?: return onDone(files)
        fetch(name) { small ->
            fun use(data: ByteArray?) {
                if (data != null) files[name] = data
                // Without the first there is no such folder. Some servers answer a missing file with their start page.
                if (at == 0 && (data == null || !isProgram(data))) onDone(null) else next(at + 1)
            }
            if (small != null && (at > 0 || isProgram(small))) use(small) else fetch(name.uppercase(), ::use)
        }
    }
    next(0)
}

private fun isProgram(data: ByteArray) = data.size > 2 && data[0] == 'M'.code.toByte() && data[1] == 'Z'.code.toByte()

private fun fetch(name: String, onDone: (ByteArray?) -> Unit) {
    val request = XMLHttpRequest()
    request.open("GET", "game-data/$name")
    request.responseType = XMLHttpRequestResponseType.ARRAYBUFFER
    request.onload = { onDone(if (request.status.toInt() == 200) (request.response as ArrayBuffer).toByteArray() else null) }
    request.onerror = { onDone(null) }
    request.send()
}

/** The files are read in the browser and sent nowhere. */
private fun pickFiles(onFiles: (Map<String, ByteArray>?) -> Unit) {
    val input = document.createElement("input") as HTMLInputElement
    input.type = "file"
    input.multiple = true
    input.onchange = {
        val chosen = input.files?.let { list -> (0 until list.length).mapNotNull { list[it] } }.orEmpty()
            .filter { it.size.toDouble() <= LARGEST }
        read(chosen, onFiles)
    }
    input.click()
}

private fun read(chosen: List<File>, onFiles: (Map<String, ByteArray>?) -> Unit) {
    val files = LinkedHashMap<String, ByteArray>()
    fun next(at: Int) {
        val file = chosen.getOrNull(at) ?: return onFiles(files)
        val reader = FileReader()
        reader.onload = {
            files[file.name] = (reader.result as ArrayBuffer).toByteArray()
            next(at + 1)
        }
        reader.onerror = { onFiles(null) }
        reader.readAsArrayBuffer(file)
    }
    next(0)
}

private fun whenVisible(action: () -> Unit) {
    if (!isHidden()) return action()
    // Stays registered: Kotlin does not promise that a listener can be removed again.
    var isDone = false
    document.addEventListener("visibilitychange", {
        if (!isDone && !isHidden()) {
            isDone = true
            action()
        }
    })
}

private fun isHidden(): Boolean = js("document.hidden")

/** Compose creates its canvas a little later, in a shadow root. */
private fun withCanvas(action: (HTMLElement) -> Unit) {
    val elements = document.querySelectorAll("body *")
    val canvas = (0 until elements.length).firstNotNullOfOrNull {
        (elements.item(it) as? Element)?.shadowRoot?.querySelector("canvas") as? HTMLElement
    }
    if (canvas != null) action(canvas) else window.requestAnimationFrame { withCanvas(action) }
}

private fun ArrayBuffer.toByteArray(): ByteArray = Int8Array(this).toByteArray()

private fun Int8Array.toByteArray(): ByteArray = ByteArray(length) { this[it] }
