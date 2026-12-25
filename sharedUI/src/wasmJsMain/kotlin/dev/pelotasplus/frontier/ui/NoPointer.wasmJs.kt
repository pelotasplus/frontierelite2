package dev.pelotasplus.frontier.ui

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.fromKeyword

@OptIn(ExperimentalComposeUiApi::class)
internal actual val NO_POINTER: PointerIcon = PointerIcon.fromKeyword("none")
