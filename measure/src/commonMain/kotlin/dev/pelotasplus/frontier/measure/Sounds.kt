package dev.pelotasplus.frontier.measure

import dev.pelotasplus.frontier.audio.Card
import dev.pelotasplus.frontier.audio.Effect
import dev.pelotasplus.frontier.audio.Renderer
import dev.pelotasplus.frontier.audio.Tune
import dev.pelotasplus.frontier.data.Program
import dev.pelotasplus.frontier.draw.view.Scenery
import dev.pelotasplus.frontier.game.Lasting
import dev.pelotasplus.frontier.game.OpeningBoard
import dev.pelotasplus.frontier.game.SoundBox
import dev.pelotasplus.frontier.rules.files.SaveFolder
import kotlin.time.TimeSource

/** Who listens to a game: in the browser the samples of a pass are made on the same thread as the pass. */
internal class Ear(program: Program) {
    val box = SoundBox(program).apply { plays(OpeningBoard(program, Lasting(SaveFolder()))) }
    private val renderer = Renderer(RATE)

    /** So that nobody leaves the work out. */
    var sum = 0f
        private set

    fun hear() {
        renderer.post(box.pass(2))
        repeat(RATE / 25) { sum += renderer.next() }
    }

    private companion object { const val RATE = 48_000 }
}

/** Pictures and passes with their sound. [view] draws the slowest view, [opening] the slowest scene of the opening. */
internal class Sounds(private val program: Program, private val scenery: Scenery, private val view: () -> Unit, private val opening: () -> Unit) {
    fun measure() {
        with(Ear(program)) {
            box.slots.tune(1)
            sixty("the slowest view with tune 1", view)
        }
        Battles(program, scenery, Ear(program)).withMusic(tune = 5)
        with(Ear(program)) {
            box.slots.tune(Tune.OPENING)
            sixty("the opening with its tune", opening)
        }
        with(Ear(program)) {
            box.card = Card.SPEAKER
            sixty("the noise of the speaker") { box.slots.effect(Effect.WRECK) }
        }
    }

    private fun Ear.sixty(name: String, what: () -> Unit) {
        what()
        repeat(FADES_IN) { hear() }
        val took = LongArray(60) {
            val from = TimeSource.Monotonic.markNow()
            what()
            hear()
            from.elapsedNow().inWholeMicroseconds
        }
        check(sum != 0f) { "it was silent" }
        took.sort()
        println("${Kind.word}pass $name median ${took[30]} us slowest ${took.last()} us")
    }

    /** The tune of the opening comes so slowly that nothing is heard of it for some twenty seconds. */
    private companion object { const val FADES_IN = 600 }
}
