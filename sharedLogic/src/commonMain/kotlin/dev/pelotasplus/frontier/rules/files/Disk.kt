package dev.pelotasplus.frontier.rules.files

/** What stands in a folder. */
class DiskEntry(val name: String, val size: Int, val isFolder: Boolean)

/** A call to the disk that failed, with the number DOS has for it. */
class DiskError(val code: Int) : Exception("DOS error $code") {
    companion object {
        const val NO_FILE = 2
        const val NO_FOLDER = 3
        const val NO_MORE_FILES = 0x12
        const val WRITE_PROTECTED = 0x13
        const val FILE_EXISTS = 0x50
        /** What the original says of a disk that takes only a part. */
        const val FULL = 8
    }
}

/** What the original asks of DOS. Names have their whole way, `C:\COMMANDR\JAMESON._01`, in any case. Each call may end with a [DiskError]. */
interface Disk {
    /** The letters of all drives, and of the one the game is on. */
    val drives: String
    val drive: Char

    /** The folder the game was started in, without the drive. */
    fun current(): String
    /** Whether there is a file or folder of this name in it. */
    fun isThere(name: String): Boolean
    /** All in the folder [path], which ends with `\`; without [folders] only the files. */
    fun find(path: String, folders: Boolean): List<DiskEntry>
    /** How long the file is. */
    fun open(name: String): Int
    fun read(name: String, size: Int): ByteArray
    fun create(name: String)
    /** How much of it was written. */
    fun write(name: String, data: ByteArray): Int
    /** After [open] or [create]: the file is whole. */
    fun close(name: String)
    fun delete(name: String)
}
