package dev.pelotasplus.frontier.ui

import java.io.File
import java.io.IOException
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/**
 * `game.kept` in the [folder]. The disk has a thread of its own, which does one thing after the other; what is read is answered
 * [onScreen], the thread of the screen.
 */
class KeptFile(private val folder: File, private val onScreen: (() -> Unit) -> Unit) : GameKeeper {
    private val file = File(folder, "game.kept")
    private val beside = File(folder, "game.kept.new")
    private val disk = Executors.newSingleThreadExecutor { work -> Thread(work, "kept game").also { it.isDaemon = true } }

    override fun load(onDone: (ByteArray?) -> Unit) = disk.execute {
        beside.delete()
        val data = try {
            file.readBytes()
        } catch (_: IOException) {
            null
        }
        // One that cannot be taken away would come again and again.
        val isAway = file.delete()
        onScreen { onDone(data.takeIf { isAway }) }
    }

    /** It is waited for, since the app may be ended right after, and a game that is over would come again; but not for long, or it is ended for that. */
    override fun keep(data: ByteArray?) {
        try {
            disk.submit { if (data == null) file.delete() else write(data) }.get(LONGEST, TimeUnit.MILLISECONDS)
        } catch (_: TimeoutException) {
            // It may still be done in time.
        }
    }

    /** Beside, and then in the place of the old one: a cut leaves no half of a game. */
    private fun write(data: ByteArray) {
        try {
            folder.mkdirs()
            beside.outputStream().use {
                it.write(data)
                it.fd.sync()
            }
            beside.renameTo(file)
        } catch (_: IOException) {
            // The one before stays.
        } finally {
            beside.delete()
        }
    }

    private companion object {
        const val LONGEST = 500L
    }
}
