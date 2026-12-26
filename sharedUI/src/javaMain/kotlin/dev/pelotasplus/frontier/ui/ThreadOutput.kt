package dev.pelotasplus.frontier.ui

import dev.pelotasplus.frontier.audio.Played
import dev.pelotasplus.frontier.audio.Renderer
import java.io.IOException
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.thread
import kotlin.concurrent.withLock

/** A device that takes samples, 16 bits, one channel, [RATE] a second. */
internal interface Line {
    /** How many it took, 0 while it is full. It does not wait. */
    fun write(samples: ShortArray, from: Int): Int
    fun rest()
    fun goOn()
    fun close()
}

internal const val RATE = 48_000

/** 10 ms. */
internal const val CHUNK = RATE / 100

/** Makes the samples on a thread of its own; the device sets the pace. When that fails the thread ends, and [tryAgain] starts another. */
internal class ThreadOutput(private val open: () -> Line?) : SoundOutput {
    private val lock = ReentrantLock()
    private val wake = lock.newCondition()
    private val queue = ArrayDeque<Played>()
    private var isRunning = false
    private var isClosed = false
    private var worker: Thread? = null

    /** For the tests. */
    internal val waiting get() = lock.withLock { queue.size }
    @Volatile internal var ticks = 0
        private set
    internal val isOpen get() = lock.withLock { isRunning }

    override var isResting = false
        get() = lock.withLock { field }
        set(value) = lock.withLock {
            field = value
            wake.signal()
        }

    init { tryAgain() }

    override fun post(played: Played) = lock.withLock { if (isRunning) queue += played }

    override fun tryAgain() = lock.withLock {
        if (isRunning || isClosed) return
        isRunning = true
        worker = thread(name = "sound", isDaemon = true) { run() }
    }

    /** The device is given back when this is over, unless it hangs. */
    override fun close() {
        lock.withLock {
            isClosed = true
            wake.signal()
            worker
        }?.join(LAST_WAIT)
    }

    private fun run() {
        var line: Line? = null
        try {
            line = open()
            if (line != null) play(line)
        } catch (e: Exception) {
            System.err.println("No sound: $e")
        }
        lock.withLock {
            isRunning = false
            queue.clear()
        }
        try {
            line?.close()
        } catch (_: Exception) {
            // It is gone anyway.
        }
    }

    private fun play(line: Line) {
        val renderer = Renderer(RATE)
        val samples = ShortArray(CHUNK)
        // How long it goes on after the app went out of sight: what waits is played, and fades.
        var left = FADES
        while (true) {
            val rests = lock.withLock {
                if (isClosed) return
                while (queue.isNotEmpty()) renderer.post(queue.removeFirst())
                left = if (isResting) left - 1 else FADES
                left < 0
            }
            if (rests) {
                line.rest()
                lock.withLock {
                    while (isResting && !isClosed) wake.await()
                    if (isClosed) return
                }
                line.goOn()
                continue
            }
            for (i in samples.indices) samples[i] = (renderer.next() * Short.MAX_VALUE).toInt().toShort()
            ticks = renderer.waiting
            write(line, samples)
        }
    }

    private fun write(line: Line, samples: ShortArray) {
        var at = 0
        var since = System.nanoTime()
        while (at < samples.size) {
            val took = line.write(samples, at)
            if (took > 0) {
                at += took
                since = System.nanoTime()
            } else if (System.nanoTime() - since > MOST_WAIT) throw IOException("the device takes nothing") else Thread.sleep(2)
        }
    }

    private companion object {
        const val FADES = 20
        const val MOST_WAIT = 500_000_000L
        /** In milliseconds. */
        const val LAST_WAIT = 300L
    }
}
