package dev.pelotasplus.frontier.game

import dev.pelotasplus.frontier.galaxy.StarNumber
import dev.pelotasplus.frontier.numbers.Moment

/** The three starts of a game (el2m03:0895), each on the first day of the year 3200 at noon. */
internal object Starts {
    /**
     * What is different: the [star], our model, the [plate]'s seed, what our ship is in the space of, its port, and what is fitted;
     * then how much room that takes, the [hydrogen] in the hold, how far the ship goes with it, and its [shield].
     */
    class Start(
        val star: StarNumber, val model: Int, val plate: Int, val space: Int, val port: Int, val drive: Int, val gun: Int, val missiles: Int,
        val equipment: Int, val fuel: Int, val taken: Int, val hydrogen: Int, val range: Int, val shield: Int,
    )

    /** The text a number plate is made by. */
    const val PLATE = 15
    val NOON = Moment(0x11D5A0, Int.MIN_VALUE)

    /** 1 Ross 154, 2 Mars, 3 Lave. */
    val STARTS = mapOf(
        1 to Start(StarNumber(0xA925C5C1.toInt()), 0x20, 0xDE27, 0x6F, 0x6E, 2, 0x88, 0x8282, 0x40240000, 0x20000000, 0x10, 1, 0x320, 0),
        2 to Start(StarNumber(0xA925C600.toInt()), 0x20, 0x4A0D, 0x60, 0x5F, 1, 0xA1, 0x82820000.toInt(), 0x40000000, 0x40000000, 0x0C, 0, 0, 0),
        3 to Start(StarNumber(0xA8F5C540.toInt()), 0x34, 0x941A, 0x70, 0x70, 3, 0x88, 0x82828282.toInt(), 0x40000, 0x40000000, 0x1F, 4, 0x320, 0x1F4),
    )
}
