package dev.pelotasplus.frontier.ui

import java.io.File
import org.junit.Assume

/** The player's game, for tests; they skip without it. */
object Original {
    val files: Map<String, ByteArray> by lazy {
        val folder = File(System.getProperty("frontier.game.dir") ?: "missing")
        if (!folder.isDirectory) {
            println("Skipped: no folder $folder")
            Assume.assumeTrue("no folder $folder", false)
        }
        folder.listFiles()!!.filter { it.isFile }.associate { it.name to it.readBytes() }
    }
    val library: Library by lazy { Library(dev.pelotasplus.frontier.data.GameFiles.open(files)) }
}
