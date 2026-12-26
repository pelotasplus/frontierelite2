package dev.pelotasplus.frontier.rules

import dev.pelotasplus.frontier.data.Fields

/** What the pilot switches and what the panel shows of our ship. */
class Cockpit(private val data: Fields) {
    /** DS:2076. */
    var isEngineOff by data.bit(0x2076, 0)
    var areWheelsUp by data.bit(0x2076, 1)
    var areNamesShown by data.bit(0x2076, 2)
    var areWeaponsShown by data.bit(0x2076, 3)
    var isTargetScanned by data.bit(0x2076, 4)
    var isDoorHeard by data.bit(0x2076, 5)
    var isCloudRead by data.bit(0x2076, 6)
    /** The key for slower was held until it stood still: only a new press flies backwards. */
    var isSlowing by data.bit(0x2076, 7)

    /** DS:03b4: bit 7 while the view of the cockpit is open, and DS:03b5: whether the ship in it still flies. */
    var scene by data.u8(0x3B4)
    var isLive by data.flag(0x3B5)
    val isOpen get() = scene and 0x80 != 0

    /** DS:2065, as the panel shows it, with the power of two it was measured with; and DS:2105, what is set. */
    var speed by data.i32(0x2065)
    var speedShift by data.u16(0x2063)
    var speedSet by data.i32(0x2105)
    /** DS:2069, without sign: ffffffffh when nothing is near. */
    var height by data.i32(0x2069)
    /** DS:2117: how hot the ship is, or how full of air. */
    var heat by data.u16(0x2117)
    /** DS:2113: until the next tonne is scooped. */
    var scoopIn by data.i32(0x2113)
    /** DS:206d: what the ship has to move for. */
    var step by data.i64(0x206D)
    /** DS:2132: what it touched last, as `Touch` tells it. */
    var touched by data.u8(0x2132)
    /** DS:2055: the slot of the place it is at. */
    var portSlot by data.u8(0x2055)
    /** DS:2078: counts from 6 until there is a fine for being in a door without leave. */
    var warning by data.u8(0x2078)
    /** DS:207a: the target was chosen anew. */
    var isTargetNew by data.flag(0x207A)
    /** DS:207b: the start is allowed. */
    var mayGo by data.u8(0x207B)
    /** DS:207e: there is no berth to give back. */
    var hasNoBerth by data.flag(0x207E)
    /** DS:208f: for how long the hull is still shown. */
    var hullShownFor by data.u16(0x208F)
    /** DS:2091: the station that spoke to us. */
    var speaker by data.u8(0x2091)
    /** DS:200c: the gun that was asked to fire last. */
    var lastGun by data.u8(0x200C)
    /** DS:2054: the pylon that is armed, from 1. */
    var armed by data.u8(0x2054)
    /** DS:2133: what the engines gave before the tank was empty. */
    val pushes = data.words(0x2133, 6)
    /** DS:212b: the way a turret looks and shoots. */
    var turretWay by data.array(0x212B, 3)
    /** DS:2017: until something may break, and DS:211b and 211d: how well the parts and the drive still are. */
    var wearIn by data.i32(0x2017)
    var partsAge by data.s16(0x211B)
    var driveAge by data.s16(0x211D)
    /** DS:2123 and 211f: the days on which drive and parts were looked after. */
    var driveServed by data.i32(0x2123)
    var served by data.i32(0x211F)
    /** DS:4b6f: how many hands the ship has room for that is looked at in the shipyard. */
    var handsShown by data.u16(0x4B6F)
    /** DS:50df and 50e1: how many hands the ship can take, and how many there are. */
    var handsWanted by data.u16(0x50DF)
    var hands by data.u16(0x50E1)

    /** DS:205f and 570f: the pointer at the last pass, and now. */
    var pointerBefore by data.array(0x205F, 2)
    var pointer by data.array(0x570F, 2)
    /** DS:5bfb: the two axes of the keys that steer. */
    var axes by data.array(0x5BFB, 2)
    /** DS:1f7b: for how long the key was held. */
    var heldFor by data.u16(0x1F7B)

    /** DS:8708: a byte for each key, 0 while it is down. */
    fun isHeld(code: Int) = data.bytes[KEYS + code] == 0.toByte()
    fun setHeld(code: Int, isDown: Boolean) { data.bytes[KEYS + code] = (if (isDown) 0 else 0x80).toByte() }

    companion object {
        private const val KEYS = 0x8708
        const val FASTER = 0x1C
        const val SLOWER = 0x36
        const val ALT = 0x38
        const val SPACE = 0x39
    }
}

