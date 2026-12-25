package dev.pelotasplus.frontier.data

/** Finds the game among the files a player hands over. */
object GameFiles {
    private val KNOWN = mapOf(
        "frontier.exe" to "5e7d342d6be19f2fc58c05c0a3581c747b842acb",
        "el2g.grf" to "84a2fb1e97f2417f4e1ba135284067da42310d54",
        "el2m00.ovl" to "53d7b66a82135e1592fe27af72aca1df555d3e30",
        "el2m01.ovl" to "12bfa1ff8be834323863df92ad18b9f244d17d53",
        "el2m02.ovl" to "8b0c10032414e07eca04858a4f26216a126a25cc",
        "el2m03.ovl" to "5668d536f04503872f89b8b1b0c9099193ecbc7a",
        "el2m04.ovl" to "96a21e036c6e61f46e5933c04fafff4a3be00147",
        "el2m05.ovl" to "00e756fa67d5b2d36193633d163ccdd05c8c6645",
        "el2m06.ovl" to "0435adb9c43eb8aef39de61ce436108de7291eb4",
        "el2m07.ovl" to "7546cbbcdc326948fc14bb22794606344adae2d6",
        "el2m08.ovl" to "482302b767bf0e7905ffa6c342acd946b8c75d92",
        "el2m09.ovl" to "148ab42c793ea6cfbd4e7853ccf525e49e13b359",
        "el2m10.ovl" to "33b93ec39de17ff22ec0b9af8e72ba744e9592bf",
        "el2m11.ovl" to "f983a16a883cbc5d039004516ab746a834ecb4dc",
        "el2m12.ovl" to "bf0cc7cd9b2c13db02bc52e4ca298e5ab697e301",
        "el2m13.ovl" to "86bf5922c955b15e717011a91feb69dd1154c3a7",
        "el2m14.ovl" to "3c5a13bc9ed9fbf126c09dcaa8804967326ceb4c",
        "el2m15.ovl" to "81c1744f2e03674bb640929bc442ad8a23943e06",
        "el2m16.ovl" to "debdd90ed650f8c765a6a491d6c442fae28d372a",
        "el2m17.ovl" to "e7493712b36c446f69f49d5fcd7fecf39492ab03",
        "el2m18.ovl" to "cc333a7a58d38e36e3a92785c21408820674853c",
        "el2m19.ovl" to "f1866529a1f9bd61bbc1b24977fcd90cb773d052",
        "el2mcga3.ovl" to "ddcd193622ef6722f740c25f2e1a9c0fe229e6da",
        "el2math3.ovl" to "363f187169300d817a8925035fd45d1ad4523cde",
        "el2adlib.ovl" to "aa3c62a933bb77c375e4d136cd30165651f4f458",
        "el2spk.ovl" to "ced81a55429d3a35ebce858fb199826a7972a856",
    )

    /** Names of the files the app reads. */
    val needed: List<String> = KNOWN.keys.toList()

    /** No file of the game, packed or not, comes near this many bytes. Of a larger one, one byte more is enough to refuse it. */
    const val MOST = 16 shl 20

    /** Whether a file is worth reading, by its name: one of the game's, or a zip. */
    fun mayHold(path: String): Boolean = path.split('/', '\\').last().lowercase().let { it in KNOWN || it.endsWith(".zip") }

    /** Whether [data] is the file [name] of the DOS version of 1993. */
    fun isKnown(name: String, data: ByteArray): Boolean = KNOWN[name] == sha1(if (name == "el2m12.ovl") ownPart(data) ?: return false else data)

    /** The game's part of el2m12.ovl. Its two bytes at 52h differ from copy to copy. */
    private fun ownPart(data: ByteArray): ByteArray? {
        if (data.size < 0x200 + Program.EL2M12) return null
        return data.copyOfRange(0x200, 0x200 + Program.EL2M12).also {
            it[0x52] = 0
            it[0x53] = 0
        }
    }

    /** The game in [files], by path: single files in any folder, and zips. */
    fun open(files: Map<String, ByteArray>): Program {
        val found = HashMap<String, MutableList<ByteArray>>()
        fun offer(path: String, data: ByteArray) {
            val parts = path.split('/', '\\')
            val name = parts.last().lowercase()
            if (name in KNOWN && "__MACOSX" !in parts) found.getOrPut(name) { ArrayList() }.add(data)
        }
        for ((path, data) in files) {
            if (!path.endsWith(".zip", ignoreCase = true)) offer(path, data)
            else zip(path, data).forEach { (inside, content) -> offer(inside, content) }
        }
        val right = needed.associateWith { name ->
            val offered = found[name] ?: throw ImportException("$name is missing.")
            offered.firstOrNull { isKnown(name, it) }
                ?: throw ImportException("$name is not the one of the DOS version of 1993 that this app reads. It may come from another release.")
        }
        return Program.of(right)
    }

    private fun zip(path: String, data: ByteArray): Map<String, ByteArray> = try {
        Zip.read(data)
    } catch (e: ImportException) {
        throw ImportException("${path.split('/', '\\').last()}: ${e.message}")
    }
}
