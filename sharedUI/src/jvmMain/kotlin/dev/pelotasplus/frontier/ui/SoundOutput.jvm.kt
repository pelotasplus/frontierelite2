package dev.pelotasplus.frontier.ui

import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.SourceDataLine

actual fun soundOutput(): SoundOutput = ThreadOutput { DesktopLine(AudioSystem.getSourceDataLine(FORMAT)) }

private val FORMAT = AudioFormat(RATE.toFloat(), 16, 1, true, false)

/** With room for 50 ms. */
internal class DesktopLine(private val line: SourceDataLine) : Line {
    private val bytes = ByteArray(2 * CHUNK)

    init {
        line.open(FORMAT, 2 * 5 * CHUNK)
        line.start()
    }

    /** The line itself would wait, for ever if its device is gone. */
    override fun write(samples: ShortArray, from: Int): Int {
        val many = minOf(samples.size - from, line.available() / 2)
        if (many <= 0) return 0
        for (i in 0..<many) {
            val sample = samples[from + i].toInt()
            bytes[2 * i] = sample.toByte()
            bytes[2 * i + 1] = (sample shr 8).toByte()
        }
        return line.write(bytes, 0, 2 * many) / 2
    }

    override fun rest() = line.stop()
    override fun goOn() = line.start()
    override fun close() = line.close()
}
