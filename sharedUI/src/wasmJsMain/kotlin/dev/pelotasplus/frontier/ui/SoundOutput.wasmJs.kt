@file:OptIn(ExperimentalWasmJsInterop::class)

package dev.pelotasplus.frontier.ui

import dev.pelotasplus.frontier.audio.Played
import dev.pelotasplus.frontier.audio.Renderer
import kotlinx.browser.document
import kotlinx.browser.window
import org.khronos.webgl.Float32Array
import org.khronos.webgl.set

actual fun soundOutput(): SoundOutput = newContext()?.let(::PageOutput) ?: NoOutput

/** Makes the samples a little ahead, in short pieces that play one after the other. */
private class PageOutput(private val context: AudioContext) : SoundOutput {
    private val rate = context.sampleRate
    private val renderer = Renderer(rate.toInt())

    /** Up to when there are samples, by the context's clock, and while that stands still by the page's. */
    private var end = 0.0
    private var heardAt = window.performance.now()

    init {
        // Browsers let a page sound only after the player did something, and only inside the page's own event; those of Compose come too
        // late. In the capture phase, before the canvas takes them. Never removed: Kotlin does not promise that this works.
        for (event in listOf("pointerdown", "touchend", "click", "keydown")) document.addEventListener(event, { wake() }, true)
        document.addEventListener("visibilitychange", { isResting = isHidden() })
        window.setInterval({ render(); null }, EACH)
    }

    override var isResting = false
        set(value) {
            if (value == field) return
            field = value
            heardAt = window.performance.now()
            if (value) context.suspend() else context.resume()
        }

    override fun post(played: Played) = renderer.post(played)

    private fun render() {
        val now = window.performance.now()
        val passed = minOf((now - heardAt) / 1000, MOST)
        heardAt = now
        if (isResting) return
        // Nobody hears it yet: the time goes by all the same, so that the first click finds the tune where it is.
        if (context.state != "running") return repeat((passed * rate).toInt()) { renderer.next() }
        end = maxOf(end, context.currentTime)
        while (end < context.currentTime + AHEAD) {
            val buffer = context.createBuffer(1, CHUNK, rate)
            val samples = buffer.getChannelData(0)
            for (i in 0..<CHUNK) samples[i] = renderer.next()
            play(buffer, end)
            end += CHUNK / rate
        }
    }

    private fun play(buffer: AudioBuffer, at: Double) = context.createBufferSource().run {
        this.buffer = buffer
        connect(context.destination)
        start(at)
    }

    private fun wake() {
        if (isResting || context.state == "running") return
        context.resume()
        // Safari also wants something played.
        play(context.createBuffer(1, 1, rate), 0.0)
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

private external interface AudioContext : JsAny {
    val sampleRate: Double
    val currentTime: Double
    val state: String
    val destination: JsAny
    fun createBuffer(channels: Int, length: Int, sampleRate: Double): AudioBuffer
    fun createBufferSource(): AudioBufferSourceNode
    fun resume()
    fun suspend()
}

private external interface AudioBuffer : JsAny {
    fun getChannelData(channel: Int): Float32Array
}

private external interface AudioBufferSourceNode : JsAny {
    var buffer: AudioBuffer
    fun connect(destination: JsAny)
    fun start(at: Double)
}
