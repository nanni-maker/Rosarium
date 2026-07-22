package com.cambria.rosarium.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import com.cambria.rosarium.core.CrownSet
import com.cambria.rosarium.core.RosaryCalendar
import com.cambria.rosarium.core.RosaryPack
import com.cambria.rosarium.media.RosaryPlaybackGateway
import com.cambria.rosarium.repository.RosaryRepository
import java.time.LocalDate

class MainViewModel : ViewModel() {

    var packs by mutableStateOf(
        RosaryRepository.normalizePacks(
            RosaryRepository.defaultPacks()
        )
    )
        private set

    var activePack by mutableStateOf(packs.first())
        private set

    var currentCrown by mutableStateOf(
        RosaryCalendar.crownForDate(LocalDate.now())
    )
        private set

    init {
        syncGatewayPacks()
    }

    val currentCrownSet: CrownSet
        get() = activePack.crowns.first { crown ->
            crown.type == currentCrown
        }

    fun loadPersistedState(
        storedPacks: List<RosaryPack>,
        storedActivePackId: String?
    ) {
        if (storedPacks.isNotEmpty()) {
            packs = RosaryRepository.normalizePacks(storedPacks)
            activePack = packs.first()
        } else {
            packs = RosaryRepository.normalizePacks(
                RosaryRepository.defaultPacks()
            )
            activePack = packs.first()
        }

        if (!storedActivePackId.isNullOrBlank()) {
            selectPack(storedActivePackId)
        } else {
            activePack = packs.first()
        }

        syncGatewayPacks()
        syncCurrentCrownToToday()
    }

    fun syncCurrentCrownToToday() {
        currentCrown = RosaryCalendar.crownForDate(LocalDate.now())
    }

    fun nextCrown() {
        currentCrown = RosaryCalendar.next(currentCrown)
    }

    fun previousCrown() {
        currentCrown = RosaryCalendar.previous(currentCrown)
    }

    fun selectPack(packId: String) {
        val selected = packs.firstOrNull { pack ->
            pack.id == packId
        } ?: return

        activePack = selected
    }

    fun addPack(name: String): RosaryPack {
        val newPack = RosaryRepository.createUserPack(name)

        packs = RosaryRepository.normalizePacks(
            packs + newPack
        )

        activePack = packs.first { pack ->
            pack.id == newPack.id
        }

        syncGatewayPacks()
        return activePack
    }

    fun updatePackMetadata(
        packId: String,
        newName: String,
        newDescription: String
    ) {
        val cleanName = newName.trim()
        val cleanDescription = newDescription.trim()

        if (cleanName.isBlank()) return

        packs = packs.map { pack ->
            if (pack.id == packId) {
                pack.copy(
                    name = cleanName,
                    description = cleanDescription
                )
            } else {
                pack
            }
        }

        packs = RosaryRepository.normalizePacks(packs)

        activePack = packs.firstOrNull { pack ->
            pack.id == activePack.id
        } ?: packs.first()

        syncGatewayPacks()
    }

    fun canDeletePack(pack: RosaryPack): Boolean {
        return packs.size > 1
    }

    fun canEditPack(pack: RosaryPack): Boolean {
        return true
    }

    fun canMovePackUp(pack: RosaryPack): Boolean {
        val index = packs.indexOfFirst { item ->
            item.id == pack.id
        }

        return index > 0
    }

    fun canMovePackDown(pack: RosaryPack): Boolean {
        val index = packs.indexOfFirst { item ->
            item.id == pack.id
        }

        return index in 0 until packs.lastIndex
    }

    fun movePackUp(packId: String): Boolean {
        val index = packs.indexOfFirst { pack ->
            pack.id == packId
        }

        if (index <= 0) return false

        val mutablePacks = packs.toMutableList()
        val previousPack = mutablePacks[index - 1]

        mutablePacks[index - 1] = mutablePacks[index]
        mutablePacks[index] = previousPack

        packs = mutablePacks.toList()

        activePack = packs.firstOrNull { pack ->
            pack.id == activePack.id
        } ?: packs.first()

        syncGatewayPacks()
        return true
    }

    fun movePackDown(packId: String): Boolean {
        val index = packs.indexOfFirst { pack ->
            pack.id == packId
        }

        if (index < 0 || index >= packs.lastIndex) {
            return false
        }

        val mutablePacks = packs.toMutableList()
        val nextPack = mutablePacks[index + 1]

        mutablePacks[index + 1] = mutablePacks[index]
        mutablePacks[index] = nextPack

        packs = mutablePacks.toList()

        activePack = packs.firstOrNull { pack ->
            pack.id == activePack.id
        } ?: packs.first()

        syncGatewayPacks()
        return true
    }

    fun deletePack(packId: String): Boolean {
        if (packs.size <= 1) {
            return false
        }

        val updatedPacks = packs.filterNot { pack ->
            pack.id == packId
        }

        if (
            updatedPacks.isEmpty() ||
            updatedPacks.size == packs.size
        ) {
            return false
        }

        packs = updatedPacks

        activePack = if (activePack.id == packId) {
            packs.first()
        } else {
            packs.firstOrNull { pack ->
                pack.id == activePack.id
            } ?: packs.first()
        }

        syncGatewayPacks()
        return true
    }

    fun crownDisplayName(): String {
        return currentCrownSet.title
    }

    fun firstMysteryDisplayName(): String {
        return currentCrownSet.mysteries
            .firstOrNull()
            ?.title
            .orEmpty()
    }

    private fun syncGatewayPacks() {
        RosaryPlaybackGateway.setPacks(packs)
    }
}