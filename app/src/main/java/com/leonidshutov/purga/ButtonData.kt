package com.leonidshutov.purga

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf

data class ButtonData(
    var lastPosition: Int = 0,
    val rawResourceId: Int,
    val fileName: String,
    val label: String,
    var volume: Float = 1.0f,
    val isPlaying: MutableState<Boolean> = mutableStateOf(false)
)
