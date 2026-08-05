package com.cambria.rosarium.media

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.core.app.NotificationCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.CommandButton
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSession.MediaItemsWithStartPosition
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.cambria.rosarium.R
import com.cambria.rosarium.core.CrownType
import com.cambria.rosarium.data.AppStore
import com.cambria.rosarium.player.PlayerController
import com.cambria.rosarium.repository.RosaryRepository
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

class RosaryMediaLibraryService : MediaLibraryService() {

    companion object {
        const val ACTION_START =
            "com.cambria.rosarium.action.MEDIA_LIBRARY_START"

        const val ACTION_STOP =
            "com.cambria.rosarium.action.MEDIA_LIBRARY_STOP"

        private const val CUSTOM_ACTION_STOP =
            "com.cambria.rosarium.action.MEDIA_SESSION_STOP"

        private const val SESSION_ID =
            "rosarium_media_library_session"

        private const val ROOT_TITLE = "Rosarium"

        private const val CHANNEL_ID =
            "rosarium_media_playback"

        private const val CHANNEL_NAME =
            "Rosarium Playback"

        private const val NOTIFICATION_ID = 1001
        private const val REQUEST_CODE_STOP = 3001

        private const val DEFAULT_TITLE = "Rosario"
        private const val DEFAULT_SUBTITLE = "Riproduzione audio"
    }

    private val serviceScope =
        CoroutineScope(
            SupervisorJob() + Dispatchers.Main.immediate
        )

    private val stopSessionCommand =
        SessionCommand(
            CUSTOM_ACTION_STOP,
            Bundle.EMPTY
        )

    private val stopCommandButton =
        CommandButton.Builder()
            .setDisplayName("Stop")
            .setSessionCommand(stopSessionCommand)
            .setIconResId(R.drawable.ic_stop)
            .build()

    private val customLayout =
        ImmutableList.of(stopCommandButton)

    private var mediaLibrarySession: MediaLibrarySession? = null
    private var foregroundStarted = false

    private val callback =
        object : MediaLibrarySession.Callback {

            @OptIn(UnstableApi::class)
            override fun onConnect(
                session: MediaSession,
                controller: MediaSession.ControllerInfo
            ): MediaSession.ConnectionResult {
                val sessionCommands =
                    MediaSession.ConnectionResult
                        .DEFAULT_SESSION_AND_LIBRARY_COMMANDS
                        .buildUpon()
                        .add(stopSessionCommand)
                        .build()

                return MediaSession.ConnectionResult.accept(
                    sessionCommands,
                    MediaSession.ConnectionResult
                        .DEFAULT_PLAYER_COMMANDS
                )
            }

            override fun onCustomCommand(
                session: MediaSession,
                controller: MediaSession.ControllerInfo,
                customCommand: SessionCommand,
                args: Bundle
            ): ListenableFuture<SessionResult> {
                return if (
                    customCommand.customAction ==
                    CUSTOM_ACTION_STOP
                ) {
                    stopPlaybackFromController()

                    Futures.immediateFuture(
                        SessionResult(
                            SessionResult.RESULT_SUCCESS
                        )
                    )
                } else {
                    Futures.immediateFuture(
                        SessionResult(
                            SessionResult.RESULT_ERROR_NOT_SUPPORTED
                        )
                    )
                }
            }

            override fun onGetLibraryRoot(
                session: MediaLibrarySession,
                browser: MediaSession.ControllerInfo,
                params: LibraryParams?
            ): ListenableFuture<LibraryResult<MediaItem>> {
                val rootItem = buildRootItem()

                return Futures.immediateFuture(
                    LibraryResult.ofItem(rootItem, params)
                )
            }

            override fun onGetChildren(
                session: MediaLibrarySession,
                browser: MediaSession.ControllerInfo,
                parentId: String,
                page: Int,
                pageSize: Int,
                params: LibraryParams?
            ): ListenableFuture<
                LibraryResult<ImmutableList<MediaItem>>
                > {
                val items = buildChildren(parentId)

                val parentIsValid =
                    RosaryMediaIds.isRoot(parentId) ||
                        (
                            RosaryMediaIds.isPack(parentId) &&
                                RosaryPlaybackGateway
                                    .findPackByMediaId(parentId) != null
                            )

                return if (parentIsValid) {
                    Futures.immediateFuture(
                        LibraryResult.ofItemList(
                            ImmutableList.copyOf(items),
                            params
                        )
                    )
                } else {
                    Futures.immediateFuture(
                        LibraryResult.ofError(
                            LibraryResult.RESULT_ERROR_BAD_VALUE
                        )
                    )
                }
            }

