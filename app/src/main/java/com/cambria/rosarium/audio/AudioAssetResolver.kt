package com.cambria.rosarium.audio

import com.cambria.rosarium.core.CrownType

object AudioAssetResolver {

    private const val BASE_PATH = "audio"

    fun buildAssetPath(
        packId: String,
        crownType: CrownType
    ): String {
        require(packId.isNotBlank()) {
            "packId must not be blank"
        }

        return "$BASE_PATH/${buildFileName(packId, crownType)}"
    }

    fun buildFileName(
        packId: String,
        crownType: CrownType
    ): String {
        require(packId.isNotBlank()) {
            "packId must not be blank"
        }

        return "${packId}_${physicalFileSuffix(crownType)}.mp3"
    }

    private fun physicalFileSuffix(
        crownType: CrownType
    ): String {
        return when (crownType) {
            CrownType.JOYFUL -> "gaudiosi"
            CrownType.SORROWFUL -> "dolorosi"
            CrownType.GLORIOUS -> "gloriosi"
            CrownType.LUMINOUS -> "luminosi"
        }
    }
}