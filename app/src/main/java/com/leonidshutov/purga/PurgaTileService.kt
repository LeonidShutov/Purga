package com.leonidshutov.purga

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import timber.log.Timber

open class PurgaTileService : TileService() {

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
            updateTileState()
        } else {
            launchTileStartActivity()
        }
    }

    internal open fun launchTileStartActivity() {
        val intent = Intent(this, TileStartActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val pendingIntent = PendingIntent.getActivity(
                    this,
                    REQUEST_CODE_TILE_START,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                startActivityAndCollapse(pendingIntent)
            } else {
                startActivityAndCollapseLegacy(intent)
            }
        }.onFailure { e ->
            Timber.w(e, "Failed to launch TileStartActivity from Quick Settings tile")
        }
    }

    @Suppress("DEPRECATION")
    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun startActivityAndCollapseLegacy(intent: Intent) {
        startActivityAndCollapse(intent)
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
        private const val REQUEST_CODE_TILE_START = 20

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
