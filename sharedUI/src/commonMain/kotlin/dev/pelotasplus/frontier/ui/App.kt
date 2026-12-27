package dev.pelotasplus.frontier.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import dev.pelotasplus.frontier.audio.Card
import dev.pelotasplus.frontier.data.GameFiles
import dev.pelotasplus.frontier.data.ImportException

private sealed interface Showing {
    object Nothing : Showing
    class Files(val message: String?) : Showing
    class Game(val session: Session) : Showing
}

/** Files that a player chose, or null when they cannot be read. */
class Picked(val files: Map<String, ByteArray>?)

/** What lives longer than what is on the screen: the game that is played. The page, the window or the app keeps one. */
class Kept(internal val sound: SoundOutput = NoOutput) {
    /** What the player chose, or had chosen before; null until that is known. */
    internal var card: Card? = null

    /** The app is out of sight. */
    var isResting by sound::isResting

    var session: Session? = null
        internal set

    /** The files it was made from, where they came by themselves. */
    internal var taken: Picked? = null
}

/**
 * The whole app. [store] keeps the game and [saves] what the player saves. [pick] lets the player choose files, where the platform can, and answers null when they cannot be read;
 * [problem] says where the platform has looked for them. [picked] are files that come without the call of [pick], as on
 * Android, where the app may be started anew while the player chooses. The game goes on in what is [kept]. [settings] keep the sound card.
 * Where it [isTouch] the buttons for the thumbs are there from the start.
 */
@Composable
fun App(store: GameStore, saves: SaveStore, pick: ((onFiles: (Map<String, ByteArray>?) -> Unit) -> Unit)?, problem: String? = null, picked: Picked? = null, kept: Kept = remember { Kept() },
        settings: Settings = NoSettings, isTouch: Boolean = false) {
    var showing by remember { mutableStateOf(kept.session?.let(Showing::Game) ?: Showing.Nothing) }

    /** Whether they are the game. */
    fun open(files: Map<String, ByteArray>?, otherwise: String?): Boolean {
        showing = try {
            if (files == null) Showing.Files(otherwise) else Showing.Game(Session(GameFiles.open(files), saves, kept.sound).also {
                kept.card?.let { card -> it.card = card }
                if (isTouch) it.touched()
                kept.session = it
            })
        } catch (e: ImportException) {
            Showing.Files(e.message)
        }
        return showing is Showing.Game
    }

    // The game goes on whether they can be kept or not.
    fun take(files: Map<String, ByteArray>?) {
        if (open(files, "The files could not be read.")) store.save(files!!) {}
    }

    LaunchedEffect(store, picked) {
        if (picked != null && picked !== kept.taken) {
            kept.taken = picked
            take(picked.files)
        } else if (kept.session == null) store.load { open(it, null) }
    }
    LaunchedEffect(settings) {
        if (kept.card == null) settings.load { word ->
            // Who was faster than the file has chosen.
            if (kept.card == null) cardOf(word).let {
                kept.card = it
                kept.session?.card = it
            }
        }
    }
    fun choose(card: Card) {
        kept.card = card
        kept.session?.card = card
        settings.keep(card.word)
    }
    MaterialTheme(darkColorScheme(background = Color.Black, surface = Color.Black)) {
        Surface(Modifier.fillMaxSize()) {
            when (val now = showing) {
                Showing.Nothing -> {}
                is Showing.Files -> FilesScreen(now.message, problem, pick?.let { choose -> { choose(::take) } })
                is Showing.Game -> {
                    // The game stands still while the library is open.
                    if (now.session.isLibrary) LibraryScreen(
                        now.session.library, now.session.saves,
                        onNewGame = if (now.session.now is Session.Flight) ({
                            now.session.startAnew()
                            now.session.isLibrary = false
                        }) else null,
                    ) { now.session.isLibrary = false } else GameScreen(now.session, ::choose) { now.session.isLibrary = true }
                }
            }
        }
    }
}
