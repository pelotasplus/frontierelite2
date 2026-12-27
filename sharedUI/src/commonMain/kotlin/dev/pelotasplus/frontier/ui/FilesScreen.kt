package dev.pelotasplus.frontier.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/** Asks for the game. The files stay on the player's own device. */
@Composable
fun FilesScreen(message: String?, problem: String?, onPick: (() -> Unit)?) {
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp), Arrangement.spacedBy(16.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        Text("Frontier: Elite II", style = MaterialTheme.typography.headlineMedium)
        Text("You need your own copy of Frontier: Elite II for DOS (1993).", textAlign = TextAlign.Center)
        if (message != null) Text(message, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
        if (problem != null) Text(problem, textAlign = TextAlign.Center)
        if (onPick != null) {
            Button(onPick) { Text("Choose the files or a zip") }
            Text("They stay on this device.", style = MaterialTheme.typography.bodySmall)
        }
    }
}
