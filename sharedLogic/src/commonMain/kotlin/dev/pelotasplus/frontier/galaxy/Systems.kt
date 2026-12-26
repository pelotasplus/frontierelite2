package dev.pelotasplus.frontier.galaxy

/** Every star's system. */
class Systems(private val galaxy: Galaxy, private val builder: SystemBuilder) {
    /** Null where there is no star. */
    fun at(number: StarNumber, leftovers: Leftovers = Leftovers.NONE): StarSystem? = galaxy.facts(number)?.let { f ->
        builder.build(Origin(number, f.seed, f.mass, f.population, f.companions, f.name), leftovers)
    }

    /** One of the eleven systems made by hand; for any other number the one that stands in for a missing one. */
    fun handMade(number: Int): StarSystem = builder.build(Origin(StarNumber(if (number == 0) -1 else number), 0, 0, 0xFF, 0, ByteArray(0)))
}
