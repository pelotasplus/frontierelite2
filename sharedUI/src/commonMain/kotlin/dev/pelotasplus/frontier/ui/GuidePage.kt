package dev.pelotasplus.frontier.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp

internal const val HOW_TO_PLAY = "How to play"

/** A part of the guide. What is pressed stands between two `, and what is read on the screen between two *, as in the README, which says the same. */
internal class Chapter(val title: String, val lines: List<String>, val isInOrder: Boolean = false)

/** Our own words, for who never played it: by keys and the mouse, or where it [isTouch] by fingers. GuideTest does what the steps say. */
internal fun guide(isTouch: Boolean): List<Chapter> {
    fun say(keys: String, fingers: String) = if (isTouch) fingers else keys
    return listOf(
        Chapter(
            "What this game is",
            listOf("You have a small ship, 100 credits, and all the stars. Nobody tells you what to do: trade, carry people and parcels, hunt, dig, or look around. There is no end to reach, only a better ship and a name that people know."),
        ),
        Chapter(
            "Your first flight",
            listOf(
                say(
                    "At the opening press `1`. You stand in a port on Merlin. `F1` goes round the views: ahead, behind, from the turret, from outside.",
                    "At the opening tap anywhere for the choice, then the first of the three starts. You stand in a port on Merlin. `View` goes round the views: ahead, behind, from the turret, from outside.",
                ),
                say("`F4` is the desk of the port. `1` asks for leave to start, and the view comes back.", "The telephone at the left below is the desk of the port. Tap *Launch Request*, and the view comes back."),
                say(
                    "`F7` starts the engines, and the ship rises by itself. When *Alt.* says 300 m, press `F9` to take the wheels in.",
                    "The icon above 7 starts the engines, and the ship rises by itself. When *Alt.* says 300 m, tap the icon above 9: the wheels go in.",
                ),
                say("Hold `Z` for a second, until you see nothing but sky.", "Put a finger on the view and drag it slowly down, a third of the picture, until you see nothing but sky."),
                say("Hold `Enter` for three seconds. *Set* is the speed that you ask for: some 50,000 km/h.", "Hold `Faster` for three seconds. *Set* is the speed that you ask for: some 50,000 km/h."),
                say("`]` makes the time faster. When *Actual* is above 25,000 km/h, you are high enough: `[` makes it slower again.", "`»` makes the time faster. When *Actual* is above 25,000 km/h, you are high enough: `«` makes it slower again."),
                say("`F1` shows what is behind you, and in the middle, far below, is the port. Click it: a green frame closes around it.", "`View` shows what is behind you, and in the middle, far below, is the port. Tap it: a green frame closes around it."),
                say(
                    "Press `F7` until the panel says *Autopilot*. It flies back and lands without you. `]` makes the way shorter: again, whenever the time has become slow.",
                    "Tap the icon above 7 until the panel says *Autopilot*. It flies back and lands without you. `»` makes the way shorter: again, whenever the time has become slow.",
                ),
                say("Save in the port: `Esc` twice, `F8`, and a click on *OK*. `F1` leads back to the view.", "Save in the port: `Esc` twice, the icon above 8, and *OK*. `View` leads back to the view."),
            ),
            isInOrder = true,
        ),
        Chapter(
            "Your first jump",
            listOf(
                say("`F4`, then `4`: the stock market. Click *Buy* beside *Animal Meat*: a tonne for some 95 credits, nearly all that you have.", "The telephone, then *Stockmarket*. Tap *Buy* beside *Animal Meat*: a tonne for some 95 credits, nearly all that you have."),
                say(
                    "`F1` until the panel says *Front View*. Then start and climb as before, until *Actual* is above 25,000 km/h.",
                    "`View` until the panel says *Front View*. Then start and climb as before, until *Actual* is above 25,000 km/h.",
                ),
                say("`F2` is the map of the stars. Hold right and up until the panel names *Barnards Star*, 5.42 light years away.", "The second icon at the left below is the map of the stars. Hold `▶` and `▲` until the panel names *Barnards Star*, 5.42 light years away."),
                say("`F1`, then `F8`: the jump. It takes five days, and the tonne of hydrogen that was in your hold.", "`View`, then the icon above 8: the jump. It takes five days, and the tonne of hydrogen that was in your hold."),
                say(
                    "`F2` twice: what goes round the new star. Hold the mouse on the yellow lens at 7 until the planet *Cooke* stands clear of the star, and click it. Then click the lens twice, quickly: *Cooke* from near, with a port on it.",
                    "The second icon twice: what goes round the new star. Hold `+` until the planet *Cooke* stands clear of the star, and tap it. Then tap the yellow lens at 7 twice, quickly: *Cooke* from near, with a port on it.",
                ),
                say("`F10`, and a click on the port: *Griffiths Base* or *Miller Depot*. If none is to be seen, the arrows turn the planet.", "The icon above 10, and a tap on the port: *Griffiths Base* or *Miller Depot*. If none is to be seen, a drag turns the planet."),
                say(
                    "`F1`, and `F7` until the panel says *Autopilot*. Then `]` until the time is as fast as it goes: again, whenever it has become slow.",
                    "`View`, and the icon above 7 until the panel says *Autopilot*. Then `»` until the time is as fast as it goes: again, whenever it has become slow.",
                ),
                say("In the port `F4` and `4` again, and *Sell* beside *Animal Meat*: some 170 credits.", "In the port the telephone and *Stockmarket* again, and *Sell* beside *Animal Meat*: some 170 credits."),
                "Before you buy anything else, buy a tonne of *Hydrogen Fuel* for the next jump: the arrow below the list brings up one more row each time. Then save.",
            ),
            isInOrder = true,
        ),
        Chapter(
            "When somebody shoots",
            listOf(
                "About Ross 154 there are few pirates, about Mars none, about Lave many. When one comes, the fast time ends by itself.",
                say("Click him, turn until he is in the middle of the view, and hold `Space`. A gun gets hot: let it rest.", "Tap him, turn until he is in the middle of the view, and hold `Fire`. A gun gets hot: let it rest."),
                say("With a missile on board: `F5`, a click on it, then `M`.", "With a missile on board: tap the scanner in the middle of the panel, then the missile, then *FIRE*."),
                "Or do not fight. A jump ends it at once, when there is fuel for one.",
                "Without an escape capsule the end of the ship is the end of the game. Save in every port.",
            ),
        ),
        Chapter(
            "What costs people their first ship",
            listOf(
                "Fast time close to a planet. You are in the ground before you see it: slow down early.",
                "The autopilot, switched on too low. It flies into the ground, as it did in 1993: climb first.",
                "No fuel after a jump, and no money for it. One tonne of hydrogen stays in the hold, always.",
                "Crimes. A start without leave, a shot near a port and forbidden goods all cost a fine. Pay it at the desk before you leave and before midnight, or it is prison.",
            ),
        ),
    )
}

/** What is between two marks looks different, and the marks are gone. */
@Composable
private fun marked(line: String): AnnotatedString {
    val pressed = SpanStyle(MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
    return buildAnnotatedString {
        for (part in PARTS.findAll(line)) when (part.value.first()) {
            '`' -> withStyle(pressed) { append(part.value.trim('`')) }
            '*' -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { append(part.value.trim('*')) }
            else -> append(part.value)
        }
    }
}

private val PARTS = Regex("`[^`]+`|\\*[^*]+\\*|[^`*]+")

@Composable
internal fun GuidePage(isTouch: Boolean) = Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
    for (chapter in guide(isTouch)) {
        Text(chapter.title, Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleLarge)
        for ((n, line) in chapter.lines.withIndex()) Row(Modifier.widthIn(max = 720.dp), Arrangement.spacedBy(8.dp)) {
            if (chapter.isInOrder) Text("${n + 1}", Modifier.widthIn(min = 20.dp), color = Color.Gray) else if (chapter.lines.size > 1) Text("•", Modifier.widthIn(min = 20.dp), color = Color.Gray)
            Text(marked(line))
        }
    }
}
