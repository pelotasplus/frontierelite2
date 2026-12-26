package dev.pelotasplus.frontier.ui

import dev.pelotasplus.frontier.data.GameFiles
import java.lang.reflect.Proxy
import java.util.concurrent.atomic.AtomicInteger
import javax.sound.sampled.LineUnavailableException
import javax.sound.sampled.SourceDataLine
import kotlin.test.*

/** The thread that feeds the device, with devices that go wrong. */
class LineTest {
    /** A line of the machine that does what a test wants; the time is what it took. */
    private class Machine(val room: () -> Int = { 960 }, val took: (Int) -> Int = { it }) {
        val written = AtomicInteger()
        @Volatile var isClosed = false
        @Volatile var isStopped = false
        @Volatile var starts = 0
        val line = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(SourceDataLine::class.java)) { _, method, args ->
            when (method.name) {
                "available" -> { Thread.sleep(1); room() }
                "write" -> took(args[2] as Int).also(written::addAndGet)
                "close" -> { isClosed = true; null }
                "stop" -> { isStopped = true; null }
                "start" -> { isStopped = false; starts++; null }
                else -> null
            }
        } as SourceDataLine
    }

    private fun until(what: String, most: Int = 1000, isDone: () -> Boolean) {
        val since = System.nanoTime()
        while (!isDone()) {
            assertTrue(System.nanoTime() - since < most * 1_000_000L, "$what never came")
            Thread.sleep(2)
        }
    }

    private fun played() = Session(GameFiles.open(Original.files), MemoryStore(), posted).also { it.pass() }
    private val all = ArrayList<dev.pelotasplus.frontier.audio.Played>()
    private val posted = object : SoundOutput {
        override var isResting = false
        override fun post(played: dev.pelotasplus.frontier.audio.Played) { all += played }
    }
    private val one by lazy { played(); all.first() }

    @Test fun aLineThatPlays() {
        val machine = Machine()
        val out = ThreadOutput { DesktopLine(machine.line) }
        repeat(5) { out.post(one) }
        until("sound") { machine.written.get() > 9600 && out.waiting == 0 }
        out.close()
        until("the end") { !out.isOpen && machine.isClosed }
        out.tryAgain()
        assertFalse(out.isOpen, "It is over.")
    }

    @Test fun aLineThatThrows() {
        val calls = AtomicInteger()
        val machine = Machine(took = { if (calls.incrementAndGet() > 5) error("pulled out") else it })
        isGivenUp(machine)
    }

    @Test fun aLineThatTakesNothing() {
        val calls = AtomicInteger()
        isGivenUp(Machine(room = { if (calls.incrementAndGet() > 5) 0 else 960 }))
    }

    private fun isGivenUp(machine: Machine) {
        var opened = 0
        val out = ThreadOutput { opened++; DesktopLine(machine.line) }
        out.post(one)
        until("the end", 1500) { !out.isOpen && machine.isClosed }
        repeat(100) { out.post(one) }
        assertEquals(0, out.waiting)
        out.tryAgain()
        until("a second line") { opened == 2 }
        out.close()
    }

    @Test fun aLineThatIsRefused() {
        val machine = Machine()
        var isTaken = true
        val out = ThreadOutput { if (isTaken) throw LineUnavailableException("taken") else DesktopLine(machine.line) }
        until("the end") { !out.isOpen }
        out.post(one)
        assertEquals(0, out.waiting)
        isTaken = false
        out.tryAgain()
        until("sound") { machine.written.get() > 0 }
        out.close()
    }

    /** With FRONTIER_LISTEN, so many seconds on this machine's own device, which gets silence: how many ticks wait. */
    @Test fun theDeviceAndTheGame() {
        val seconds = System.getenv("FRONTIER_LISTEN")?.toInt() ?: return
        val machine = DesktopLine(javax.sound.sampled.AudioSystem.getSourceDataLine(javax.sound.sampled.AudioFormat(RATE.toFloat(), 16, 1, true, false)))
        val out = ThreadOutput { object : Line by machine { override fun write(samples: ShortArray, from: Int) = machine.write(ShortArray(samples.size), from) } }
        val session = Session(GameFiles.open(Original.files), MemoryStore(), out)
        session.down('1'.code)
        val waited = ArrayList<Int>()
        val since = System.nanoTime()
        for (n in 1..25 * seconds) {
            session.pass()
            if (n > 50) waited += out.ticks
            // As a screen of 60 pictures a second does it.
            val due = since + ((n * 2.4).toLong() + 1) * 1_000_000_000L / 60
            while (System.nanoTime() < due) Thread.sleep(1)
        }
        out.close()
        println("after ${seconds} s: ${waited.min()} to ${waited.max()} ticks wait, at the end ${waited.takeLast(250).average()}")
        assertTrue(waited.max() <= 40 && waited.count { it == 0 } < waited.size / 100, "$waited")
    }

    /** It fades, stands still, and goes on. */
    @Test fun outOfSight() {
        val machine = Machine()
        val out = ThreadOutput { DesktopLine(machine.line) }
        until("sound") { machine.written.get() > 960 }
        out.isResting = true
        until("the rest") { machine.isStopped }
        val written = machine.written.get()
        Thread.sleep(50)
        assertEquals(written, machine.written.get())
        out.isResting = false
        until("sound again") { !machine.isStopped && machine.written.get() > written }
        out.isResting = true
        until("the rest again") { machine.isStopped }
        val starts = machine.starts
        out.close()
        assertTrue(machine.isClosed, "It is closed when close() is over.")
        assertEquals(starts, machine.starts, "It is not started for its end.")
    }

    /** One that hangs keeps nobody from leaving. */
    @Test fun aLineThatHangs() {
        val out = ThreadOutput { DesktopLine(Machine(room = { Thread.sleep(5000); 0 }).line) }
        Thread.sleep(50)
        val since = System.nanoTime()
        out.close()
        assertTrue(System.nanoTime() - since < 1_000_000_000L)
    }
}
