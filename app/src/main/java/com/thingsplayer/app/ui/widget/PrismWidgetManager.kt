package com.thingsplayer.app.ui.widget

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import android.view.View
import android.widget.RemoteViews
import androidx.core.graphics.createBitmap
import androidx.core.net.toUri
import androidx.palette.graphics.Palette
import com.thingsplayer.app.MainActivity
import com.thingsplayer.app.R
import com.thingsplayer.app.data.model.Song
import com.thingsplayer.app.ui.utils.PlaybackSessionStore

object PrismWidgetManager {

    private const val EMPTY_TITLE = "PRISM PLAYER"
    private const val MAX_ART_SIZE = 256
    private val glassBorder4x1: Bitmap by lazy { createGlassBorderBitmap(640, 168, 48f, 2.5f) }
    private val glassBorder2x2: Bitmap by lazy { createGlassBorderBitmap(360, 360, 48f, 2.5f) }

    @SuppressLint("RemoteViewLayout")
    fun updateAll(context: Context, title: String, artist: String, isPlaying: Boolean, albumArt: Bitmap?, song: Song? = null) {
        val appWidgetManager = AppWidgetManager.getInstance(context)
        val ids4x1 = appWidgetManager.getAppWidgetIds(ComponentName(context, PrismWidgetProvider::class.java))
        val ids2x2 = appWidgetManager.getAppWidgetIds(ComponentName(context, PrismWidgetProvider2x2::class.java))

        if (ids4x1.isEmpty() && ids2x2.isEmpty()) return

        if (title.isEmpty()) {
            ids4x1.forEach { showEmpty4x1(context, appWidgetManager, it) }
            ids2x2.forEach { showEmpty2x2(context, appWidgetManager, it) }
            return
        }

        var accentColor = 0xFFD71921.toInt()
        var bgColor = 0xFF000000.toInt()

        if (albumArt != null) {
            val palette = Palette.from(albumArt).generate()
            accentColor = palette.getLightVibrantColor(palette.getVibrantColor(0xFFD71921.toInt()))
            bgColor = palette.getVibrantColor(palette.getDominantColor(0xFF000000.toInt()))
        }

        if (song != null) {
            PlaybackSessionStore(context).saveCurrentSong(song, accentColor, bgColor)
        }

        val playerIntent = Intent(context, MainActivity::class.java).apply {
            action = PrismWidgetProvider.ACTION_OPEN_PLAYER
            putExtra("EXPAND_PLAYER", true)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }

        update4x1(context, appWidgetManager, ids4x1, title, artist, isPlaying, albumArt, bgColor, playerIntent)
        update2x2(context, appWidgetManager, ids2x2, title, artist, isPlaying, albumArt, bgColor, playerIntent)
    }

    fun showEmpty(context: Context) {
        val appWidgetManager = AppWidgetManager.getInstance(context)
        val ids4x1 = appWidgetManager.getAppWidgetIds(ComponentName(context, PrismWidgetProvider::class.java))
        val ids2x2 = appWidgetManager.getAppWidgetIds(ComponentName(context, PrismWidgetProvider2x2::class.java))
        ids4x1.forEach { showEmpty4x1(context, appWidgetManager, it) }
        ids2x2.forEach { showEmpty2x2(context, appWidgetManager, it) }
    }

