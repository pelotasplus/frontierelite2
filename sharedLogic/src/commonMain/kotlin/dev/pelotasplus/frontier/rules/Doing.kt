package dev.pelotasplus.frontier.rules

/** What goes on with our ship (DS:2075). */
object Doing {
    const val BY_HAND = 0x00
    const val AUTOPILOT = 0x04
    const val JUMPING = 0x08
    const val CLEARED = 0x0C
    /** Drawn in on the ground, or in space. */
    const val TO_PAD = 0x10
    const val TO_GATE = 0x14
    /** The stages of the way in, 18h to 30h, and of the way out, 34h to 44h. */
    const val FIRST_STAGE = 0x18
    const val WAY_OUT = 0x34
    const val LAST_STAGE = 0x44
    const val LIFTING = 0x48
    const val BESIDE = 0x4C
    const val IN_DOCK = 0x50
    const val BERTHED = 0x54
    const val GONE = 0x58
    const val AT_REST = 0x5C
    const val IN_BERTH = 0x60
    const val TOUCHED_DOWN = 0x64
    const val LANDED = 0x68
    const val OUT = 0x6C
    const val UP = 0x70
}

/** What another ship, or anything else in space, is about to do (+ d3h of it). */
internal object Order {
    const val FLY = 0x00
    const val FOLLOW = 0x04
    const val CHASE = 0x08
    const val CLOSE = 0x0C
    const val PASS_BY = 0x10
    const val NEW_AIM = 0x14
    const val WAIT_BESIDE = 0x18
    const val LEAVE = 0x1C
    const val START = 0x20
    const val DELIVER = 0x24
    const val SHAKE_OFF = 0x28
    const val STILL_1 = 0x2C
    const val STILL_2 = 0x30
    const val STILL_3 = 0x34
    const val GO = 0x38
    const val JUMP = 0x3C
    const val ARRIVE = 0x40
    const val MISSILE = 0x44
    const val MINE = 0x48
    const val THROWN_OUT = 0x4C
    const val DRIFTING = 0x50
    const val TUFT = 0x54
    const val STONE = 0x58
    const val SMOKE = 0x5C
    const val DUST = 0x60
    const val BURST = 0x64
    const val CLOUD_OUT = 0x68
    const val CLOUD_IN = 0x6C
    const val ASK_OUT = 0x70
    const val DOCK = 0x74
    const val WAIT_DOOR = 0x78
    const val WAIT_LAUNCH = 0x7C
    const val LAST_WAY = 0x80
    const val DOCKED = 0x84
}
