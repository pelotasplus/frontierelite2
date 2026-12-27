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
    internal var choices: Choices? = null

    /** The app is out of sight. */
    var isResting by sound::isResting

    /** How many windows of the app are seen: for a moment, or side by side, there may be two. */
    private var seen = 0

    /** A window of the app is seen. */
    fun comes() {
        seen++
        isResting = false
    }

    /** It is no more. After the last one the app may be ended. */
    fun goes() {
        if (--seen > 0) return
        isResting = true
        keep()
    }

    var session: Session? by mutableStateOf(null)
        internal set

    /** The game is on the screen, its opening too, and not the library. */
    val isPlayed: Boolean get() = session?.isLibrary == false

    /** Its time runs, whether anybody touches the screen or not. */
    val isAwake: Boolean get() = isPlayed && session?.isRunning == true

    /** Whether the button Back of a phone has a meaning of its own. */
    val canGoBack: Boolean get() = session?.canGoBack == true

    /** No: it is the system's. */
    fun back(): Boolean = session?.back() == true

    /** The app goes out of sight, and may be ended there. Before there is a game there is nothing to keep, and what is kept already stays. */
    fun keep() { session?.keep() }

    /** The files it was made from, where they came by themselves. */
    internal var taken: Picked? = null
}

/**
 * The whole app. [store] keeps the game and [saves] what the player saves. [pick] lets the player choose files, where the platform can, and answers null when they cannot be read;
 * [problem] says where the platform has looked for them. [picked] are files that come without the call of [pick], as on
 * Android, where the app may be started anew while the player chooses. The game goes on in what is [kept]. [settings] keep the sound card and the kind of picture,
 * and the [keeper] the game of a run that was ended while nobody saw it.
 * Where it [isTouch] the buttons for the thumbs are there from the start.
 */
@Composable
fun App(store: GameStore, saves: SaveStore, pick: ((onFiles: (Map<String, ByteArray>?) -> Unit) -> Unit)?, problem: String? = null, picked: Picked? = null, kept: Kept = remember { Kept() },
        settings: Settings = NoSettings, isTouch: Boolean = false, keeper: GameKeeper = NoKeeper) {
    var showing by remember { mutableStateOf(kept.session?.let(Showing::Game) ?: Showing.Nothing) }

    /** Whether they are the game. */
    fun open(files: Map<String, ByteArray>?, otherwise: String?, game: ByteArray? = null): Boolean {
        showing = try {
            if (files == null) Showing.Files(otherwise) else Showing.Game(Session(GameFiles.open(files), saves, kept.sound, keeper, game).also {
                kept.choices?.let { choices -> it.choices = choices }
                if (isTouch) it.touched()
                kept.session = it
                // It came too late to be seen, and nobody may ask for it again.
                if (kept.isResting) it.keep()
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
        } else if (kept.session == null) store.load { files ->
            // Without the files nothing can be done with a game, and it stays.
            if (files == null) open(null, null) else keeper.load { game ->
                // Another window may have asked too, and only one of them has it.
                kept.session?.let { showing = Showing.Game(it) } ?: open(files, null, game)
            }
        }
    }
    LaunchedEffect(settings) {
        if (kept.choices == null) settings.load { words ->
            // Who was faster than the file has chosen.
            if (kept.choices == null) choicesOf(words).let {
                kept.choices = it
                kept.session?.choices = it
            }
        }
    }
    fun choose(choices: Choices) {
        kept.choices = choices
        settings.keep(choices.words)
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
                        isGuide = now.session.isGuide, isTouch = now.session.hasPad,
                    ) { now.session.isLibrary = false } else GameScreen(
                        now.session,
                        onCard = {
                            now.session.card = it
                            choose(now.session.choices)
                        },
                        onLook = {
                            now.session.look = it
                            choose(now.session.choices)
                        },
                        onGuide = { now.session.opensLibrary(isGuide = true) },
                    ) { now.session.opensLibrary(isGuide = false) }
                }
            }
        }
    }
}
