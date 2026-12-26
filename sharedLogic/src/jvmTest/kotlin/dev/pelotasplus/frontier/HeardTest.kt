package dev.pelotasplus.frontier

import dev.pelotasplus.frontier.game.Pages
import dev.pelotasplus.frontier.game.Rules
import dev.pelotasplus.frontier.game.Screens
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Which sound the game asks for, and when: the recorded flights, jumps, fights and careers once more. */
class HeardTest {
    /** What was asked in each third of each pass of a scene. */
    private class Scene(json: kotlinx.serialization.json.JsonObject) {
        val name = json.getValue("name").jsonPrimitive.content
        val script = json.getValue("script").jsonPrimitive.content
        val hums = json.getValue("hums").jsonPrimitive.content == "true"
        private val all = json.list("moments").map { it.list }.map { (where, calls) -> where.text to calls.list.map { it.list } }

        /** The models of the view ask too; the others do not depend on what is drawn. */
        fun moments(withModels: Boolean): List<List<Heard.Call>> {
            val out = ArrayList<List<Heard.Call>>()
            var since = emptyList<Heard.Call>()
            for ((where, calls) in if (all[0].first == START) all.drop(1) else all) {
                since = since + calls.filter { withModels || it[4].text != MODEL }.map { (slot, ax, bx, cx) -> Heard.recorded(slot.bits, ax.bits, bx.bits, cx.bits) }
                if (where == EVENT) continue
                out += since
                since = emptyList()
            }
            return out
        }

    }

    private val scenes = Reference.head("heard", "step7").list("cases").map { Scene(it.obj) }

    private fun courses(script: String) = STEPS.filter { Original.folder("frontier.reference.dir").resolve("$it/$script.json.gz").exists() }
        .flatMap { Reference.courses(script, it) }.associateBy { it.name }

    /** Plays all scenes of a [kind]; the number of those that were heard. */
    private fun all(kind: String, draws: Boolean = false, screens: (Rules) -> Screens = { NoScreens }): Int {
        val wrong = ArrayList<String>()
        var played = 0
        for ((script, mine) in scenes.filter { it.script.startsWith(kind) }.groupBy { it.script }) {
            val courses = courses(script)
            for (scene in mine) {
                played++
                val course = checkNotNull(courses[scene.name]) { "no course ${scene.name}" }
                val heard = Heard()
                try {
                    Flown(course, draws, { CareersTest.key(course.name, state = this, key = it) }, heard, screens).also { if (scene.hums) it.state.files.tune = -1 }.fly()
                } catch (e: AssertionError) {
                    wrong += e.message.orEmpty().take(400)
                    continue
                }
                // The pass in which the game ends has its moments elsewhere, so it counts as one.
                val wanted = scene.moments(draws).let { if (course.end == null) it else it.take(heard.moments.size - 1).plusElement(it.drop(heard.moments.size - 1).flatten()) }
                // The recording may go on for a pass at most.
                val most = if (wanted.size - heard.moments.size in 0..3) heard.moments.size else maxOf(heard.moments.size, wanted.size)
                val n = (0 until most).firstOrNull { heard.moments.getOrNull(it) != wanted.getOrNull(it) } ?: continue
                wrong += "${scene.name}, pass ${n / 3}, part ${n % 3} of ${heard.moments.size} and ${wanted.size}: ${heard.moments.getOrNull(n)}, not ${wanted.getOrNull(n)}"
            }
        }
        assertTrue(wrong.isEmpty(), "${wrong.size} of $played\n" + wrong.joinToString("\n"))
        return played
    }

    @Test fun everyCareer() = assertEquals(168, all("career", screens = ::Pages))
    @Test fun everyFlight() = assertEquals(15, all("fly", draws = true))
    @Test fun everyJump() = assertEquals(16, all("jump", draws = true))
    @Test fun everyFight() = assertEquals(52, all("fight", draws = true))

    private companion object {
        val STEPS = listOf("step3", "step4", "step5", "step6")
        const val START = "main:02ce"
        const val EVENT = "main:061a"
        const val MODEL = "main:8125"
    }
}
