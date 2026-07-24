package com.cambria.rosarium.repository

import com.cambria.rosarium.audio.AudioAssetResolver
import com.cambria.rosarium.core.AudioTrack
import com.cambria.rosarium.core.CrownSet
import com.cambria.rosarium.core.CrownType
import com.cambria.rosarium.core.RosaryPack

object RosaryRepository {

    private data class PackDefinition(
        val id: String,
        val name: String,
        val description: String
    )

    private val defaultPackDefinitions = listOf(
        PackDefinition(
            id = "comastri",
            name = "Cardinale Angelo Comastri",
            description = "Rosario del Cardinale Angelo Comastri"
        ),
        PackDefinition(
            id = "betania",
            name = "Comunità di Betania",
            description = "Rosario della Comunità di Betania"
        ),
        PackDefinition(
            id = "cenacolo",
            name = "Comunità Cenacolo",
            description = "Rosario della Comunità Cenacolo"
        ),
        PackDefinition(
            id = "oasi_pace",
            name = "Comunità Oasi della Pace",
            description = "Rosario della Comunità Oasi della Pace"
        )
    )

    fun defaultPacks(): List<RosaryPack> {
        return defaultPackDefinitions.map { definition ->
            createItalianTemplatePack(
                id = definition.id,
                name = definition.name,
                description = definition.description
            )
        }
    }

    fun createUserPack(name: String): RosaryPack {
        val trimmedName = name.trim()
        val safeName = trimmedName.ifBlank {
            "Nuovo Rosario"
        }

        return createItalianTemplatePack(
            id = "user_${System.currentTimeMillis()}",
            name = safeName,
            description = "Pack personalizzato"
        )
    }

    fun normalizePacks(
        packs: List<RosaryPack>
    ): List<RosaryPack> {
        return packs.map { pack ->
            pack.copy(
                crowns = pack.crowns.map { crown ->
                    crown.copy(
                        mysteries = emptyList(),
                        audioTrack = crown.audioTrack.copy(
                            id = stableAudioTrackId(
                                packId = pack.id,
                                type = crown.type
                            ),
                            title = displayTitle(crown.type),
                            assetPath = AudioAssetResolver.buildAssetPath(
                                packId = pack.id,
                                crownType = crown.type
                            )
                        )
                    )
                }
            )
        }
    }

    private fun createItalianTemplatePack(
        id: String,
        name: String,
        description: String
    ): RosaryPack {
        return RosaryPack(
            id = id,
            name = name,
            description = description,
            language = "it",
            crowns = listOf(
                createCrown(
                    packId = id,
                    type = CrownType.JOYFUL
                ),
                createCrown(
                    packId = id,
                    type = CrownType.SORROWFUL
                ),
                createCrown(
                    packId = id,
                    type = CrownType.GLORIOUS
                ),
                createCrown(
                    packId = id,
                    type = CrownType.LUMINOUS
                )
            )
        )
    }

    private fun createCrown(
        packId: String,
        type: CrownType
    ): CrownSet {
        val title = displayTitle(type)

        return CrownSet(
            type = type,
            title = title,
            mysteries = emptyList(),
            audioTrack = AudioTrack(
                id = stableAudioTrackId(
                    packId = packId,
                    type = type
                ),
                title = title,
                assetPath = AudioAssetResolver.buildAssetPath(
                    packId = packId,
                    crownType = type
                )
            )
        )
    }

    private fun displayTitle(
        type: CrownType
    ): String {
        return when (type) {
            CrownType.JOYFUL -> "Misteri Gaudiosi"
            CrownType.SORROWFUL -> "Misteri Dolorosi"
            CrownType.GLORIOUS -> "Misteri Gloriosi"
            CrownType.LUMINOUS -> "Misteri Luminosi"
        }
    }

    private fun stableAudioTrackId(
        packId: String,
        type: CrownType
    ): String {
        return "${packId}_${stableIdSuffix(type)}"
    }

    private fun stableIdSuffix(
        type: CrownType
    ): String {
        return when (type) {
            CrownType.JOYFUL -> "gioiosi"
            CrownType.SORROWFUL -> "dolorosi"
            CrownType.GLORIOUS -> "gloriosi"
            CrownType.LUMINOUS -> "luminosi"
        }
    }
}