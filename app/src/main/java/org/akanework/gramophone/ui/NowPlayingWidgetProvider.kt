package org.akanework.gramophone.ui

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.os.Bundle
import android.util.TypedValue
import android.widget.RemoteViews
import androidx.core.graphics.ColorUtils
import androidx.media3.common.Player
import androidx.palette.graphics.Palette
import androidx.preference.PreferenceManager
import coil3.BitmapImage
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.akanework.gramophone.R
import org.akanework.gramophone.logic.GramophonePlaybackService

private inline val service
    get() = GramophonePlaybackService.instanceForWidgetAndLyricsOnly

class NowPlayingWidgetProvider : AppWidgetProvider() {

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val player = service?.endedWorkaroundPlayer
        when (intent.action) {
            ACTION_TOGGLE_PLAY -> {
                if (player != null) {
                    if (player.isPlaying) player.pause() else player.play()
                }
            }
            ACTION_PREV -> {
                player?.seekToPrevious()
            }
            ACTION_NEXT -> {
                player?.seekToNext()
            }
            ACTION_TOGGLE_REPEAT -> {
                if (player != null) {
                    player.repeatMode = when (player.repeatMode) {
                        Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                        Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                        else -> Player.REPEAT_MODE_OFF
                    }
                }
            }
            ACTION_TOGGLE_SHUFFLE -> {
                if (player != null) {
                    player.shuffleModeEnabled = !player.shuffleModeEnabled
                }
            }
        }
        update(context)
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (appWidgetId in appWidgetIds) {
            updateWidget(context, appWidgetManager, appWidgetId)
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle?
    ) {
        updateWidget(context, appWidgetManager, appWidgetId)
    }

    private data class WidgetColors(
        val playBg: Int,
        val playIcon: Int,
        val titleColor: Int,
        val artistColor: Int
    )

