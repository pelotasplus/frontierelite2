package dev.pelotasplus.frontier.texts

/** What DS:07e4 or DS:07e8 holds: a number, or a pointer, whose text is then in [text]. */
class Argument(val number: Int, val text: ByteArray? = null)

/** The hold: 31 amounts in tenths of a tonne, and a byte for each kind of goods whose top bit leaves it out. */
class Cargo(val amounts: IntArray, val hidden: ByteArray)

/** What texts with gaps are filled from. [a], [b], [c] are DS:07c0, 07c4 and 07c8, [d] and [e] DS:07e4 and 07e8. */
class Values(
    val a: Int? = null,
    val b: Int? = null,
    val c: Int? = null,
    val d: Argument? = null,
    val e: Argument? = null,
    val today: Int? = null,
    val starY: Int? = null,
    val starN: Int? = null,
    val cargo: Cargo? = null,
    val registers: Int? = null,
    /** Whether the opening runs: its models have words of their own. */
    val opening: Boolean = false,
)
