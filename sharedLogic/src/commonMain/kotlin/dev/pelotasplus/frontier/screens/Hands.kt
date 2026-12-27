package dev.pelotasplus.frontier.screens

/** What the open screen asks of hands that have no keyboard. */
enum class Hands {
    /** A tap goes on, or nothing does: the opening, the wreck, the prison, the stone. */
    NONE,
    FLIGHT,

    /** The view from outside: the camera goes around the ship. */
    OUTSIDE,
    STARS,
    GALAXY,
    ORBITS,

    /** All that is on it can be clicked. */
    PAGE,

    /** A name is written. */
    WRITING,

    /** Yes or no. */
    ASKED,

    /** The policeman wants a letter. */
    LETTERS,
}