/** What the player chose on the page of preferences. */
class Preferences(data: Fields) {
    var hasDust by data.flag(0x462D)
    var isSideReversed by data.flag(0x4630)
    var isUpReversed by data.flag(0x4631)
    /** To the side it turns, without rolling. */
    var isTurningFlat by data.flag(0x4632)
    var hasEffects by data.flag(0x4636)
    var hasEngineSound by data.flag(0x4637)
    var hasBerthSound by data.flag(0x4638)
    var hasWind by data.flag(0x4639)
    var hasBeeps by data.flag(0x463A)
    var hasMusic by data.flag(0x463B)
    /** After a jump, while docking, and in a fight. */
    var hasMusicAfterJumps by data.flag(0x463C)
    var hasMusicForDocking by data.flag(0x463D)
    var hasMusicInFights by data.flag(0x463E)
    var isMusicEndless by data.flag(0x463F)
    /** DS:4633 and 4634: squares about what is aimed at, and about ships too. */
    var hasSquares by data.flag(0x4633)
    var hasSquaresOnShips by data.flag(0x4634)
}

/** DS:200b. */
class LoopFlags(private val data: Fields) {
    var hasNoKeys by data.bit(0x200B, 0)
    var hasNoPointer by data.bit(0x200B, 5)
    var isWindy by data.bit(0x200B, 6)
    /** DS:8908: the key that waits for the next pass. */
    var waitingKey by data.u8(0x8908)

    /** main:2422. */
    fun clear() { data.bytes[0x200B] = 0 }

    /** Somebody's E.C.M. works, and it is one that stops smart missiles too; and the flash of the energy bomb. */
    var isDisturbed by data.bit(0x200B, 2)
    var isAllDisturbed by data.bit(0x200B, 3)
    var isBombLit by data.bit(0x200B, 4)

    /** Bits 2 to 4, what flashed, are for one pass. */
    fun newPass() { data.bytes[0x200B] = (data.bytes[0x200B].toInt() and 0xE3).toByte() }
}

/** What stands in the middle of the panel, and its colours. */
class PanelWords(private val data: Fields) {
    /** DS:8934: the colours that the texts of a page or of the panel take. */
    fun ink(n: Int) = data.bytes[INKS + n]
    fun setInk(n: Int, colour: Int) { data.bytes[INKS + n] = colour.toByte() }

    /** DS:09e8: the colours that code 1 of a text names. A message changes three of them. */
    val textInks get() = data.bytes.copyOfRange(TEXT_INKS, TEXT_INKS + 32)
    fun setTextInk(n: Int, colour: Byte) { data.bytes[TEXT_INKS + n] = colour }

    /** DS:0390: the module whose screen is open. */
    var screen by data.u16(0x390)
    /** DS:213f: the module that has it, 0 for the scanner, and DS:2141: whether the scanner is drawn. */
    var owner by data.u16(0x213F)
    var isScannerOn by data.flag(0x2141)
    /** DS:03ac: whether a map is open, DS:2145: not 0 when it is to choose anew, and DS:2176: not 0 when the jump is chosen. */
    var openMap by data.u16(0x3AC)
    var toChoose by data.u8(0x2145)
    var jumpChosen by data.u8(0x2176)
    /** DS:03fd: a message is shown, and DS:4b35: something else hides it. */
    var hasMessage by data.bit(0x3FD, 1)
    var messageText by data.u16(0x4B0F)
    var isMessageHidden by data.bit(0x4B35, 0)

    companion object {
        private const val INKS = 0x8934
        private const val TEXT_INKS = 0x9E8
        /** For [ink]: a warning, and what is said by somebody and by nobody. */
        const val RED = 2
        const val SPOKEN = 3
        const val PLAIN = 4
        const val WEAPONS = 5
        /** On the pages: a headline, a title in the text, and marks on the map of the orbits. */
        const val HEAD = 1
        const val TITLE = 2
        const val MARK = 10
    }
}

/** What the player has made of it. */
class Career(private val data: Fields) {
    /** DS:55a5, with a 0 behind it. */
    var name: ByteArray
        get() = data.bytes.let { from -> (NAME..<NAME + LONGEST).map { from[it] }.takeWhile { it.toInt() != 0 }.toByteArray() }
        set(value) { (value.copyOf(minOf(value.size, LONGEST - 1)) + 0).copyInto(data.bytes, NAME) }

    /** DS:2109: the same in capitals. */
    val shouted: ByteArray get() = (SHOUTED..<SHOUTED + LONGEST).map { data.bytes[it] }.takeWhile { it.toInt() != 0 }.toByteArray()

    /** el2m10:139e: [shouted] follows the name. */
    fun shout() {
        for ((n, letter) in (name + 0).withIndex()) data.bytes[SHOUTED + n] = if (letter in 'a'.code..'z'.code) (letter - 0x20).toByte() else letter
    }

    /** DS:2093, in tenths of a credit. */
    var money by data.i32(0x2093)
    /** DS:20ed: a rank for each 65,536. */
    var score by data.i32(0x20ED)
    /** DS:2119: our name with those who place advertisements, from bad to 5. */
    var reputation by data.s16(0x2119)
    /** DS:20f1 and 20f3: what we did for the forces of the Federation and of the Empire. */
    var forFederation by data.u16(0x20F1)
    var forEmpire by data.u16(0x20F3)
    /** DS:515f: which permits we have. */
    var permits by data.i32(0x515F)

    internal companion object {
        const val SHOUTED = 0x2109
        private const val NAME = 0x55A5
        private const val LONGEST = 0x14
    }
}
