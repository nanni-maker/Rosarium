package com.cambria.rosarium.repository

import com.cambria.rosarium.core.AudioTrack
import com.cambria.rosarium.core.CrownSet
import com.cambria.rosarium.core.CrownType
import com.cambria.rosarium.core.Mystery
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
        val safeName = trimmedName.ifBlank { "Nuovo Rosario" }

        return createItalianTemplatePack(
            id = "user_${System.currentTimeMillis()}",
            name = safeName,
            description = "Pack personalizzato"
        )
    }

    /**
     * Riallinea i percorsi audio dei pack già salvati.
     *
     * Gli ID delle tracce restano invariati per non rompere:
     * - stato persistito;
     * - Media3;
     * - Android Auto;
     * - riferimenti interni già esistenti.
     */
    fun normalizePacks(packs: List<RosaryPack>): List<RosaryPack> {
        return packs.map { pack ->
            pack.copy(
                crowns = pack.crowns.map { crown ->
                    crown.copy(
                        audioTrack = crown.audioTrack.copy(
                            id = stableAudioTrackId(
                                packId = pack.id,
                                type = crown.type
                            ),
                            assetPath = audioAssetPath(
                                packId = pack.id,
                                type = crown.type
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
                    type = CrownType.JOYFUL,
                    title = "Misteri Gaudiosi",
                    mysteries = listOf(
                        mystery(1, "L'Annunciazione dell'Angelo a Maria"),
                        mystery(2, "La Visitazione di Maria a Santa Elisabetta"),
                        mystery(3, "La Nascita di Gesù a Betlemme"),
                        mystery(4, "La Presentazione di Gesù al Tempio"),
                        mystery(5, "Il Ritrovamento di Gesù nel Tempio")
                    )
                ),
                createCrown(
                    packId = id,
                    type = CrownType.SORROWFUL,
                    title = "Misteri Dolorosi",
                    mysteries = listOf(
                        mystery(1, "L'Agonia di Gesù nell'Orto"),
                        mystery(2, "La Flagellazione di Gesù"),
                        mystery(3, "L'Incoronazione di spine"),
                        mystery(4, "Gesù sale al Calvario portando la Croce"),
                        mystery(5, "La Crocifissione e Morte di Gesù")
                    )
                ),
                createCrown(
                    packId = id,
                    type = CrownType.GLORIOUS,
                    title = "Misteri Gloriosi",
                    mysteries = listOf(
                        mystery(1, "La Risurrezione di Gesù"),
                        mystery(2, "L'Ascensione di Gesù al Cielo"),
                        mystery(3, "La Discesa dello Spirito Santo"),
                        mystery(4, "L'Assunzione di Maria al Cielo"),
                        mystery(
                            5,
                            "L'Incoronazione di Maria Regina del Cielo e della Terra"
                        )
                    )
                ),
                createCrown(
                    packId = id,
                    type = CrownType.LUMINOUS,
                    title = "Misteri Luminosi",
                    mysteries = listOf(
                        mystery(1, "Il Battesimo di Gesù nel Giordano"),
                        mystery(2, "Le Nozze di Cana"),
                        mystery(3, "L'Annuncio del Regno di Dio"),
                        mystery(4, "La Trasfigurazione di Gesù"),
                        mystery(5, "L'Istituzione dell'Eucaristia")
                    )
                )
            )
        )
    }

    private fun createCrown(
        packId: String,
        type: CrownType,
        title: String,
        mysteries: List<Mystery>
    ): CrownSet {
        return CrownSet(
            type = type,
            title = title,
            mysteries = mysteries,
            audioTrack = AudioTrack(
                id = stableAudioTrackId(
                    packId = packId,
                    type = type
                ),
                title = title,
                assetPath = audioAssetPath(
                    packId = packId,
                    type = type
                )
            )
        )
    }

    private fun mystery(number: Int, title: String): Mystery {
        return Mystery(
            number = number,
            title = title
        )
    }

    /**
     * Identificatore stabile interno.
     *
     * JOYFUL continua intenzionalmente a usare "gioiosi" per non cambiare
     * gli ID Media3 già utilizzati dall'app.
     */
    private fun stableAudioTrackId(
        packId: String,
        type: CrownType
    ): String {
        return "${packId}_${stableIdSuffix(type)}"
    }

    private fun stableIdSuffix(type: CrownType): String {
        return when (type) {
            CrownType.JOYFUL -> "gioiosi"
            CrownType.SORROWFUL -> "dolorosi"
            CrownType.GLORIOUS -> "gloriosi"
            CrownType.LUMINOUS -> "luminosi"
        }
    }

    /**
     * Percorso fisico dell'asset.
     *
     * Il nome del file è separato dall'ID interno.
     */
    private fun audioAssetPath(
        packId: String,
        type: CrownType
    ): String {
        return "audio/${audioFileName(packId, type)}"
    }

    private fun audioFileName(
        packId: String,
        type: CrownType
    ): String {
        return "${packId}_${physicalFileSuffix(type)}.mp3"
    }

    private fun physicalFileSuffix(type: CrownType): String {
        return when (type) {
            CrownType.JOYFUL -> "gaudiosi"
            CrownType.SORROWFUL -> "dolorosi"
            CrownType.GLORIOUS -> "gloriosi"
            CrownType.LUMINOUS -> "luminosi"
        }
    }
}