package com.example.animals_vet_app

import java.io.IOException

enum class LifespanFilter {
    ANY,
    SHORT,
    MEDIUM,
    LONG
}

class AnimalListPresenter(
    private val animals: AnimalRepository,
    private val view: AnimalListView
) {
    private var query = ""
    private var selectedType: String? = null
    private var selectedDiet: String? = null
    private var lifespanFilter = LifespanFilter.ANY
    private var pendingUndo: PendingUndo? = null

    fun refresh() {
        val allAnimals = animals.findAll()
        val types = allAnimals.map { it.type.trim() }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }
            .sortedBy { it.lowercase() }
        val diets = allAnimals.map { it.features.dietPreferred.trim() }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }
            .sortedBy { it.lowercase() }

        if (selectedType !in types) selectedType = null
        if (selectedDiet !in diets) selectedDiet = null

        view.showFilterOptions(types, diets, selectedType, selectedDiet)
        render(allAnimals)
    }

    fun updateFilters(
        query: String,
        type: String?,
        diet: String?,
        lifespanFilter: LifespanFilter
    ) {
        this.query = query.trim()
        selectedType = type
        selectedDiet = diet
        this.lifespanFilter = lifespanFilter
        render(animals.findAll())
    }

    fun editAnimal(animal: Animal) {
        view.openAnimalEditor(animal.id)
    }

    fun deleteAnimal(animal: Animal) {
        val index = animals.indexOf(animal.id)
        if (index < 0) return

        try {
            if (animals.delete(animal.id)) {
                pendingUndo = PendingUndo(animal, index)
                refresh()
                view.showDeleteUndo(animal.name)
            }
        } catch (_: IOException) {
            view.showPersistenceError()
        }
    }

    fun undoLastDelete() {
        val deletion = pendingUndo ?: return
        try {
            animals.restore(deletion.animal, deletion.index)
            pendingUndo = null
            refresh()
        } catch (_: IOException) {
            view.showPersistenceError()
        }
    }

    private fun render(allAnimals: List<Animal>) {
        val filteredAnimals = allAnimals.filter { animal ->
            (query.isEmpty() ||
                animal.name.contains(query, ignoreCase = true) ||
                animal.type.contains(query, ignoreCase = true) ||
                animal.features.description.contains(query, ignoreCase = true)) &&
                (selectedType == null ||
                    animal.type.trim().equals(selectedType, ignoreCase = true)) &&
                (selectedDiet == null ||
                    animal.features.dietPreferred.trim().equals(selectedDiet, ignoreCase = true)) &&
                matchesLifespan(animal.features.lifespan, lifespanFilter)
        }

        view.showAnimals(filteredAnimals)
        view.showEmptyState(filteredAnimals.isEmpty())
    }

    private fun matchesLifespan(text: String, filter: LifespanFilter): Boolean {
        if (filter == LifespanFilter.ANY) return true
        val years = Regex("\\d+(\\.\\d+)?").find(text)?.value?.toDoubleOrNull()
            ?: return false
        return when (filter) {
            LifespanFilter.ANY -> true
            LifespanFilter.SHORT -> years < 5
            LifespanFilter.MEDIUM -> years in 5.0..15.0
            LifespanFilter.LONG -> years > 15
        }
    }

    private data class PendingUndo(val animal: Animal, val index: Int)
}