            override fun onGetItem(
                session: MediaLibrarySession,
                browser: MediaSession.ControllerInfo,
                mediaId: String
            ): ListenableFuture<LibraryResult<MediaItem>> {
                val item = buildItem(mediaId)
                    ?: return Futures.immediateFuture(
                        LibraryResult.ofError(
                            LibraryResult.RESULT_ERROR_BAD_VALUE
                        )
                    )

                return Futures.immediateFuture(
                    LibraryResult.ofItem(item, null)
                )
            }

            override fun onAddMediaItems(
                mediaSession: MediaSession,
                controller: MediaSession.ControllerInfo,
                mediaItems: List<MediaItem>
            ): ListenableFuture<List<MediaItem>> {
                return Futures.immediateFuture(
                    resolveMediaItems(mediaItems)
                )
            }

            @OptIn(UnstableApi::class)
            override fun onSetMediaItems(
                mediaSession: MediaSession,
                browser: MediaSession.ControllerInfo,
                mediaItems: List<MediaItem>,
                startIndex: Int,
                startPositionMs: Long
            ): ListenableFuture<MediaItemsWithStartPosition> {
                if (mediaItems.isEmpty()) {
                    RosaryPlaybackGateway.clearCurrentMediaId()

                    return Futures.immediateFuture(
                        MediaItemsWithStartPosition(
                            emptyList(),
                            0,
                            startPositionMs
                        )
                    )
                }

                if (mediaItems.size == 1) {
                    val expanded =
                        expandSingleItemToPlaylist(
                            mediaItem = mediaItems.first(),
                            requestedStartIndex = startIndex,
                            startPositionMs = startPositionMs
                        )

                    if (expanded != null) {
                        rememberCurrentFromPlaylist(
                            playlist = expanded.mediaItems,
                            startIndex = expanded.startIndex
                        )

                        return Futures.immediateFuture(expanded)
                    }
                }

                val resolvedItems =
                    resolveMediaItems(mediaItems)

                val safeStartIndex =
                    safeStartIndex(
                        requestedIndex = startIndex,
                        size = resolvedItems.size
                    )

                rememberCurrentFromPlaylist(
                    playlist = resolvedItems,
                    startIndex = safeStartIndex
                )

                return Futures.immediateFuture(
                    MediaItemsWithStartPosition(
                        resolvedItems,
                        safeStartIndex,
                        startPositionMs
                    )
                )
            }
        }

    override fun onCreate() {
        super.onCreate()

        createNotificationChannel()

        PlayerController.initialize(applicationContext)
        loadPacksIntoGateway()

        mediaLibrarySession =
            MediaLibrarySession.Builder(
                this,
                PlayerController.requireExoPlayer(),
                callback
            )
                .setId(SESSION_ID)
                .setCustomLayout(customLayout)
                .build()

        observePlaybackState()
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int
    ): Int {
        when (intent?.action) {
            ACTION_START -> {
                ensureForeground()
            }

            ACTION_STOP -> {
                RosaryPlaybackGateway.stop()
                stopForegroundIfNeeded()
                stopSelf()
            }
        }

        return START_NOT_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        if (!PlayerController.currentIsPlaying()) {
            stopForegroundIfNeeded()
            stopSelf()
        }

        super.onTaskRemoved(rootIntent)
    }

    override fun onGetSession(
        controllerInfo: MediaSession.ControllerInfo
    ): MediaLibrarySession? {
        return mediaLibrarySession
    }

    override fun onDestroy() {
        serviceScope.cancel()

        mediaLibrarySession?.release()
        mediaLibrarySession = null

        RosaryPlaybackGateway.stop()
        stopForegroundIfNeeded()

        super.onDestroy()
    }

    private fun observePlaybackState() {
        serviceScope.launch {
            PlayerController.isPlaying.collectLatest { isPlaying ->
                if (isPlaying) {
                    ensureForeground()
                } else {
                    refreshNotificationIfForeground()
                }
            }
        }
    }

    private fun stopPlaybackFromController() {
        RosaryPlaybackGateway.stop()
        stopForegroundIfNeeded()
    }

