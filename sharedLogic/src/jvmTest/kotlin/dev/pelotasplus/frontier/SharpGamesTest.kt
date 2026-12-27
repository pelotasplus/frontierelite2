package dev.pelotasplus.frontier

import dev.pelotasplus.frontier.rules.State
import dev.pelotasplus.frontier.screens.Input
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Which picture somebody looks at changes nothing in the game: the recorded scenes, played once with the original's and once with the two in turn. */
class SharpGamesTest {
    /** How many passes had the sharp picture; scenes at a desk have none. */
    private var meshes = 0

    /** All that a pass leaves: the state with its dice, the colours and the numbers they have, the picture and the sounds. */
    private fun Player.left() = listOf(
        state.snapshot().contentHashCode(), screen.shown.pixels.contentHashCode(), screen.shown.palette.rgb.contentHashCode(), state.world.colours.state().contentHashCode(),
        heard.calls.hashCode(), doing,
    )

    /** What each pass of a game leaves that [begins] so and gets this [input]. */
    private fun play(many: Int, isSharp: Boolean, begins: Player.() -> Unit = {}, input: (Int) -> Input): List<List<Int>> {
        val player = Player(0x201)
        player.begins()
        return List(many) { n ->
            player.screen.rows = if (isSharp && n / 7 % 2 == 0) 1080 else null
            player.pass(input(n))
            if (player.screen.shown.sharp != null) meshes++
            player.left()
        }
    }

    private fun assertSame(name: String, many: Int, begins: Player.() -> Unit = {}, input: (Int) -> Input) {
        val one = play(many, false, begins, input)
        val two = play(many, true, begins, input)
        val at = one.indices.firstOrNull { one[it] != two[it] } ?: return
        throw AssertionError("$name, pass $at: ${one[at]} and ${two[at]}")
    }

    private fun recorded(names: List<String>, step: String): Int {
        var passes = 0
        for (name in names) for (course in Reference.courses(name, step)) {
            val theirs = State.of(Original.program)
            val keys = course.passes.map { pass ->
                theirs.load(pass.moved)
                theirs.world.data[0x8908].toInt() and 0xFF
            }.toList()
            passes += keys.size
            assertSame(course.name, keys.size, { state.load(course.start) }) { Input(keys = if (keys[it] == 0) emptyList() else listOf(keys[it])) }
        }
        return passes
    }

    private fun careers(step: String) = Original.folder("frontier.reference.dir").resolve(step).list()!!.filter { it.startsWith("career") }.map { it.removeSuffix(".json.gz") }

    @AfterTest fun wereSharp() = assertTrue(meshes > 200, "$meshes sharp pictures")

    @Test fun flightsAndJumps() = assertTrue(recorded((1..15).map { "fly$it" } + (1..6).map { "jump$it" }, "step3") > 1600)
    @Test fun fights() = assertTrue(recorded((1..19).map { "fight$it" }, "step5") > 1500)
    @Test fun careers() = assertTrue(listOf("step4", "step5", "step6").sumOf { recorded(careers(it), it) } > 2500)

    /** Keys by chance, over all pages. */
    @Test fun anythingAtAll() {
        for (seed in 1..6) {
            val dice = Random(seed)
            val inputs = List(700) {
                val key = when (dice.nextInt(12)) { 0 -> 0xF1 + dice.nextInt(4); 1 -> 0xC1 + dice.nextInt(5); 2 -> 1 + dice.nextInt(255); 3 -> 7; 4 -> '1'.code + dice.nextInt(9); else -> 0 }
                Input(keys = if (key == 0) emptyList() else listOf(key), held = if (dice.nextInt(3) == 0) setOf(dice.nextInt(1, 90)) else emptySet(), place = dice.nextInt(320) to dice.nextInt(200))
            }
            assertSame("game $seed", inputs.size) { inputs[it] }
        }
    }
}
