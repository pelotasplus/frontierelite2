package dev.pelotasplus.frontier.audio

/** The effects that the game asks for, by the number that both drivers have for them. */
object Effect {
    /** What is destroyed, and the end of a missile. */
    const val BURST = 0x05
    const val GREAT_BURST = 0x06
    const val SHOT = 0x0A
    const val BEAM = 0x0B
    /** The wheels; from afar somebody who asks for a berth. */
    const val WHEELS = 0x0C
    const val WIND = 0x0E
    const val IN_BERTH = 0x0F
    const val LOADED = 0x11
    const val LAST_STAGE = 0x12
    const val STOPS = 0x13
    const val BUTTON = 0x14
    const val TARGET = 0x15
    const val MESSAGE = 0x16
    const val ECM = 0x19
    const val NAVAL_ECM = 0x1A
    const val BOMB = 0x1B
    const val SHIELD = 0x1C
    const val HULL = 0x1D
    const val WARNING = 0x1E
    const val WRECK = 0x1F
    /** A missile, the capsule or a piece of cargo leaves. */
    const val LEAVES = 0x20
    const val JUMP = 0x21
    const val GATE = 0x22
    const val CALL = 0x26
    const val CAMERA = 0x27
}

/** The tunes that the game asks for. */
object Tune {
    /** The next by the dice: any of seven, or any of the six that go with danger and with a new star. */
    const val ANY = -1
    const val ANY_OF_SIX = -2
    const val DOCKING = 6
    const val HONOUR = 7
    const val OPENING = 8
    const val LAST = 8
}
