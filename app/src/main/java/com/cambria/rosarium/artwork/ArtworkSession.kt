package com.cambria.rosarium.artwork

import kotlin.random.Random

class ArtworkSession(
    private val artworkPaths: List<String>,
    private val random: Random,
    private val minimumIntervalMs: Long =
        if (DEBUG_ARTWORK_TIMING) {
            DEBUG_MINIMUM_INTERVAL_MS
        } else {
            RELEASE_MINIMUM_INTERVAL_MS
        },
    private val maximumIntervalMs: Long =
        if (DEBUG_ARTWORK_TIMING) {
            DEBUG_MAXIMUM_INTERVAL_MS
        } else {
            RELEASE_MAXIMUM_INTERVAL_MS
        }
) {

    companion object {
        private const val DEBUG_ARTWORK_TIMING = false

        private const val DEBUG_MINIMUM_INTERVAL_MS =
            20_000L

        private const val DEBUG_MAXIMUM_INTERVAL_MS =
            30_000L

        private const val RELEASE_MINIMUM_INTERVAL_MS =
            4 * 60 * 1000L

        private const val RELEASE_MAXIMUM_INTERVAL_MS =
            6 * 60 * 1000L
    }

    init {
        require(artworkPaths.isNotEmpty()) {
            "ArtworkSession requires at least one artwork"
        }

        require(minimumIntervalMs > 0L) {
            "minimumIntervalMs must be positive"
        }

        require(maximumIntervalMs >= minimumIntervalMs) {
            "maximumIntervalMs must be greater than or equal to minimumIntervalMs"
        }
    }

    private var currentIndex = 0

    private var nextChangePositionMs =
        nextIntervalMs()

    fun currentArtworkPath(): String {
        return artworkPaths[currentIndex]
    }

    fun advanceIfDue(
        playbackPositionMs: Long
    ): String? {
        if (artworkPaths.size <= 1) {
            return null
        }

        var changed = false

        while (playbackPositionMs >= nextChangePositionMs) {
            currentIndex =
                (currentIndex + 1) % artworkPaths.size

            nextChangePositionMs +=
                nextIntervalMs()

            changed = true
        }

        return if (changed) {
            currentArtworkPath()
        } else {
            null
        }
    }

    private fun nextIntervalMs(): Long {
        if (minimumIntervalMs == maximumIntervalMs) {
            return minimumIntervalMs
        }

        return random.nextLong(
            from = minimumIntervalMs,
            until = maximumIntervalMs + 1L
        )
    }
}