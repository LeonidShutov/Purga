package com.leonidshutov.purga

import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf

data class ButtonData(
    val key: String,
    val rawResourceId: Int = 0,
    val fileName: String,
    val label: String,
    var lastPosition: Int = 0,
    val volumeState: MutableFloatState = mutableFloatStateOf(1.0f),
    val panState: MutableFloatState = mutableFloatStateOf(0.0f),
    val isPlaying: MutableState<Boolean> = mutableStateOf(false),
    val isFavorite: MutableState<Boolean> = mutableStateOf(false),
    val isCustom: Boolean = false,
    val customFilePath: String? = null
) {
    var volume: Float
        get() = volumeState.floatValue
        set(value) {
            volumeState.floatValue = value
        }

    var pan: Float
        get() = panState.floatValue
        set(value) {
            panState.floatValue = value
        }
}
