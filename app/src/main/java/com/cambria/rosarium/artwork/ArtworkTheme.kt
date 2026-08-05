package com.cambria.rosarium.artwork

data class ArtworkTheme(
    val id: String,
    val assetRoot: String
) {
    companion object {
        val Classic = ArtworkTheme(
            id = "classic",
            assetRoot = "artwork/classic"
        )
    }
}