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
    class Pages(val library: Library) : Showing
}

/**
 * The whole app. [pick] lets the player choose files, where the platform can, and answers null when they cannot be read;
 * [problem] says where the platform has looked for them.
 */
@Composable
fun App(store: GameStore, pick: ((onFiles: (Map<String, ByteArray>?) -> Unit) -> Unit)?, problem: String? = null) {
    var showing by remember { mutableStateOf<Showing>(Showing.Nothing) }

    /** Whether they are the game. */
    fun open(files: Map<String, ByteArray>?, otherwise: String?): Boolean {
        showing = try {
            if (files == null) Showing.Files(otherwise) else Showing.Pages(Library(GameFiles.open(files)))
        } catch (e: ImportException) {
            Showing.Files(e.message)
        }
        return showing is Showing.Pages
    }

    LaunchedEffect(store) { store.load { open(it, null) } }
    MaterialTheme(darkColorScheme(background = Color.Black, surface = Color.Black)) {
        Surface(Modifier.fillMaxSize()) {
            when (val now = showing) {
                Showing.Nothing -> {}
                is Showing.Files -> FilesScreen(now.message, problem, pick?.let { choose ->
                    // The game goes on whether they can be kept or not.
                    { choose { files -> if (open(files, "The files could not be read.")) store.save(files!!) {} } }
                })
                is Showing.Pages -> LibraryScreen(now.library)
            }
        }
    }
}
