package dev.pelotasplus.frontier.ui

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.io.IOException

actual fun soundOutput(): SoundOutput = ThreadOutput { AndroidLine() }

/** With room for 50 ms, or for as much as the device wants. */
private class AndroidLine : Line {
    private val track = AudioTrack.Builder()
        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
        .setAudioFormat(AudioFormat.Builder().setSampleRate(RATE).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
        .setBufferSizeInBytes(maxOf(AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT), 2 * 5 * CHUNK))
        .build().apply { play() }

    override fun write(samples: ShortArray, from: Int): Int =
        track.write(samples, from, samples.size - from, AudioTrack.WRITE_NON_BLOCKING).also { if (it < 0) throw IOException("the device says $it") }

    override fun rest() = track.pause()
    override fun goOn() = track.play()
    override fun close() = track.release()
}
