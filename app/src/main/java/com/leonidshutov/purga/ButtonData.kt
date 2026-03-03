package com.leonidshutov.purga

import android.content.Context
import android.media.MediaPlayer
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf

data class ButtonData(
    val mediaPlayer: MediaPlayer,
    var lastPosition: Int = 0,
    val context: Context,
    val rawResourceId: Int,
    val fileName: String,
    val label: String,
    var volume: Float = 1.0f,
    var isPlaying: MutableState<Boolean> = mutableStateOf(false)
)