    fun restoreState4x1(context: Context, appWidgetManager: AppWidgetManager, ids: IntArray) {
        if (ids.isEmpty()) return
        val metadata = PlaybackSessionStore(context).getLastMetadata()
        if (metadata.title == EMPTY_TITLE || metadata.title.isEmpty()) {
            ids.forEach { showEmpty4x1(context, appWidgetManager, it) }
            return
        }
        val artBitmap = metadata.artUri?.let { loadBitmapFromUri(context, it) }
        val bgBitmap = createHorizontalGradient(metadata.bgColor, 0xFF000000.toInt())
        val playerIntent = Intent(context, MainActivity::class.java).apply {
            action = PrismWidgetProvider.ACTION_OPEN_PLAYER
            putExtra("EXPAND_PLAYER", true)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val views = RemoteViews(context.packageName, R.layout.widget_prism_player).apply {
            setTextViewText(R.id.widget_title, metadata.title.uppercase())
            setTextViewText(R.id.widget_artist, metadata.artist.uppercase())
            setViewVisibility(R.id.widget_no_sig_text, View.GONE)
            if (artBitmap != null) setImageViewBitmap(R.id.widget_album_art, artBitmap)
            else setImageViewResource(R.id.widget_album_art, android.R.drawable.ic_menu_gallery)
            setImageViewBitmap(R.id.widget_bg_gradient, bgBitmap)
            setImageViewBitmap(R.id.widget_glass_border, glassBorder4x1)
            setImageViewResource(R.id.widget_btn_play, android.R.drawable.ic_media_play)
            setInt(R.id.widget_btn_play, "setColorFilter", Color.WHITE)
            bindPlayerPendingIntent4x1(context, this, playerIntent)
            bindButtonIntents4x1(context, this)
        }
        try {
            appWidgetManager.updateAppWidget(ids, views)
        } catch (e: Exception) {
            Log.e("PrismWidgetManager", "Failed to restore 4x1 widget: ${e.message}")
        }
    }

    fun restoreState2x2(context: Context, appWidgetManager: AppWidgetManager, ids: IntArray) {
        if (ids.isEmpty()) return
        val metadata = PlaybackSessionStore(context).getLastMetadata()
        if (metadata.title == EMPTY_TITLE || metadata.title.isEmpty()) {
            ids.forEach { showEmpty2x2(context, appWidgetManager, it) }
            return
        }
        val artBitmap = metadata.artUri?.let { loadBitmapFromUri(context, it) }
        val playerIntent = Intent(context, MainActivity::class.java).apply {
            action = PrismWidgetProvider.ACTION_OPEN_PLAYER
            putExtra("EXPAND_PLAYER", true)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val views = RemoteViews(context.packageName, R.layout.widget_prism_player_2x2).apply {
            setTextViewText(R.id.widget_title, metadata.title.uppercase())
            setTextViewText(R.id.widget_artist, metadata.artist.uppercase())
            setViewVisibility(R.id.widget_no_sig_text, View.GONE)
            if (artBitmap != null) setImageViewBitmap(R.id.widget_album_art, artBitmap)
            else setImageViewResource(R.id.widget_album_art, R.drawable.ic_launcher_foreground)
            setImageViewBitmap(R.id.widget_glass_border, glassBorder2x2)
            setImageViewResource(R.id.widget_btn_play, android.R.drawable.ic_media_play)
            setInt(R.id.widget_btn_play, "setColorFilter", Color.WHITE)
            bindPlayerPendingIntent2x2(context, this, playerIntent)
            bindButtonIntents2x2(context, this)
        }
        try {
            appWidgetManager.updateAppWidget(ids, views)
        } catch (e: Exception) {
            Log.e("PrismWidgetManager", "Failed to restore 2x2 widget: ${e.message}")
        }
    }

    private fun update4x1(
        context: Context,
        appWidgetManager: AppWidgetManager,
        ids: IntArray,
        title: String,
        artist: String,
        isPlaying: Boolean,
        albumArt: Bitmap?,
        bgColor: Int,
        playerIntent: Intent
    ) {
        if (ids.isEmpty()) return
        val views = RemoteViews(context.packageName, R.layout.widget_prism_player).apply {
            setTextViewText(R.id.widget_title, title.uppercase())
            setTextViewText(R.id.widget_artist, artist.uppercase())
            if (albumArt != null) {
                setImageViewBitmap(R.id.widget_album_art, albumArt)
                setViewVisibility(R.id.widget_no_sig_text, View.GONE)
            } else {
                setImageViewResource(R.id.widget_album_art, android.R.drawable.ic_menu_gallery)
                setViewVisibility(R.id.widget_no_sig_text, View.VISIBLE)
            }
            setImageViewBitmap(R.id.widget_bg_gradient, createHorizontalGradient(bgColor, 0xFF000000.toInt()))
            setImageViewBitmap(R.id.widget_glass_border, glassBorder4x1)
            setImageViewResource(R.id.widget_btn_play, if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play)
            setInt(R.id.widget_btn_play, "setColorFilter", Color.WHITE)
            bindPlayerPendingIntent4x1(context, this, playerIntent)
            bindButtonIntents4x1(context, this)
        }
        appWidgetManager.updateAppWidget(ids, views)
    }

    private fun update2x2(
        context: Context,
        appWidgetManager: AppWidgetManager,
        ids: IntArray,
        title: String,
        artist: String,
        isPlaying: Boolean,
        albumArt: Bitmap?,
        bgColor: Int,
        playerIntent: Intent
    ) {
        if (ids.isEmpty()) return
        val views = RemoteViews(context.packageName, R.layout.widget_prism_player_2x2).apply {
            setTextViewText(R.id.widget_title, title.uppercase())
            setTextViewText(R.id.widget_artist, artist.uppercase())
            if (albumArt != null) {
                setImageViewBitmap(R.id.widget_album_art, albumArt)
                setViewVisibility(R.id.widget_no_sig_text, View.GONE)
            } else {
                setImageViewResource(R.id.widget_album_art, R.drawable.ic_launcher_foreground)
                setViewVisibility(R.id.widget_no_sig_text, View.VISIBLE)
            }
            setImageViewBitmap(R.id.widget_glass_border, glassBorder2x2)
            setImageViewResource(R.id.widget_btn_play, if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play)
            setInt(R.id.widget_btn_play, "setColorFilter", Color.WHITE)
            bindPlayerPendingIntent2x2(context, this, playerIntent)
            bindButtonIntents2x2(context, this)
        }
        appWidgetManager.updateAppWidget(ids, views)
    }

    fun showEmpty4x1(context: Context, appWidgetManager: AppWidgetManager, id: Int) {
        val views = RemoteViews(context.packageName, R.layout.widget_prism_player).apply {
            setTextViewText(R.id.widget_title, EMPTY_TITLE)
            setTextViewText(R.id.widget_artist, "READY")
            setViewVisibility(R.id.widget_no_sig_text, View.VISIBLE)
            setImageViewBitmap(R.id.widget_bg_gradient, createHorizontalGradient(Color.BLACK, Color.BLACK))
            setImageViewBitmap(R.id.widget_glass_border, glassBorder4x1)
            setImageViewResource(R.id.widget_btn_play, android.R.drawable.ic_media_play)
            setInt(R.id.widget_btn_play, "setColorFilter", Color.WHITE)
            val openPending = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            setOnClickPendingIntent(R.id.widget_bg_gradient, openPending)
            setOnClickPendingIntent(R.id.widget_title, openPending)
            setOnClickPendingIntent(R.id.widget_artist, openPending)
            setOnClickPendingIntent(R.id.widget_album_art, openPending)
            setOnClickPendingIntent(R.id.widget_no_sig_text, openPending)
            bindButtonIntents4x1(context, this)
        }
        appWidgetManager.updateAppWidget(id, views)
    }

    fun showEmpty2x2(context: Context, appWidgetManager: AppWidgetManager, id: Int) {
        val views = RemoteViews(context.packageName, R.layout.widget_prism_player_2x2).apply {
            setTextViewText(R.id.widget_title, EMPTY_TITLE)
            setTextViewText(R.id.widget_artist, "READY")
            setViewVisibility(R.id.widget_no_sig_text, View.VISIBLE)
            setImageViewResource(R.id.widget_album_art, R.drawable.ic_launcher_foreground)
            setImageViewBitmap(R.id.widget_glass_border, glassBorder2x2)
            setImageViewResource(R.id.widget_btn_play, android.R.drawable.ic_media_play)
            setInt(R.id.widget_btn_play, "setColorFilter", Color.WHITE)
            val openPending = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            setOnClickPendingIntent(R.id.widget_bg_gradient, openPending)
            setOnClickPendingIntent(R.id.widget_title, openPending)
            setOnClickPendingIntent(R.id.widget_artist, openPending)
            setOnClickPendingIntent(R.id.widget_album_art, openPending)
            setOnClickPendingIntent(R.id.widget_no_sig_text, openPending)
            bindButtonIntents2x2(context, this)
        }
        appWidgetManager.updateAppWidget(id, views)
    }

    private fun bindPlayerPendingIntent4x1(context: Context, views: RemoteViews, playerIntent: Intent) {
        val pending = PendingIntent.getActivity(context, 100, playerIntent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        views.setOnClickPendingIntent(R.id.widget_bg_gradient, pending)
        views.setOnClickPendingIntent(R.id.widget_title, pending)
        views.setOnClickPendingIntent(R.id.widget_artist, pending)
        views.setOnClickPendingIntent(R.id.widget_album_art, pending)
    }

    private fun bindButtonIntents4x1(context: Context, views: RemoteViews) {
        views.setOnClickPendingIntent(R.id.widget_btn_prev, broadcastIntent(context, PrismWidgetProvider::class.java, PrismWidgetProvider.ACTION_PREV, 10))
        views.setOnClickPendingIntent(R.id.widget_btn_play, broadcastIntent(context, PrismWidgetProvider::class.java, PrismWidgetProvider.ACTION_PLAY_PAUSE, 11))
        views.setOnClickPendingIntent(R.id.widget_btn_next, broadcastIntent(context, PrismWidgetProvider::class.java, PrismWidgetProvider.ACTION_NEXT, 12))
    }

    private fun bindPlayerPendingIntent2x2(context: Context, views: RemoteViews, playerIntent: Intent) {
        val pending = PendingIntent.getActivity(context, 101, playerIntent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        views.setOnClickPendingIntent(R.id.widget_bg_gradient, pending)
        views.setOnClickPendingIntent(R.id.widget_title, pending)
        views.setOnClickPendingIntent(R.id.widget_artist, pending)
        views.setOnClickPendingIntent(R.id.widget_album_art, pending)
    }

    private fun bindButtonIntents2x2(context: Context, views: RemoteViews) {
        views.setOnClickPendingIntent(R.id.widget_btn_prev, broadcastIntent(context, PrismWidgetProvider2x2::class.java, PrismWidgetProvider.ACTION_PREV, 20))
        views.setOnClickPendingIntent(R.id.widget_btn_play, broadcastIntent(context, PrismWidgetProvider2x2::class.java, PrismWidgetProvider.ACTION_PLAY_PAUSE, 21))
        views.setOnClickPendingIntent(R.id.widget_btn_next, broadcastIntent(context, PrismWidgetProvider2x2::class.java, PrismWidgetProvider.ACTION_NEXT, 22))
    }

    private fun broadcastIntent(context: Context, receiver: Class<*>, action: String, requestCode: Int): PendingIntent {
        val intent = Intent(context, receiver).apply { this.action = action }
        return PendingIntent.getBroadcast(context, requestCode, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun loadBitmapFromUri(context: Context, uriString: String): Bitmap? {
        return try {
            val uri = uriString.toUri()
            val decoded = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, _, _ ->
                    decoder.setTargetSize(MAX_ART_SIZE, MAX_ART_SIZE)
                }
            } else {
                @Suppress("DEPRECATION")
                MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
            }
            if (decoded.width > MAX_ART_SIZE || decoded.height > MAX_ART_SIZE) {
                Bitmap.createScaledBitmap(decoded, MAX_ART_SIZE, MAX_ART_SIZE, true)
            } else {
                decoded
            }
        } catch (e: Exception) {
            null
        }
    }

    private fun createHorizontalGradient(startColor: Int, endColor: Int): Bitmap {
        val width = 400
        val height = 100
        val bitmap = createBitmap(width, height)
        val canvas = Canvas(bitmap)
        val shader = LinearGradient(0f, 0f, width.toFloat(), 0f, intArrayOf(startColor, startColor, endColor), floatArrayOf(0f, 0.4f, 1f), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), Paint().apply { this.shader = shader })
        return bitmap
    }

    private fun createSquareGradient(startColor: Int, endColor: Int): Bitmap {
        val size = 250
        val bitmap = createBitmap(size, size)
        val canvas = Canvas(bitmap)
        val shader = LinearGradient(0f, 0f, 0f, size.toFloat(), intArrayOf(startColor, startColor, endColor), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
        val paint = Paint().apply { this.shader = shader }
        canvas.drawRect(0f, 0f, size.toFloat(), size.toFloat(), paint)
        return bitmap
    }

    private fun createGlassBorderBitmap(width: Int, height: Int, radius: Float, strokeWidth: Float): Bitmap {
        val bitmap = createBitmap(width, height)
        val canvas = Canvas(bitmap)
        val inset = strokeWidth / 2f
        val rect = RectF(inset, inset, width - inset, height - inset)
        val shader = LinearGradient(
            0f, 0f, width.toFloat(), height.toFloat(),
            intArrayOf(0xE6FFFFFF.toInt(), 0xCCFFFFFF.toInt(), 0x26FFFFFF, 0x0DFFFFFF, 0x26FFFFFF, 0xB3FFFFFF.toInt(), 0xCCFFFFFF.toInt()),
            floatArrayOf(0f, 0.08f, 0.29f, 0.5f, 0.71f, 0.92f, 1f),
            Shader.TileMode.CLAMP
        )
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            this.strokeWidth = strokeWidth
            this.shader = shader
        }
        canvas.drawRoundRect(rect, radius, radius, paint)
        return bitmap
    }
}
