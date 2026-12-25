package dev.pelotasplus.frontier.data

import kotlin.test.Test
import kotlin.test.assertEquals

class Sha1Test {
    @Test fun ofAbc() = assertEquals("a9993e364706816aba3e25717850c26c9cd0d89d", sha1("abc".encodeToByteArray()))

    @Test fun overTheEdgeOfABlock() {
        assertEquals("da39a3ee5e6b4b0d3255bfef95601890afd80709", sha1(ByteArray(0)))
        assertEquals("c1c8bbdc22796e28c0e15163d20899b65621d65a", sha1(ByteArray(55) { 'a'.code.toByte() }))
        assertEquals("c2db330f6083854c99d4b5bfb6e8f29f201be699", sha1(ByteArray(56) { 'a'.code.toByte() }))
        assertEquals("0098ba824b5c16427bd7a1122a5a442a25ec644d", sha1(ByteArray(64) { 'a'.code.toByte() }))
    }
}
