package dev.pelotasplus.frontier

import dev.pelotasplus.frontier.game.Pages
import dev.pelotasplus.frontier.rules.desk.Desk
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Recorded scenes of careers, and what followed the saves that the original loaded: played by our rules with our pages. */
class CareersTest {
    private fun all(names: List<String>, scenes: Int, passes: Int) {
        val wrong = ArrayList<String>()
        var played = 0
        var many = 0
        for (name in names) for (course in Reference.courses(name, "step4")) {
            many++
            try {
                played += Flown(course, pressed = { if (course.name in SECOND_WORD && desk.page != Desk.SERVICES && it in FIGURES) it - '1'.code + 0x90 else it }, screens = ::Pages).fly()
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

    @Test fun everyCareer() =
        all(Original.folder("frontier.reference.dir").resolve("step4").list()!!.filter { it.startsWith("career") }.sorted().map { it.removeSuffix(".json.gz") }, 136, 1741)

    /** All but the second: in that a missile flies, which waits for step 5. */
    @Test fun everyOwnSave() = all(listOf(1, 3, 4, 5).map { "ownsave$it" }, 4, 80)

    private companion object {
        /** Where the original takes the second word of a row for the keys 1 to 4, because a body moved last. In the app that is always the first. */
        val SECOND_WORD = setOf("career19, 15")
        val FIGURES = '1'.code..'4'.code
    }
}
