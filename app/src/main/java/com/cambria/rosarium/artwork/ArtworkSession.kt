package com.cambria.rosarium.artwork

import kotlin.random.Random

class ArtworkSession(
    private val artworkPaths: List<String>,
    private val random: Random,
    private val minimumIntervalMs: Long = 5 * 60 * 1000L,
    private val maximumIntervalMs: Long = 6 * 60 * 1000L
) {

    init {
        require(artworkPaths.isNotEmpty()) {
            "ArtworkSession requires at least one artwork"
        }

        require(minimumIntervalMs > 0L) {
            "minimumIntervalMs must be positive"
        }

        require(maximumIntervalMs >= minimumIntervalMs) {
            "maximumIntervalMs must be >= minimumIntervalMs"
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

            nextChangePositionMs += nextIntervalMs()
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