    private fun ensureForeground() {
        startForeground(
            NOTIFICATION_ID,
            buildNotification()
        )

        foregroundStarted = true
    }

    private fun refreshNotificationIfForeground() {
        if (!foregroundStarted) return

        val manager =
            getSystemService(NotificationManager::class.java)

        manager.notify(
            NOTIFICATION_ID,
            buildNotification()
        )
    }

    private fun stopForegroundIfNeeded() {
        if (!foregroundStarted) return

        stopForeground(STOP_FOREGROUND_REMOVE)
        foregroundStarted = false
    }

    private fun buildNotification(): Notification {
        val stopIntent =
            Intent(
                this,
                RosaryMediaLibraryService::class.java
            ).apply {
                action = ACTION_STOP
            }

        val stopPendingIntent =
            PendingIntent.getService(
                this,
                REQUEST_CODE_STOP,
                stopIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or
                    pendingIntentImmutableFlag()
            )

        return NotificationCompat.Builder(
            this,
            CHANNEL_ID
        )
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(resolveNotificationTitle())
            .setContentText(resolveNotificationSubtitle())
            .setOngoing(
                PlayerController.currentIsPlaying()
            )
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
            .addAction(
                android.R.drawable.ic_media_pause,
                "Stop",
                stopPendingIntent
            )
            .build()
    }

    private fun resolveNotificationTitle(): String {
        return RosaryPlaybackGateway.currentTitle()
            ?: PlayerController.currentCrown()?.title
            ?: DEFAULT_TITLE
    }

    private fun resolveNotificationSubtitle(): String {
        return RosaryPlaybackGateway.currentSubtitle()
            ?: PlayerController
                .currentCrown()
                ?.audioTrack
                ?.title
            ?: DEFAULT_SUBTITLE
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return
        }

        val manager =
            getSystemService(NotificationManager::class.java)

