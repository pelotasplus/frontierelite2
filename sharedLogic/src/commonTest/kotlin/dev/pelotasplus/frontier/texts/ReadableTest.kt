package dev.pelotasplus.frontier.texts

import kotlin.test.Test
import kotlin.test.assertEquals

class ReadableTest {
    private fun bytes(vararg values: Int) = ByteArray(values.size) { values[it].toByte() }

    @Test fun codesBecomeLettersAndLines() {
        val data = "6".encodeToByteArray() + bytes(0x5E, 1, 3, 0x0D) + "a".encodeToByteArray() + bytes(0x1E, 0x2D) + "Qu".encodeToByteArray() + bytes(0x83, 0x1F, 1, 2, 0x8D, 0x92)
        assertEquals("6°\na Qué AF", readable(data))
    }

    @Test fun aCutCodeIsNoCrash() {
        for (code in listOf(1, 0x1E, 0x1F, 0xFD, 0xFE, 0xFF)) {
            readable(bytes(code))
            plain(bytes(code))
        }
    }
}
