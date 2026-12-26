package dev.pelotasplus.frontier.audio

/**
 * main:80d0: how loud a model sounds whose place before the eye is [x], [y], [z]; null when it is too far away. ORIGINAL BUG: the
 * smallest of all numbers has no opposite and counts as it is, and a sum that is too large begins anew from below.
 */
fun loudness(x: Int, y: Int, z: Int): Int? {
    fun size(n: Int) = if (n < 0) n.inv() + 1 else n
    val away = (size(x) + size(y) + size(z)) ushr 17
    return if (away >= MOST) null else MOST - away
}

private const val MOST = 0x3F
