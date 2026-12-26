package dev.pelotasplus.frontier.audio

/** What the game asks of its sound: the slots DS:032c to 0354. */
interface Slots {
    /** 0340. */
    fun effect(n: Int)

    /** 0344: the [distance] is 0 to 0eh, and from 0fh on nothing is heard. */
    fun near(n: Int, distance: Int)

    /** 0348: the [loudness] is up to 3fh, none for 0. */
    fun loud(n: Int, loudness: Int)

    /** 032c: the engine, by its [thrust] and by how high it sounds. It has to be told in each pass. */
    fun hum(thrust: Int, height: Int)

    /** 0338: a tune by its number, -1 for any of seven, -2 for any of six. */
    fun tune(n: Int)

    /** 0330: unless music has no end. */
    fun endTune()

    /** 0354: in any case. */
    fun cutTune()

    /** 0350. */
    fun endEffects()
}

/** What plays for one game after the other: it hands out what a [game] asks for its sounds, and asks the game in turn. */
fun interface Sound {
    fun plays(game: Switchboard): Slots
}

/** Without a sound card. */
object Silent : Slots, Sound {
    override fun plays(game: Switchboard) = this

    override fun effect(n: Int) = Unit
    override fun near(n: Int, distance: Int) = Unit
    override fun loud(n: Int, loudness: Int) = Unit
    override fun hum(thrust: Int, height: Int) = Unit
    override fun tune(n: Int) = Unit
    override fun endTune() = Unit
    override fun cutTune() = Unit
    override fun endEffects() = Unit
}

/** What a driver asks of the game. */
interface Switchboard {
    /** DS:4636. */
    val hasEffects: Boolean

    /** DS:463a: the click of buttons. */
    val hasBeeps: Boolean

    /** DS:463b. */
    val hasMusic: Boolean

    /** DS:463f: when a tune is over another one starts. */
    val isEndless: Boolean

    /** DS:4640 + [tune]; no for a number that is none. */
    fun isAllowed(tune: Int): Boolean

    /** DS:5709 is not 0. */
    val doesTimeRun: Boolean

    /** DS:53a3: the tune that plays, -1 for none. */
    var tune: Int

    /** The game's dice, slot 0124. */
    fun below(n: Int): Int
}