        val channel =
            NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_LOW
            )

        manager.createNotificationChannel(channel)
    }

    private fun pendingIntentImmutableFlag(): Int {
        return if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.M
        ) {
            PendingIntent.FLAG_IMMUTABLE
        } else {
            0
        }
    }

    private fun loadPacksIntoGateway() {
        val storedPacks = runBlocking {
            AppStore(applicationContext).loadPacks()
        }

        val sourcePacks =
            if (storedPacks.isNotEmpty()) {
                storedPacks
            } else {
                RosaryRepository.defaultPacks()
            }

        val normalizedPacks =
            RosaryRepository.normalizePacks(sourcePacks)

        RosaryPlaybackGateway.setPacks(normalizedPacks)
    }

    private fun buildRootItem(): MediaItem {
        return MediaItem.Builder()
            .setMediaId(RosaryMediaIds.root())
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(ROOT_TITLE)
                    .setIsBrowsable(true)
                    .setIsPlayable(false)
                    .build()
            )
            .build()
    }

    private fun buildChildren(
        parentId: String
    ): List<MediaItem> {
        return when {
            RosaryMediaIds.isRoot(parentId) -> {
                RosaryPlaybackGateway
                    .childrenOf(parentId)
                    .mapNotNull { node ->
                        when (node) {
                            is RosaryMediaCatalog.Node.Pack ->
                                buildPackItem(node)

                            else -> null
                        }
                    }
            }

            RosaryMediaIds.isPack(parentId) -> {
                RosaryPlaybackGateway
                    .childrenOf(parentId)
                    .mapNotNull { node ->
                        when (node) {
                            is RosaryMediaCatalog.Node.Crown ->
                                buildCrownItem(node)

                            else -> null
                        }
                    }
            }

            else -> emptyList()
        }
    }

    private fun buildItem(
        mediaId: String
    ): MediaItem? {
        if (RosaryMediaIds.isRoot(mediaId)) {
            return buildRootItem()
        }

        RosaryPlaybackGateway
            .findPackByMediaId(mediaId)
            ?.let { pack ->
                return MediaItem.Builder()
                    .setMediaId(
                        RosaryMediaIds.pack(pack.id)
                    )
                    .setMediaMetadata(
                        MediaMetadata.Builder()
                            .setTitle(pack.name)
                            .setSubtitle(pack.description)
                            .setIsBrowsable(true)
                            .setIsPlayable(false)
                            .build()
                    )
                    .build()
            }

        RosaryPlaybackGateway
            .findCrownEntryByMediaId(mediaId)
            ?.let { entry ->
                return buildCrownItem(
                    RosaryMediaCatalog.Node.Crown(
                        mediaId = mediaId,
                        packId = entry.pack.id,
                        title = entry.crown.title,
                        subtitle = entry.pack.name,
                        crown = entry.crown
                    )
                )
            }

        return null
    }

    private fun buildPackItem(
        node: RosaryMediaCatalog.Node.Pack
    ): MediaItem {
        return MediaItem.Builder()
            .setMediaId(node.mediaId)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(node.title)
                    .setSubtitle(node.subtitle)
                    .setIsBrowsable(true)
                    .setIsPlayable(false)
                    .build()
            )
            .build()
    }

    private fun buildCrownItem(
        node: RosaryMediaCatalog.Node.Crown
    ): MediaItem {
        return MediaItem.Builder()
            .setMediaId(node.mediaId)
            .setUri(
                "asset:///${node.crown.audioTrack.assetPath}"
            )
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(node.title)
                    .setSubtitle(node.subtitle)
                    .setArtist(node.subtitle)
                    .setArtworkUri(
                        artworkUri(node.crown.type)
                    )
                    .setIsBrowsable(false)
                    .setIsPlayable(true)
                    .build()
            )
            .build()
    }

    private fun artworkUri(
        crownType: CrownType
    ): Uri {
        val resourceId =
            when (crownType) {
                CrownType.JOYFUL ->
                    R.drawable.rosarium_artwork_gaudiosi

                CrownType.LUMINOUS ->
                    R.drawable.rosarium_artwork_luminosi

                CrownType.SORROWFUL ->
                    R.drawable.rosarium_artwork_dolorosi

                CrownType.GLORIOUS ->
                    R.drawable.rosarium_artwork_gloriosi
            }

        return Uri.parse(
            "android.resource://$packageName/$resourceId"
        )
    }

    private fun resolveMediaItems(
        mediaItems: List<MediaItem>
    ): List<MediaItem> {
        return mediaItems.mapNotNull { mediaItem ->
            resolveMediaItem(mediaItem)
        }
    }

    private fun resolveMediaItem(
        mediaItem: MediaItem
    ): MediaItem? {
        if (mediaItem.mediaId.isBlank()) {
            return null
        }

        return buildItem(mediaItem.mediaId)
    }

    @OptIn(UnstableApi::class)
    private fun expandSingleItemToPlaylist(
        mediaItem: MediaItem,
        requestedStartIndex: Int,
        startPositionMs: Long
    ): MediaItemsWithStartPosition? {
        val mediaId = mediaItem.mediaId

        if (mediaId.isBlank()) {
            return null
        }

        if (RosaryMediaIds.isPack(mediaId)) {
            val playlist = buildChildren(mediaId)

            if (playlist.isEmpty()) {
                return null
            }

            return MediaItemsWithStartPosition(
                playlist,
                safeStartIndex(
                    requestedIndex = requestedStartIndex,
                    size = playlist.size
                ),
                startPositionMs
            )
        }

        if (RosaryMediaIds.isCrown(mediaId)) {
            val reference =
                RosaryMediaIds.parseCrown(mediaId)
                    ?: return null

            val parentPackId =
                RosaryMediaIds.pack(reference.packId)

            val playlist =
                buildChildren(parentPackId)

            if (playlist.isEmpty()) {
                return null
            }

            val index =
                playlist.indexOfFirst { item ->
                    item.mediaId == mediaId
                }

            if (index < 0) {
                return null
            }

            return MediaItemsWithStartPosition(
                playlist,
                index,
                startPositionMs
            )
        }

        return null
    }

    private fun rememberCurrentFromPlaylist(
        playlist: List<MediaItem>,
        startIndex: Int
    ) {
        if (playlist.isEmpty()) {
            RosaryPlaybackGateway.clearCurrentMediaId()
            return
        }

        val safeIndex =
            safeStartIndex(
                requestedIndex = startIndex,
                size = playlist.size
            )

        RosaryPlaybackGateway.rememberCurrentMediaId(
            playlist[safeIndex].mediaId
        )
    }

    private fun safeStartIndex(
        requestedIndex: Int,
        size: Int
    ): Int {
        if (size <= 0) {
            return 0
        }

        return requestedIndex.coerceIn(
            minimumValue = 0,
            maximumValue = size - 1
        )
    }
}