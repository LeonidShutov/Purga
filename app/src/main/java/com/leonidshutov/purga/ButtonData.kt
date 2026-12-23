package com.leonidshutov.purga

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf

data class ButtonData(
    val key: String,
    val rawResourceId: Int = 0,
    val fileName: String,
    val label: String,
    var lastPosition: Int = 0,
    var volume: Float = 1.0f,
    var pan: Float = 0.0f,
    val isPlaying: MutableState<Boolean> = mutableStateOf(false),
    val isFavorite: MutableState<Boolean> = mutableStateOf(false),
    val isCustom: Boolean = false,
    val customFilePath: String? = null
)
