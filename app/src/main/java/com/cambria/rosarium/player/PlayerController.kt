package com.cambria.rosarium.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.cambria.rosarium.artwork.ArtworkCatalog
import com.cambria.rosarium.artwork.ArtworkSession
import com.cambria.rosarium.core.CrownSet
import com.cambria.rosarium.media.RosaryPlaybackGateway
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

object PlayerController {

    private const val ARTWORK_POLL_INTERVAL_MS = 1_000L

    private var player: RosaryAudioPlayer? = null
    private var initialized = false
    private var currentCrown: CrownSet? = null

    private var controllerScope: CoroutineScope? = null
    private var artworkMonitorJob: Job? = null
    private var artworkCatalog: ArtworkCatalog? = null
    private var artworkSession: ArtworkSession? = null
    private var artworkMediaId: String? = null
    private var appliedArtworkPath: String? = null

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying

    @OptIn(UnstableApi::class)
    fun initialize(context: Context) {
        if (initialized) return

        val appContext = context.applicationContext
        artworkCatalog = ArtworkCatalog(appContext)

        controllerScope = CoroutineScope(
            SupervisorJob() + Dispatchers.Main.immediate
        )

        player = RosaryAudioPlayer(appContext).also { rosaryPlayer ->

            rosaryPlayer.exoPlayer()
                .setPauseAtEndOfMediaItems(true)

            rosaryPlayer.setOnPlaybackChangedListener { playing ->
                _isPlaying.value = playing
            }

            rosaryPlayer.exoPlayer().addListener(
                object : Player.Listener {
                    override fun onIsPlayingChanged(isPlaying: Boolean) {
                        _isPlaying.value = isPlaying
                    }

                    override fun onMediaItemTransition(
                        mediaItem: MediaItem?,
                        reason: Int
                    ) {
                        syncCurrentFromPlayerMediaItem(mediaItem)
                        ensureArtworkSessionForCurrentItem(mediaItem)
                    }

                    override fun onPlaybackStateChanged(playbackState: Int) {
                        if (playbackState == Player.STATE_ENDED) {
                            _isPlaying.value = false
                            resetArtworkSession()
                        }
                    }
                }
            )
        }

        startArtworkMonitor()
        initialized = true
    }

    fun playOrPause(crown: CrownSet) {
        checkNotNull(player) { "PlayerController not initialized" }

        val requestedMediaId = crown.audioTrack.id
        currentCrown = crown

        if (artworkSession == null || artworkMediaId != requestedMediaId) {
            startArtworkSession(crown, requestedMediaId)
        }

        player!!.playOrPause(crown)
    }

    fun toggleCurrent() {
        val crown = currentCrown ?: return
        playOrPause(crown)
    }

    fun skipToNext() {
        val exoPlayer = requireExoPlayer()
        if (!exoPlayer.hasNextMediaItem()) return

        exoPlayer.seekToNextMediaItem()
        if (!exoPlayer.isPlaying) exoPlayer.play()
    }

    fun skipToPrevious() {
        val exoPlayer = requireExoPlayer()
        if (!exoPlayer.hasPreviousMediaItem()) return

        exoPlayer.seekToPreviousMediaItem()
        if (!exoPlayer.isPlaying) exoPlayer.play()
    }

    fun hasNext(): Boolean = requireExoPlayer().hasNextMediaItem()

    fun hasPrevious(): Boolean = requireExoPlayer().hasPreviousMediaItem()

    fun stop() {
        player?.stop()
        _isPlaying.value = false
        currentCrown = null
        resetArtworkSession()
        RosaryPlaybackGateway.clearCurrentMediaId()
    }

    fun pause() {
        player?.pause()
        _isPlaying.value = false
    }

    fun currentCrown(): CrownSet? = currentCrown

    fun currentIsPlaying(): Boolean = player?.isPlaying() ?: false

    fun requireExoPlayer(): ExoPlayer {
        checkNotNull(player) { "PlayerController not initialized" }
        return player!!.exoPlayer()
    }

    fun release() {
        artworkMonitorJob?.cancel()
        artworkMonitorJob = null

        controllerScope?.cancel()
        controllerScope = null

        player?.release()
        player = null
        artworkCatalog = null
        currentCrown = null
        _isPlaying.value = false

        resetArtworkSession()
        RosaryPlaybackGateway.clearCurrentMediaId()
        initialized = false
    }

    private fun startArtworkMonitor() {
        artworkMonitorJob?.cancel()

        artworkMonitorJob = controllerScope?.launch {
            while (isActive) {
                delay(ARTWORK_POLL_INTERVAL_MS)

                val exoPlayer = player?.exoPlayer() ?: continue
                if (!exoPlayer.isPlaying) continue

                val nextPath = artworkSession
                    ?.advanceIfDue(exoPlayer.currentPosition)
                    ?: continue

                applyArtwork(nextPath)
            }
        }
    }

    private fun syncCurrentFromPlayerMediaItem(mediaItem: MediaItem?) {
        val mediaId = mediaItem?.mediaId.orEmpty()
        if (mediaId.isBlank()) return

        val crownFromGateway =
            RosaryPlaybackGateway.findCrownByMediaId(mediaId)

        if (crownFromGateway != null) {
            currentCrown = crownFromGateway
            RosaryPlaybackGateway.rememberCurrentMediaId(mediaId)
        }
    }

    private fun ensureArtworkSessionForCurrentItem(mediaItem: MediaItem?) {
        val mediaId = mediaItem?.mediaId.orEmpty()
        if (mediaId.isBlank()) return

        if (artworkSession != null && artworkMediaId == mediaId) {
            return
        }

        val crown =
            RosaryPlaybackGateway.findCrownByMediaId(mediaId)
                ?: currentCrown
                ?: return

        startArtworkSession(crown, mediaId)
    }

    private fun startArtworkSession(
        crown: CrownSet,
        mediaId: String
    ) {
        artworkSession = artworkCatalog?.createSession(crown.type)
        artworkMediaId = mediaId
        appliedArtworkPath = null

        artworkSession
            ?.currentArtworkPath()
            ?.let(::applyArtwork)
    }

    private fun resetArtworkSession() {
        artworkSession = null
        artworkMediaId = null
        appliedArtworkPath = null
    }

    private fun applyArtwork(assetPath: String) {
        if (assetPath == appliedArtworkPath) return

        val artworkData =
            artworkCatalog?.loadArtworkData(assetPath)
                ?: return

        val exoPlayer = player?.exoPlayer() ?: return
        val currentIndex = exoPlayer.currentMediaItemIndex

        if (currentIndex < 0 || currentIndex >= exoPlayer.mediaItemCount) {
            return
        }

        val currentItem = exoPlayer.getMediaItemAt(currentIndex)

        val updatedMetadata = currentItem.mediaMetadata
            .buildUpon()
            .setArtworkUri(null)
            .setArtworkData(
                artworkData,
                MediaMetadata.PICTURE_TYPE_FRONT_COVER
            )
            .build()

        val updatedItem = currentItem
            .buildUpon()
            .setMediaMetadata(updatedMetadata)
            .build()

        exoPlayer.replaceMediaItem(currentIndex, updatedItem)
        appliedArtworkPath = assetPath
    }
}