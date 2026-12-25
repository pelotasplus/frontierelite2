package dev.pelotasplus.frontier.data

/** The program of 1993 as the player's files hold it, cut into the segments of the documentation; [pictures] is el2g.grf. */
class Program internal constructor(private val segments: Map<String, Bytes>, val pictures: ByteArray) {
    val names: Set<String> get() = segments.keys

    operator fun get(segment: String): Bytes = segments[segment] ?: throw IllegalArgumentException("No segment $segment")

    companion object {
        private const val OVERLAY_HEADER = 0x200

        /** Where the segments of frontier.exe begin in the file. */
        private val PLACES = listOf(
            "main" to 1536, "code2" to 62592, "data" to 91984, "loader_data" to 127120, "seg_214b" to 131808,
            "seg_2ac1" to 170560, "stack" to 203584, "seg_42aa" to 268496, "seg_52a9" to 334016, "" to 334028,
        )

        /** What is the game's own in el2m12.ovl; behind it copies of today carry another program. */
        internal const val EL2M12 = 0x4C70

        /** Of [files] by their names in small letters, all known to be the right ones. */
        internal fun of(files: Map<String, ByteArray>): Program {
            val exe = Bytes(files.getValue("frontier.exe"))
            val segments = LinkedHashMap<String, Bytes>()
            for ((from, to) in PLACES.zipWithNext()) segments[from.first] = Bytes(exe.copy(from.second, to.second - from.second))
            for ((name, data) in files) if (name.endsWith(".ovl")) {
                val size = if (name == "el2m12.ovl") EL2M12 else data.size - OVERLAY_HEADER
                segments[name.removeSuffix(".ovl")] = Bytes(Bytes(data).copy(OVERLAY_HEADER, size))
            }
            return Program(segments, files.getValue("el2g.grf"))
        }
    }
}
