package com.leonidshutov.purga

import android.content.ComponentName
import android.content.Context
import android.graphics.drawable.Icon
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import timber.log.Timber

class PurgaTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        SoundManager.initialize(LanguageManager.applyLocale(applicationContext))
        updateTileState()
    }

    override fun onClick() {
        super.onClick()
        val localizedContext = LanguageManager.applyLocale(applicationContext)
        SoundManager.initialize(localizedContext)
        if (SoundManager.isAnySoundPlaying()) {
            SoundManager.pauseAllPlayers(applicationContext, keepPausedNotification = true)
        } else {
            val started = SoundManager.resumePlayers(applicationContext)
            if (!started) {
                if (!SoundManager.playFavorites(applicationContext)) {
                    SoundManager.playRandomMix(applicationContext)
                }
            }
        }
        updateTileState()
    }

    private fun updateTileState() {
        val tile = qsTile ?: return
        val localizedContext = LanguageManager.applyLocale(applicationContext)
        val isPlaying = SoundManager.isAnySoundPlaying()
        tile.state = if (isPlaying) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = localizedContext.getString(R.string.app_name)
        val labels = SoundManager.getDisplaySoundLabels(this)
        tile.subtitle = when {
            isPlaying && labels.isNotEmpty() -> labels.joinToString(", ")
            isPlaying -> localizedContext.getString(R.string.playing_nature_sounds)
            labels.isNotEmpty() -> labels.joinToString(", ")
            else -> localizedContext.getString(R.string.play)
        }
        tile.icon = Icon.createWithResource(this, R.drawable.ic_notification)
        runCatching { tile.updateTile() }
            .onFailure { e -> Timber.w(e, "Failed to update Quick Settings tile") }
    }

    companion object {
        fun requestUpdate(context: Context) {
            runCatching {
                requestListeningState(
                    context.applicationContext,
                    ComponentName(context.applicationContext, PurgaTileService::class.java)
                )
            }.onFailure { e ->
                Timber.w(e, "Failed to request QS tile update")
            }
        }
    }
}