    companion object {
        const val ACTION_TOGGLE_PLAY = "org.akanework.gramophone.nowplayingwidget.TOGGLE_PLAY"
        const val ACTION_PREV = "org.akanework.gramophone.nowplayingwidget.PREV"
        const val ACTION_NEXT = "org.akanework.gramophone.nowplayingwidget.NEXT"
        const val ACTION_TOGGLE_REPEAT = "org.akanework.gramophone.nowplayingwidget.TOGGLE_REPEAT"
        const val ACTION_TOGGLE_SHUFFLE = "org.akanework.gramophone.nowplayingwidget.TOGGLE_SHUFFLE"

        fun update(context: Context) {
            val awm = AppWidgetManager.getInstance(context) ?: return
            val ids = awm.getAppWidgetIds(ComponentName(context, NowPlayingWidgetProvider::class.java))
            if (ids != null && ids.isNotEmpty()) {
                NowPlayingWidgetProvider().onUpdate(context, awm, ids)
            }
        }

        fun hasWidget(context: Context): Boolean {
            val awm = AppWidgetManager.getInstance(context) ?: return false
            return awm.getAppWidgetIds(ComponentName(context, NowPlayingWidgetProvider::class.java)).isNotEmpty()
        }

        private fun getPreferenceInt(prefs: android.content.SharedPreferences, key: String, defaultVal: Int): Int {
            return try {
                val value = prefs.all[key]
                when (value) {
                    is Int -> value
                    is Long -> value.toInt()
                    is Float -> value.toInt()
                    is String -> value.toIntOrNull() ?: defaultVal
                    else -> defaultVal
                }
            } catch (e: Exception) {
                defaultVal
            }
        }

        private fun updateWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int
        ) {
            val views = RemoteViews(context.packageName, R.layout.now_playing_widget)
            val player = service?.endedWorkaroundPlayer

            // Pending Intents
            val mainPi = PendingIntent.getActivity(
                context,
                0,
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.now_playing_widget_root, mainPi)

            val playPi = PendingIntent.getBroadcast(
                context,
                101,
                Intent(context, NowPlayingWidgetProvider::class.java).apply { action = ACTION_TOGGLE_PLAY },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.btn_play_pause_container, playPi)

            val prevPi = PendingIntent.getBroadcast(
                context,
                102,
                Intent(context, NowPlayingWidgetProvider::class.java).apply { action = ACTION_PREV },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.btn_prev, prevPi)

            val nextPi = PendingIntent.getBroadcast(
                context,
                103,
                Intent(context, NowPlayingWidgetProvider::class.java).apply { action = ACTION_NEXT },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.btn_next, nextPi)

            val repeatPi = PendingIntent.getBroadcast(
                context,
                104,
                Intent(context, NowPlayingWidgetProvider::class.java).apply { action = ACTION_TOGGLE_REPEAT },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.btn_repeat, repeatPi)

            val shufflePi = PendingIntent.getBroadcast(
                context,
                105,
                Intent(context, NowPlayingWidgetProvider::class.java).apply { action = ACTION_TOGGLE_SHUFFLE },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.btn_shuffle, shufflePi)

            // Media Info
            val mediaItem = player?.currentMediaItem
            val title = if (mediaItem != null) {
                mediaItem.mediaMetadata.title?.toString() ?: context.getString(R.string.unknown_title)
            } else {
                "No song playing"
            }
            val artist = if (mediaItem != null) {
                mediaItem.mediaMetadata.artist?.toString() ?: ""
            } else {
                ""
            }
            views.setTextViewText(R.id.widget_title, title)
            views.setTextViewText(R.id.widget_artist, artist)

            // Text size from settings
            val prefs = PreferenceManager.getDefaultSharedPreferences(context)
            val titleTextSize = getPreferenceInt(prefs, "now_playing_widget_text_size", 18).toFloat()
            val artistTextSize = (titleTextSize - 4f).coerceAtLeast(10f)
            views.setTextViewTextSize(R.id.widget_title, TypedValue.COMPLEX_UNIT_SP, titleTextSize)
            views.setTextViewTextSize(R.id.widget_artist, TypedValue.COMPLEX_UNIT_SP, artistTextSize)

            // Play/Pause icon state
            val isPlaying = player?.isPlaying == true
            val playPauseIcon = if (isPlaying) R.drawable.ic_pause_filled else R.drawable.ic_play_arrow_filled
            views.setImageViewResource(R.id.ic_play_pause, playPauseIcon)

            // Repeat/Shuffle state indicators
            val repeatMode = player?.repeatMode ?: Player.REPEAT_MODE_OFF
            val repeatIcon = if (repeatMode == Player.REPEAT_MODE_ONE) R.drawable.ic_repeat_one else R.drawable.ic_repeat
            views.setImageViewResource(R.id.btn_repeat, repeatIcon)
            val repeatAlpha = if (repeatMode != Player.REPEAT_MODE_OFF) 255 else 128
            views.setInt(R.id.btn_repeat, "setImageAlpha", repeatAlpha)

            val shuffleEnabled = player?.shuffleModeEnabled == true
            val shuffleAlpha = if (shuffleEnabled) 255 else 128
            views.setInt(R.id.btn_shuffle, "setImageAlpha", shuffleAlpha)

            // Progress Bar
            val position = player?.currentPosition ?: 0L
            val duration = player?.duration ?: 0L
            if (duration > 0) {
                val progress = ((position.toDouble() / duration.toDouble()) * 1000).toInt()
                views.setProgressBar(R.id.widget_progress_bar, 1000, progress.coerceIn(0, 1000), false)
            } else {
                views.setProgressBar(R.id.widget_progress_bar, 1000, 0, false)
            }

            // Album Art & Dynamic Colors
            val artworkData = mediaItem?.mediaMetadata?.artworkData
            val artworkUri = mediaItem?.mediaMetadata?.artworkUri

            val coverBitmap: Bitmap? = try {
                if (artworkData != null && artworkData.isNotEmpty()) {
                    BitmapFactory.decodeByteArray(artworkData, 0, artworkData.size)
                } else if (artworkUri != null) {
                    val streamBitmap = context.contentResolver.openInputStream(artworkUri)?.use { stream ->
                        BitmapFactory.decodeStream(stream)
                    }
                    streamBitmap ?: runBlocking(Dispatchers.IO) {
                        val request = ImageRequest.Builder(context)
                            .data(artworkUri)
                            .size(800, 800)
                            .build()
                        val res = context.imageLoader.execute(request)
                        if (res is SuccessResult) {
                            (res.image as? BitmapImage)?.bitmap ?: res.image.toBitmap()
                        } else null
                    }
                } else null
            } catch (e: Exception) {
                null
            }

            val colors = getWidgetColorScheme(coverBitmap)

            // Apply dynamic colors matching the album cover
            views.setTextColor(R.id.widget_title, colors.titleColor)
            views.setTextColor(R.id.widget_artist, colors.artistColor)
            views.setInt(R.id.btn_play_pause_bg, "setColorFilter", colors.playBg)
            views.setInt(R.id.ic_play_pause, "setColorFilter", colors.playIcon)

            if (coverBitmap != null) {
                val scaledBitmap = scaleBitmapForWidget(coverBitmap, 800)
                views.setImageViewBitmap(R.id.widget_album_art, scaledBitmap)
            } else {
                views.setImageViewResource(R.id.widget_album_art, android.R.color.transparent)
            }

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }

