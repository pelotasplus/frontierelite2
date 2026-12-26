package dev.pelotasplus.frontier

import dev.pelotasplus.frontier.game.Pages
import dev.pelotasplus.frontier.rules.State
import dev.pelotasplus.frontier.rules.desk.Desk
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Recorded scenes of careers, and what followed the saves that the original loaded: played by our rules with our pages. */
class CareersTest {
    private fun all(names: List<String>, scenes: Int, passes: Int, step: String = "step4") {
        val wrong = ArrayList<String>()
        var played = 0
        var many = 0
        for (name in names) for (course in Reference.courses(name, step)) {
            many++
            try {
                played += Flown(course, pressed = { key(course.name, this, it) }, screens = ::Pages).fly()
            } catch (e: AssertionError) {
                wrong += e.message.orEmpty()
            } catch (e: Exception) {
                wrong += "${course.name}: ${e.stackTraceToString().lines().filter { "java.base" !in it }.take(18).joinToString("\n")}"
            }
        }
        assertTrue(wrong.isEmpty(), "${wrong.size} of $many\n" + wrong.joinToString("\n"))
        assertEquals(scenes, many)
        assertEquals(passes, played)
    }

    private fun careers(step: String) =
        Original.folder("frontier.reference.dir").resolve(step).list()!!.filter { it.startsWith("career") }.sorted().map { it.removeSuffix(".json.gz") }

    @Test fun everyCareer() = all(careers("step4"), 136, 1741)

    /** With shots, police and prison. */
    @Test fun everyCareerWithAFight() = all(careers("step5"), 8, 155, "step5")

    /** With contracts, passengers, a crew and mining machines. */
    @Test fun everyCareerWithAContract() = all(careers("step6"), 40, 978, "step6")

    @Test fun everyRecordedFight() = all((1..19).map { "fight$it" }, 55, 1606, "step5")

    @Test fun everyOwnSave() = all((1..5).map { "ownsave$it" }, 5, 100)

    companion object {
        /** Where the original takes the second word of a row for the keys 1 to 4, because a body moved last. In the app that is always the first. */
        private val SECOND_WORD = setOf("career19, 15")
        private val FIGURES = '1'.code..'4'.code

        fun key(scene: String, state: State, key: Int) = if (scene in SECOND_WORD && state.desk.page != Desk.SERVICES && key in FIGURES) key - '1'.code + 0x90 else key
    }
}
