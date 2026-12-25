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

/**
 * The whole app. [pick] lets the player choose files, where the platform can, and answers null when they cannot be read;
 * [problem] says where the platform has looked for them. [picked] are files that come without the call of [pick], as on
 * Android, where the app may be started anew while the player chooses.
 */
@Composable
fun App(store: GameStore, pick: ((onFiles: (Map<String, ByteArray>?) -> Unit) -> Unit)?, problem: String? = null, picked: Picked? = null) {
    var showing by remember { mutableStateOf<Showing>(Showing.Nothing) }

    /** Whether they are the game. */
    fun open(files: Map<String, ByteArray>?, otherwise: String?): Boolean {
        showing = try {
            if (files == null) Showing.Files(otherwise) else Showing.Game(Session(GameFiles.open(files)))
        } catch (e: ImportException) {
            Showing.Files(e.message)
        }
        return showing is Showing.Game
    }

    // The game goes on whether they can be kept or not.
    fun take(files: Map<String, ByteArray>?) {
        if (open(files, "The files could not be read.")) store.save(files!!) {}
    }

    LaunchedEffect(store, picked) { if (picked != null) take(picked.files) else store.load { open(it, null) } }
    MaterialTheme(darkColorScheme(background = Color.Black, surface = Color.Black)) {
        Surface(Modifier.fillMaxSize()) {
            when (val now = showing) {
                Showing.Nothing -> {}
                is Showing.Files -> FilesScreen(now.message, problem, pick?.let { choose -> { choose(::take) } })
                is Showing.Game -> {
                    // The game stands still while the library is open.
                    var isLibrary by remember(now) { mutableStateOf(false) }
                    if (isLibrary) LibraryScreen(now.session.library) { isLibrary = false } else GameScreen(now.session) { isLibrary = true }
                }
            }
        }
    }
}
