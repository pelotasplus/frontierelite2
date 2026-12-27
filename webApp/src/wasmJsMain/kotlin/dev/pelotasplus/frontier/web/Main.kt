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
import dev.pelotasplus.frontier.ui.Kept
import dev.pelotasplus.frontier.ui.Settings
import dev.pelotasplus.frontier.ui.soundOutput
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

/** The page's: what is drawn may be lost and made anew. */
private val kept = Kept(soundOutput())

@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    val screen = document.createElement("div") as HTMLElement
    screen.style.width = "100%"
    screen.style.height = "100%"
    document.body!!.appendChild(screen)
    var isShown by mutableStateOf(true)
    ComposeViewport(screen) { if (isShown) App(BrowserStore, BrowserSaves, ::pickFiles, kept = kept, settings = BrowserSettings) }
    withCanvas { canvas ->
        canvas.focus()
        // Browsers take the graphics away from tabs in the background, and Compose would stay blank for good.
        canvas.addEventListener("webglcontextlost", {
            // It can come more than once.
            if (isShown) {
                isShown = false
                whenVisible {
                    screen.remove()
                    main()
                }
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
        keepGame(files, onDone)
    }

    private fun kept(onDone: (Map<String, ByteArray>?) -> Unit) = readKept("files") { onDone(it?.ifEmpty { null }) }
}

/** A page may be refused even this. */
private object BrowserSettings : Settings {
    override fun load(onDone: (String?) -> Unit) = onDone(stored("frontier-sound"))
    override fun keep(words: String) = store("frontier-sound", words)
}

private fun stored(name: String): String? = js("(() => { try { return localStorage.getItem(name) } catch (e) { return null } })()")
private fun store(name: String, value: String) { js("try { localStorage.setItem(name, value) } catch (e) { }") }

/** The development server names what is in game-data/ (webpack.config.d); elsewhere this finds nothing. */
private fun served(onDone: (Map<String, ByteArray>?) -> Unit) = fetch("game-data/files.txt") { list ->
    // Some servers answer a missing file with their start page: no line of it is such a name.
    val names = list?.decodeToString().orEmpty().lines().filter(GameFiles::mayHold)
    val files = LinkedHashMap<String, ByteArray>()
    fun next(at: Int) {
        val name = names.getOrNull(at) ?: return onDone(files.ifEmpty { null })
        fetch("game-data/" + encoded(name)) { data ->
            if (data != null) files[name] = data
            next(at + 1)
        }
    }
    next(0)
}

private fun encoded(name: String): String = js("encodeURIComponent(name)")

private fun fetch(address: String, onDone: (ByteArray?) -> Unit) {
    val request = XMLHttpRequest()
    request.open("GET", address)
    request.responseType = XMLHttpRequestResponseType.ARRAYBUFFER
    request.onload = { onDone(if (request.status.toInt() == 200) (request.response as ArrayBuffer).toByteArray() else null) }
    request.onerror = { onDone(null) }
    request.send()
}

/** The files are read in the browser and sent nowhere. */
private fun pickFiles(onFiles: (Map<String, ByteArray>?) -> Unit) = choose(true) { chosen -> read(chosen.filter { GameFiles.mayHold(it.name) }, onFiles) }

/** The browser's own window for files. */
internal fun choose(isMany: Boolean, onChosen: (List<File>) -> Unit) {
    val input = document.createElement("input") as HTMLInputElement
    input.type = "file"
    input.multiple = isMany
    input.onchange = { onChosen(input.files?.let { list -> (0 until list.length).mapNotNull { list[it] } }.orEmpty()) }
    input.click()
}

internal fun read(chosen: List<File>, onFiles: (Map<String, ByteArray>?) -> Unit) {
    val files = LinkedHashMap<String, ByteArray>()
    fun next(at: Int) {
        val file = chosen.getOrNull(at) ?: return onFiles(files)
        val reader = FileReader()
        reader.onload = {
            files[file.name] = (reader.result as ArrayBuffer).toByteArray()
            next(at + 1)
        }
        reader.onerror = { onFiles(null) }
        // A wrong choice must not fill the memory.
        reader.readAsArrayBuffer(file.slice(0, GameFiles.MOST + 1))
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

internal fun ArrayBuffer.toByteArray(): ByteArray = Int8Array(this).toByteArray()

internal fun Int8Array.toByteArray(): ByteArray = ByteArray(length) { this[it] }

internal fun ByteArray.toInt8Array(): Int8Array = Int8Array(size).also { for (at in indices) it[at] = this[at] }
