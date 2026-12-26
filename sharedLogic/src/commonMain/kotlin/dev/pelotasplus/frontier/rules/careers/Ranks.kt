package dev.pelotasplus.frontier.rules.careers

import dev.pelotasplus.frontier.audio.Tune
import dev.pelotasplus.frontier.rules.Said
import dev.pelotasplus.frontier.rules.State
import dev.pelotasplus.frontier.texts.Values

/** Points, ranks and medals of both forces, and what is thought of us (el2m14). */
class Ranks(private val state: State) {
    private val career = state.career
    private val tables = state.program["el2m14"]

    /** 0 to 12, by the points with the forces of the Federation or of the Empire. */
    fun rank(points: Int): Int = (0..<RANKS_OF_EACH).firstOrNull { points >= tables.u16(RANKS + 2 * it) }?.let { RANKS_OF_EACH - 1 - it } ?: 0

    /** el2m14:2dec: 0 harmless to 8 elite, by what was shot down. */
    val rating: Int get() = level(RATINGS, 9, career.score)

    /** el2m14:2d93: what the Federation, the Empire and the others make of what is noted of us, from -1, clean, to 3. */
    val legal: List<Int> get() = listOf(2, 1, 0).map { level(OFFENDERS, 4, state.law.fines[it]) }

    private fun level(table: Int, count: Int, value: Int): Int =
        (0..<count).firstOrNull { value.toUInt() >= tables.i32(table + 4 * it).toUInt() }?.let { count - 1 - it } ?: -1

    /**
     * el2m14:27d2 (the Federation) and 2838 (the Empire). Was a new rank announced? Only one is, the next, however many were passed.
     */
    fun promote(side: Int, points: Int, medal: Int = -1): Boolean {
        val isFederal = side == FEDERATION
        val first = if (isFederal) FEDERAL_RANKS else IMPERIAL_RANKS
        if (medal >= 0) {
            val had = career.permits
            career.permits = had or (1 shl medal)
            if (had ushr medal and 1 == 0) {
                from(side, A_MEDAL, MEDALS + medal, first)
                state.sounds.tune(Tune.HONOUR)
            }
        }
        val was = if (isFederal) career.forFederation else career.forEmpire
        val now = (was + points).coerceIn(0, MOST)
        if (isFederal) career.forFederation = now else career.forEmpire = now
        val before = rank(was)
        val after = rank(now)
        if (before == after || after > before && now == MOST) return false
        from(side, if (after > before) HIGHER else LOWER, first + before + if (after > before) 1 else -1, first)
        if (after > before) state.sounds.tune(Tune.HONOUR)
        return true
    }

    /** A message from the headquarters of one [side]. */
    internal fun from(side: Int, text: Int, b: Int? = null, c: Int? = null) =
        if (side == FEDERATION) by(FEDERAL_OFFICE, FEDERAL_FACE, text, b, c) else by(IMPERIAL_OFFICE, IMPERIAL_FACE, text, b, c)

    internal fun by(office: Int, face: Int, text: Int, b: Int? = null, c: Int? = null) =
        state.say(text, values = Values(b = b, c = c), sender = state.texts.raw(office), kind = face)

    companion object {
        /** The sides, as DS:2243 has them. */
        const val EMPIRE = 1
        const val FEDERATION = 2

        private const val OFFENDERS = 0x1143
        private const val RATINGS = 0x1153
        private const val RANKS = 0x11B7
        private const val RANKS_OF_EACH = 13
        private const val MOST = 0xFFFF
        private const val FEDERAL_RANKS = 0x9C4A
        private const val IMPERIAL_RANKS = 0x9C57
        private const val IMPERIAL_OFFICE = 0x9C65
        private const val FEDERAL_OFFICE = 0x9C66
        private const val HIGHER = 0x9C36
        private const val LOWER = 0x9C37
        private const val A_MEDAL = 0x9C6A
        private const val MEDALS = 0x9C6B
        /** Pictures beside the message. */
        private const val IMPERIAL_FACE = 0x26
        private const val FEDERAL_FACE = 0x36
    }
}