        private fun scaleBitmapForWidget(bitmap: Bitmap, maxDimension: Int = 800): Bitmap {
            val width = bitmap.width
            val height = bitmap.height
            if (width <= maxDimension && height <= maxDimension) return bitmap
            val ratio = width.toFloat() / height.toFloat()
            val newWidth: Int
            val newHeight: Int
            if (width > height) {
                newWidth = maxDimension
                newHeight = (maxDimension / ratio).toInt()
            } else {
                newHeight = maxDimension
                newWidth = (maxDimension * ratio).toInt()
            }
            return Bitmap.createScaledBitmap(bitmap, newWidth.coerceAtLeast(1), newHeight.coerceAtLeast(1), true)
        }

        private fun getWidgetColorScheme(bitmap: Bitmap?): WidgetColors {
            val defaultTitle = Color.WHITE
            val defaultArtist = Color.parseColor("#E0E0E0")
            val defaultPlayBg = Color.parseColor("#38608F")

            if (bitmap == null) {
                return WidgetColors(defaultPlayBg, Color.WHITE, defaultTitle, defaultArtist)
            }

            return try {
                val palette = Palette.from(bitmap).generate()

                val vibrant = palette.vibrantSwatch
                val lightVibrant = palette.lightVibrantSwatch
                val dominant = palette.dominantSwatch
                val muted = palette.mutedSwatch
                val lightMuted = palette.lightMutedSwatch

                // Play Button Background: Vibrant or Dominant color
                val playBg = vibrant?.rgb ?: dominant?.rgb ?: defaultPlayBg
                val playIcon = Color.WHITE

                // Sample top-left background where title is placed
                val sampleX = (bitmap.width * 0.1f).toInt().coerceIn(0, bitmap.width - 1)
                val sampleY = (bitmap.height * 0.1f).toInt().coerceIn(0, bitmap.height - 1)
                val bgSample = try { bitmap.getPixel(sampleX, sampleY) } catch (e: Exception) { Color.BLACK }

                // Soft light color candidate for title
                val candidateTitle = lightVibrant?.rgb ?: lightMuted?.rgb ?: dominant?.bodyTextColor ?: Color.WHITE

                // Check contrast ratio (WCAG >= 3.5 for readability against background)
                val contrast = ColorUtils.calculateContrast(candidateTitle, bgSample)
                val titleColor = if (contrast >= 3.5) {
                    candidateTitle
                } else {
                    // Fallback to pure white if low contrast against background
                    Color.WHITE
                }

                // Artist Name Color: Slightly lighter shade of title color
                val artistColor = ColorUtils.blendARGB(titleColor, Color.WHITE, 0.35f)

                WidgetColors(playBg, playIcon, titleColor, artistColor)
            } catch (e: Exception) {
                WidgetColors(defaultPlayBg, Color.WHITE, defaultTitle, defaultArtist)
            }
        }
    }
}
