package com.leonidshutov.purga

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import timber.log.Timber

/**
 * Non-exported receiver for home screen widget button clicks so external apps
 * cannot trigger playback actions on the exported [PurgaWidgetProvider].
 */
class WidgetActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val appContext = context.applicationContext
        SoundManager.initialize(LanguageManager.applyLocale(appContext))
        when (action) {
            PurgaWidgetProvider.ACTION_TOGGLE_PLAY -> {
                if (SoundManager.isAnySoundPlaying()) {
                    SoundManager.pauseAllPlayers(appContext, keepPausedNotification = true)
                } else {
                    val started = SoundManager.resumePlayers(appContext)
                    if (!started && !SoundManager.playFavorites(appContext)) {
                        SoundManager.playRandomMix(appContext)
                    }
                }
            }
            PurgaWidgetProvider.ACTION_PLAY_FAVORITES -> {
                if (!SoundManager.playFavorites(appContext)) {
                    Timber.d("Widget Favorites pressed with no favorites saved")
                }
            }
        }
        PurgaWidgetProvider.updateAll(appContext)
    }
}

class PurgaWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        SoundManager.initialize(LanguageManager.applyLocale(context.applicationContext))
        appWidgetIds.forEach { widgetId ->
            appWidgetManager.updateAppWidget(widgetId, buildRemoteViews(context))
        }
    }

    companion object {
        const val ACTION_TOGGLE_PLAY = "com.leonidshutov.purga.WIDGET_TOGGLE_PLAY"
        const val ACTION_PLAY_FAVORITES = "com.leonidshutov.purga.WIDGET_PLAY_FAVORITES"

        fun updateAll(context: Context) {
            val appContext = context.applicationContext
            val manager = AppWidgetManager.getInstance(appContext)
            val ids = manager.getAppWidgetIds(ComponentName(appContext, PurgaWidgetProvider::class.java))
            if (ids.isEmpty()) return
            val views = buildRemoteViews(appContext)
            ids.forEach { id ->
                runCatching { manager.updateAppWidget(id, views) }
                    .onFailure { e -> Timber.w(e, "Failed to update widget $id") }
            }
        }

        private fun buildRemoteViews(context: Context): RemoteViews {
            val localizedContext = LanguageManager.applyLocale(context)
            val isPlaying = SoundManager.isAnySoundPlaying()
            val labels = SoundManager.getDisplaySoundLabels(context)

            val subtitle = when {
                isPlaying && labels.isNotEmpty() -> labels.joinToString(", ")
                isPlaying -> localizedContext.getString(R.string.playing_nature_sounds)
                labels.isNotEmpty() -> labels.joinToString(", ")
                else -> localizedContext.getString(R.string.widget_tap_to_play)
            }

            val views = RemoteViews(context.packageName, R.layout.widget_purga)
            views.setTextViewText(R.id.widget_title, localizedContext.getString(R.string.app_name))
            views.setTextViewText(R.id.widget_subtitle, subtitle)
            views.setImageViewResource(
                R.id.widget_play_pause_btn,
                if (isPlaying) R.drawable.ic_media_pause else R.drawable.ic_media_play
            )
            views.setContentDescription(
                R.id.widget_play_pause_btn,
                localizedContext.getString(if (isPlaying) R.string.pause else R.string.play)
            )

            val openAppIntent = Intent(context, MainActivity::class.java).apply {
                action = Intent.ACTION_MAIN
                addCategory(Intent.CATEGORY_LAUNCHER)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            val openAppPending = PendingIntent.getActivity(
                context,
                10,
                openAppIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, openAppPending)

            val toggleIntent = Intent(context, WidgetActionReceiver::class.java).apply {
                action = ACTION_TOGGLE_PLAY
            }
            val togglePending = PendingIntent.getBroadcast(
                context,
                11,
                toggleIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_play_pause_btn, togglePending)

            val favIntent = Intent(context, WidgetActionReceiver::class.java).apply {
                action = ACTION_PLAY_FAVORITES
            }
            val favPending = PendingIntent.getBroadcast(
                context,
                12,
                favIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_favorites_btn, favPending)

            return views
        }
    }
}
