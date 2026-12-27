package com.thingsplayer.app.ui.service

import android.app.PendingIntent
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.thingsplayer.app.MainActivity
import com.thingsplayer.app.R
import com.thingsplayer.app.data.model.Song
import com.thingsplayer.app.ui.player.manager.EqManager
import com.thingsplayer.app.ui.utils.AudioSessionHolder
import com.thingsplayer.app.ui.utils.PlaybackSessionStore
import com.thingsplayer.app.ui.widget.PrismWidgetManager

class PlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    private lateinit var player: ExoPlayer
    private lateinit var sessionStore: PlaybackSessionStore
    private var currentQueue: List<Song> = emptyList()
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        sessionStore = PlaybackSessionStore(this)

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val renderersFactory = DefaultRenderersFactory(this)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER)

        val loadControl = androidx.media3.exoplayer.DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                50000,
                180000,
                2500,
                5000
            )
            .setTargetBufferBytes(50 * 1024 * 1024)
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        player = ExoPlayer.Builder(this, renderersFactory)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .setLoadControl(loadControl)
            .build()

        val offloadParams = player.trackSelectionParameters
            .buildUpon()
            .setAudioOffloadPreferences(
                androidx.media3.common.TrackSelectionParameters.AudioOffloadPreferences.Builder()
                    .setAudioOffloadMode(androidx.media3.common.TrackSelectionParameters.AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_ENABLED)
                    .build()
            )
            .build()
        player.trackSelectionParameters = offloadParams

        AudioSessionHolder.updateSessionId(player.audioSessionId)
        EqManager.setupEqualizer(applicationContext, player.audioSessionId)

        player.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                AudioSessionHolder.updateSessionId(audioSessionId)
                EqManager.release()
                EqManager.setupEqualizer(applicationContext, audioSessionId)
            }

            override fun onPlayerError(error: PlaybackException) {
                android.util.Log.e("PlaybackService", "Error: ${error.message}")
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                if (player.duration != C.TIME_UNSET) saveCurrentState()
                updateWidgetUI()
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (!isPlaying) saveCurrentState()
                updateWidgetUI()
            }

            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY) {
                    saveCurrentState()
                    updateWidgetUI()
                }
            }

            override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) {
                if (reason == Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED) {
                    saveCurrentState()
                    updateWidgetUI()
                }
            }
        })

        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("OPEN_FULL_PLAYER", true)
        }

        val pendingIntent = PendingIntent.getActivity(
            this, 0, openIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        mediaSession = MediaSession.Builder(this, player)
            .setSessionActivity(pendingIntent)
            .build()

        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(this)
                .build()
                .apply {
                    setSmallIcon(R.mipmap.ic_launcher)
                }
        )

        restoreSession()
        updateWidgetUI()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            "com.thingsplayer.app.ACTION_PLAY_PAUSE" -> {
                if (player.playbackState == Player.STATE_IDLE && player.mediaItemCount > 0) player.prepare()
                if (player.isPlaying) player.pause() else player.play()
            }
            "com.thingsplayer.app.ACTION_NEXT" -> if (player.hasNextMediaItem()) player.seekToNext()
            "com.thingsplayer.app.ACTION_PREV" -> if (player.hasPreviousMediaItem()) player.seekToPrevious()
        }
        return super.onStartCommand(intent, flags, startId)
    }

    private fun restoreSession() {
        serviceScope.launch(Dispatchers.IO) {
            val lastState = sessionStore.getLastPlaybackState()
            val lastSong = sessionStore.getLastSong()

            withContext(Dispatchers.Main) {
                if (lastState.queue.isNotEmpty()) {
                    currentQueue = lastState.queue
                    val mediaItems = currentQueue.map { song ->
                        val artUri = if (!song.songArtUri.isNullOrEmpty()) song.songArtUri.toUri() else null

                        MediaItem.Builder()
                            .setUri(song.path.toUri())
                            .setMediaId(song.id.toString())
                            .setMediaMetadata(
                                MediaMetadata.Builder()
                                    .setTitle(song.title)
                                    .setArtist(song.artist)
                                    .setAlbumTitle(song.albumName)
                                    .setArtworkUri(artUri)
                                    .build()
                            )
                            .build()
                    }

                    var startIndex = lastState.currentIndex
                    var startPos = lastState.positionMs

                    if (startIndex < 0 || startIndex >= mediaItems.size) {
                        startIndex = 0
                    }

                    if (startPos < 0) {
                        startPos = 0
                    }

                    player.setMediaItems(mediaItems, startIndex, startPos)
                    player.prepare()
                } else if (lastSong != null) {
                    currentQueue = listOf(lastSong)
                    val artUri = if (!lastSong.songArtUri.isNullOrEmpty()) lastSong.songArtUri.toUri() else null

                    val mediaItem = MediaItem.Builder()
                        .setUri((lastSong.path ?: "").toUri())
                        .setMediaId(lastSong.id.toString())
                        .setMediaMetadata(
                            MediaMetadata.Builder()
                                .setTitle(lastSong.title)
                                .setArtist(lastSong.artist)
                                .setAlbumTitle(lastSong.albumName)
                                .setArtworkUri(artUri)
                                .build()
                        )
                        .build()
                    player.setMediaItem(mediaItem)

                    val lastPos = lastState.positionMs
                    if (lastPos > 0) player.seekTo(lastPos)
                }
            }
        }
    }

    private fun saveCurrentState() {
        val mediaItem = player.currentMediaItem ?: return
        val metadata = mediaItem.mediaMetadata
        val playerDuration = player.duration
        val currentPosition = player.currentPosition
        val currentMediaItemIndex = player.currentMediaItemIndex
        val shuffleModeEnabled = player.shuffleModeEnabled
        val repeatMode = player.repeatMode

        val existingById = currentQueue.associateBy { it.id }
        val freshQueue = ArrayList<Song>()
        for (i in 0 until player.mediaItemCount) {
            val item = player.getMediaItemAt(i)
            val meta = item.mediaMetadata

            var safeId = item.mediaId.toLongOrNull() ?: -1L
            if (safeId == -1L) {
                safeId = item.localConfiguration?.uri.toString().hashCode().toLong()
            }
            val existing = existingById[safeId]
            val itemDuration = if (i == currentMediaItemIndex && playerDuration != C.TIME_UNSET && playerDuration > 0) {
                playerDuration
            } else {
                existing?.duration ?: 0L
            }

            freshQueue.add(Song(
                id = safeId,
                title = meta.title?.toString() ?: existing?.title ?: "",
                artist = meta.artist?.toString() ?: existing?.artist ?: "",
                path = item.localConfiguration?.uri?.toString() ?: existing?.path ?: "",
                songArtUri = meta.artworkUri?.toString() ?: existing?.songArtUri ?: "",
                duration = itemDuration,
                albumName = meta.albumTitle?.toString() ?: existing?.albumName ?: "",
                albumId = existing?.albumId ?: 0L,
                folderName = existing?.folderName ?: "",
                dateAdded = existing?.dateAdded ?: 0L,
                year = existing?.year ?: 0,
                trackNumber = existing?.trackNumber ?: 0,
                dateModified = existing?.dateModified ?: 0L,
                genre = existing?.genre ?: ""
            ))
        }

        serviceScope.launch(Dispatchers.IO) {
            val validDuration = if (playerDuration != C.TIME_UNSET && playerDuration > 0) {
                playerDuration
            } else {
                sessionStore.getLastSong()?.duration ?: 0L
            }

            val currentSong = Song(
                id = mediaItem.mediaId.toLongOrNull() ?: -1L,
                title = metadata.title?.toString() ?: "",
                artist = metadata.artist?.toString() ?: "",
                path = mediaItem.localConfiguration?.uri?.toString() ?: "",
                songArtUri = metadata.artworkUri?.toString() ?: "",
                duration = validDuration,
                albumName = metadata.albumTitle?.toString() ?: "",
                albumId = 0, folderName = "", dateAdded = 0,
                year = 0, trackNumber = 0, dateModified = 0, genre = ""
            )

            sessionStore.saveCurrentSong(currentSong, 0, 0)
            sessionStore.savePosition(currentPosition)
            sessionStore.saveQueueState(freshQueue, currentMediaItemIndex, shuffleModeEnabled, repeatMode)
            currentQueue = freshQueue
        }
    }

    private var widgetUpdateJob: kotlinx.coroutines.Job? = null

    private fun updateWidgetUI() {
        val mediaItem = player.currentMediaItem
        val metadata = mediaItem?.mediaMetadata
        val title = metadata?.title?.toString() ?: ""
        val artist = metadata?.artist?.toString() ?: ""
        val isPlaying = player.isPlaying
        val artworkData = metadata?.artworkData
        val artworkUri = metadata?.artworkUri
        val fileUri = mediaItem?.localConfiguration?.uri

        widgetUpdateJob?.cancel()
        widgetUpdateJob = serviceScope.launch {
            val bitmap = withContext(Dispatchers.IO) {
                var loadedBitmap: Bitmap? = if (artworkData != null) {
                    BitmapFactory.decodeByteArray(artworkData, 0, artworkData.size)
                } else if (artworkUri != null) {
                    try {
                        contentResolver.openInputStream(artworkUri)?.use {
                            BitmapFactory.decodeStream(it)
                        }
                    } catch (e: Exception) { null }
                } else null

                if (loadedBitmap == null) {
                    if (fileUri != null) {
                        val mmr = android.media.MediaMetadataRetriever()
                        try {
                            mmr.setDataSource(applicationContext, fileUri)
                            val embeddedArt = mmr.embeddedPicture
                            if (embeddedArt != null) {
                                loadedBitmap = BitmapFactory.decodeByteArray(embeddedArt, 0, embeddedArt.size)
                            }
                        } catch (e: Exception) {
                            // ignore
                        } finally {
                            try { mmr.release() } catch (e: Exception) {}
                        }
                    }
                }

                if (loadedBitmap == null) {
                    val drawable = androidx.core.content.ContextCompat.getDrawable(applicationContext, R.mipmap.ic_launcher)
                    if (drawable != null) {
                        loadedBitmap = drawableToBitmap(drawable)
                    }
                }

                val finalBitmap = loadedBitmap
                val scaled = if (finalBitmap != null && (finalBitmap.width > 256 || finalBitmap.height > 256)) {
                    Bitmap.createScaledBitmap(finalBitmap, 256, 256, true)
                } else {
                    finalBitmap
                }
                PrismWidgetManager.updateAll(applicationContext, title, artist, isPlaying, scaled)
            }
        }
    }

    private fun drawableToBitmap(drawable: android.graphics.drawable.Drawable): Bitmap {
        if (drawable is android.graphics.drawable.BitmapDrawable && drawable.bitmap != null) {
            return drawable.bitmap
        }
        val width = if (drawable.intrinsicWidth > 0) drawable.intrinsicWidth else 256
        val height = if (drawable.intrinsicHeight > 0) drawable.intrinsicHeight else 256
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bitmap)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        return bitmap
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        mediaSession?.player?.let {
            it.pause()
            it.stop()
        }
        stopSelf()
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        serviceScope.cancel()
        mediaSession?.run {
            player.release()
            release()
            mediaSession = null
        }
        EqManager.release()
        super.onDestroy()
    }
}