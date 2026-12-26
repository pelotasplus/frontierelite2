package dev.pelotasplus.frontier.rules

import dev.pelotasplus.frontier.data.Fields

/** What the desk and the radio remember (el2m12); the rows themselves are in `desk/Rows`. */
class DeskWords(data: Fields) {
    /** DS:4b2f and 4b31: the first row that is seen, and how many there are. */
    var first by data.s16(0x4B2F)
    var many by data.s16(0x4B31)
    /** DS:4b33: the text of the headline. */
    var title by data.u16(0x4B33)
    /** DS:4b36: the dealer is a policeman. */
    var trap by data.u8(0x4B36)
    /** DS:4b37: for how many ticks the button is held. */
    var held by data.u16(0x4B37)
    /** DS:4b39: which page it is. */
    var page by data.u16(0x4B39)
    /** DS:4b3b: 80h when the market shows what is forbidden. */
    var forbidden by data.u16(0x4B3B)
    /** DS:4b3d and 4b41: whose face is seen, and of which sort; DS:4b69: how long until it comes. */
    var face by data.i32(0x4B3D)
    var faceKind by data.u16(0x4B41)
    var faceIn by data.u16(0x4B69)
    /** DS:4b43: where the record of the port begins. */
    var port by data.u16(0x4B43)
    /** DS:4b47: what the talk is about. */
    val talk = data.longs(0x4B47, 7)
    /** DS:4b6b: something was bought or sold. */
    var isLoadNew by data.flag(0x4B6B)
    /** DS:4b6d: the prices of the shop, in tenths. */
    var factor by data.u16(0x4B6D)
    /** DS:4b6c: whose headquarters it is, 1 the Empire, 2 the Federation. */
    var side by data.u8(0x4B6C)
    /** DS:4b71 and 4b73: where somebody is to be killed, among the things of the maps, and the model of his ship. */
    var targetPort by data.u8(0x4B71)
    var targetShip by data.u16(0x4B73)
    /** DS:4be7: the first advertisement that was seen last. */
    var firstAdvert by data.s16(0x4BE7)
    /** DS:03fc: the desk is open, and DS:4622: a letter for the policeman was given. */
    var isOpen by data.flag(0x3FC)
    /** DS:03fd: the radio is open. */
    var isRadioOn by data.bit(0x3FD, 0)
    var isAnswered by data.flag(0x4622)

    /** The ship that is looked at. DS:4b67: its model, 4c01 its number plate as a seed, 4bf3 where it stands, 4c19 how fast it can be turned. */
    var shipModel by data.u16(0x4B67)
    var shipSeed by data.i32(0x4C01)
    val shipPlace = data.longs(0x4BF3, 3)
    var shipScale by data.u16(0x4C19)
    /** DS:4bef and 4bf1: how it is turned, across and up. */
    var shipAcross by data.u16(0x4BEF)
    var shipUp by data.u16(0x4BF1)

    companion object {
        /** DS:4c05: the name on it. */
        const val SHIP_NAME = 0x4C05
    }
}

/** What the policeman asks for: a word of the printed manual. */
class Question(val page: Int, val line: Int, val word: Int)
