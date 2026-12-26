@file:OptIn(ExperimentalWasmJsInterop::class)

package dev.pelotasplus.frontier.ui

import dev.pelotasplus.frontier.audio.Played
import dev.pelotasplus.frontier.audio.Renderer
import kotlinx.browser.document
import kotlinx.browser.window
import org.khronos.webgl.Float32Array
import org.khronos.webgl.set

actual fun soundOutput(): SoundOutput = PageOutput(::newContext)

/** Makes the samples a little ahead, in short pieces that play one after the other. When the context fails it is silent until [tryAgain]. */
internal class PageOutput(private val open: () -> AudioContext?) : SoundOutput {
    private var context: AudioContext? = null
    private var rate = 0.0
    private lateinit var renderer: Renderer

    /** Up to when there are samples, by the context's clock, and while that stands still by the page's. */
    private var end = 0.0
    private var heardAt = window.performance.now()

    /** For the tests. */
    internal val isOpen get() = context != null
    internal val waiting get() = if (isOpen) renderer.waiting else 0

    init {
        tryAgain()
        // Browsers let a page sound only after the player did something, and only inside the page's own event; those of Compose come too
        // late. In the capture phase, before the canvas takes them. Never removed: Kotlin does not promise that this works.
        for (event in listOf("pointerdown", "touchend", "click", "keydown")) document.addEventListener(event, { wake() }, true)
        document.addEventListener("visibilitychange", { isResting = isHidden() })
        window.setInterval({ render(); null }, EACH)
    }

    /** The button for the sound was pressed: that lets a new context sound as well. */
    override fun tryAgain() {
        if (isOpen) return
        context = open()
        safely {
            rate = it.sampleRate
            renderer = Renderer(rate.toInt())
            end = 0.0
        }
    }

    private fun safely(what: (AudioContext) -> Unit) {
        try {
            context?.let(what)
        } catch (e: Throwable) {
            println("No sound: $e")
            context = null
        }
    }

    override var isResting = false
        set(value) {
            if (value == field) return
            field = value
            heardAt = window.performance.now()
            safely { if (value) it.suspend() else it.resume() }
        }

    override fun post(played: Played) { if (isOpen) renderer.post(played) }

    internal fun render() {
        val now = window.performance.now()
        val passed = minOf((now - heardAt) / 1000, MOST)
        heardAt = now
        if (!isResting) safely { it.renders(passed) }
    }

    private fun AudioContext.renders(passed: Double) {
        // Nobody hears it yet: the time goes by all the same, so that the first click finds the tune where it is.
        if (state != "running") return repeat((passed * rate).toInt()) { renderer.next() }
        end = maxOf(end, currentTime)
        while (end < currentTime + AHEAD) {
            val buffer = createBuffer(1, CHUNK, rate)
            val samples = buffer.getChannelData(0)
            for (i in 0..<CHUNK) samples[i] = renderer.next()
            play(buffer, end)
            end += CHUNK / rate
        }
    }

    private fun AudioContext.play(buffer: AudioBuffer, at: Double) = createBufferSource().let {
        it.buffer = buffer
        it.connect(destination)
        it.start(at)
    }

    private fun wake() = safely {
        if (!isResting && it.state != "running") {
            it.resume()
            // Safari also wants something played.
            it.play(it.createBuffer(1, 1, rate), 0.0)
        }
    }

    private companion object {
        /** In seconds. A pass that takes longer is heard as a gap. */
        const val AHEAD = 0.1
        const val MOST = 0.2
        const val CHUNK = 512
        const val EACH = 20
    }
}

/** Null where there is none, or no more of them are given. */
private fun newContext(): AudioContext? = js("(() => { try { return new AudioContext() } catch (e) { return null } })()")

private fun isHidden(): Boolean = js("document.hidden")

internal external interface AudioContext : JsAny {
    val sampleRate: Double
    val currentTime: Double
    val state: String
    val destination: JsAny
    fun createBuffer(channels: Int, length: Int, sampleRate: Double): AudioBuffer
    fun createBufferSource(): AudioBufferSourceNode
    fun resume()
    fun suspend()
}

internal external interface AudioBuffer : JsAny {
    fun getChannelData(channel: Int): Float32Array
}

internal external interface AudioBufferSourceNode : JsAny {
    var buffer: AudioBuffer
    fun connect(destination: JsAny)
    fun start(at: Double)
}
