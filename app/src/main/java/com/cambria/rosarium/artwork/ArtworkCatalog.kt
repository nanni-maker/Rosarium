package com.cambria.rosarium.artwork

import android.content.Context
import com.cambria.rosarium.core.CrownType
import kotlin.random.Random

class ArtworkCatalog(
    context: Context,
    private val theme: ArtworkTheme = ArtworkTheme.Classic
) {
    private val assetManager = context.applicationContext.assets

    fun createSession(
        crownType: CrownType,
        random: Random = Random.Default
    ): ArtworkSession? {
        val paths = artworkPaths(crownType)
        if (paths.isEmpty()) return null

        return ArtworkSession(
            artworkPaths = fisherYates(paths, random),
            random = random
        )
    }

    fun loadArtworkData(assetPath: String): ByteArray? {
        return runCatching {
            assetManager.open(assetPath).use { it.readBytes() }
        }.getOrNull()
    }

    private fun artworkPaths(crownType: CrownType): List<String> {
        val directory = "${theme.assetRoot}/${folderName(crownType)}"

        return assetManager.list(directory)
            .orEmpty()
            .asSequence()
            .filter {
                it.endsWith(".webp", true) ||
                    it.endsWith(".png", true) ||
                    it.endsWith(".jpg", true) ||
                    it.endsWith(".jpeg", true)
            }
            .sorted()
            .map { "$directory/$it" }
            .toList()
    }

    private fun folderName(crownType: CrownType): String {
        return when (crownType) {
            CrownType.JOYFUL -> "gaudiosi"
            CrownType.LUMINOUS -> "luminosi"
            CrownType.SORROWFUL -> "dolorosi"
            CrownType.GLORIOUS -> "gloriosi"
        }
    }

    private fun <T> fisherYates(
        source: List<T>,
        random: Random
    ): List<T> {
        val shuffled = source.toMutableList()

        for (index in shuffled.lastIndex downTo 1) {
            val target = random.nextInt(index + 1)
            val temporary = shuffled[index]
            shuffled[index] = shuffled[target]
            shuffled[target] = temporary
        }

        return shuffled
    }
}