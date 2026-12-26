package dev.pelotasplus.frontier.rules

import dev.pelotasplus.frontier.data.Fields

/** The keyboard and the pointer, as the original remembers them. */
class Devices(data: Fields) {
    /** DS:8707: the key that went down last, 80h more for a grey one. */
    var lastKey by data.u8(0x8707)
    /** DS:8909: no key is taken from the keyboard now. */
    var refusal by data.u8(0x8909)
    val isKeyRefused get() = refusal != 0
    /** DS:890a and 890b: what the last click meant, and the one before; DS:890c and 890d: how many ticks went by since each. */
    var click by data.u8(0x890A)
    var clickBefore by data.u8(0x890B)
    var sinceClick by data.u8(0x890C)
    var sinceClickBefore by data.u8(0x890D)

    /** DS:8911: a stick with two buttons fires with the second when it is not the first that is held. No device of the app does. */
    private var stick by data.u8(0x8911)
    val isStickFiring get() = stick and 0x30 == 0x20
    var hasMouse by data.bit(0x8913, 0)
    /** DS:8914 and 8915: which button is down, and DS:8916 and 8917: whether it was answered. */
    var isLeftDown by data.flag(0x8914)
    var isRightDown by data.flag(0x8915)
    var isLeftTaken by data.flag(0x8916)
    var isRightTaken by data.flag(0x8917)
    /** DS:8918: the motion of the mouse is halved so many times, and DS:0a14: what was left of it. */
    var slowness by data.u8(0x8918)
    val rest = data.words(0xA14, 2)
    /** DS:0a0c: where the pointer is, and DS:2005: where it was clicked. */
    var x by data.s16(0xA0C)
    var y by data.s16(0xA0E)
    var clickX by data.s16(0x2005)
    var clickY by data.s16(0x2007)
    /** DS:09d2: for how many ticks the left button is down. */
    var pressedFor by data.u16(0x9D2)
}
