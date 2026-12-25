package dev.pelotasplus.frontier.data

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FieldsTest {
    private val bytes = ByteArray(24) { 0x55 }

    private class Names(data: Fields) {
        var u8 by data.u8(4)
        var s8 by data.s8(4)
        var u16 by data.u16(4)
        var s16 by data.s16(4)
        var i32 by data.i32(4)
        var i64 by data.i64(4)
        var bit by data.bit(4, 7)
        var flag by data.flag(4)
        val words = data.words(4, 3)
    }

    private val names = Names(Fields(bytes))

    private fun <T> both(size: Int, vararg ends: Pair<T, Int>, set: (T) -> Unit, get: () -> T) {
        for ((value, first) in ends) {
            set(value)
            assertEquals(value, get())
            assertEquals(first, bytes[4].toInt() and 0xFF)
            assertEquals(List(4) { 0x55.toByte() }, bytes.take(4))
            assertEquals(List(20 - size) { 0x55.toByte() }, bytes.drop(4 + size))
        }
    }

    @Test fun everyFieldBothWays() {
        both(1, 0 to 0, 0xFF to 0xFF, set = { names.u8 = it }, get = { names.u8 })
        both(1, -0x80 to 0x80, 0x7F to 0x7F, set = { names.s8 = it }, get = { names.s8 })
        both(1, true to 0xFF, false to 0x7F, set = { names.bit = it }, get = { names.bit })
        both(1, true to 0xFF, false to 0, set = { names.flag = it }, get = { names.flag })
        both(2, 1 to 1, 0xFFFE to 0xFE, set = { names.u16 = it }, get = { names.u16 })
        both(2, -0x8000 to 0, 0x7FFF to 0xFF, set = { names.s16 = it }, get = { names.s16 })
        both(4, Int.MIN_VALUE to 0, Int.MAX_VALUE to 0xFF, -2 to 0xFE, set = { names.i32 = it }, get = { names.i32 })
        both(8, Long.MIN_VALUE to 0, Long.MAX_VALUE to 0xFF, -2L to 0xFE, set = { names.i64 = it }, get = { names.i64 })
    }

    @Test fun aFieldOutsideTheBytes() {
        val fields = Fields(ByteArray(8))
        for (make in listOf({ fields.u8(8) }, { fields.u8(-1) }, { fields.u16(7) }, { fields.i32(5) }, { fields.i64(1) }, { fields.words(2, 4) }, { fields.bit(8, 0) })) {
            assertFailsWith<IllegalArgumentException> { make() }
        }
        assertFailsWith<IllegalArgumentException> { fields.words(0, 3)[3] }
    }

    @Test fun wordsAreNotCopied() {
        val words = names.words
        words[1] = -2
        assertEquals(3, words.size)
        assertEquals(-2, names.words[1])
        assertContentEquals(byteArrayOf(-2, -1), bytes.copyOfRange(6, 8))
        words.set(intArrayOf(1, -1, 0x7FFF))
        assertContentEquals(intArrayOf(1, -1, 0x7FFF), words.toArray())
        assertTrue(bytes[4] == 1.toByte())
        assertFalse(names.bit)
    }
}
