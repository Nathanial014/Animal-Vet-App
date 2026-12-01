package com.example.animals_vet_app

interface AnimalListView {
    fun showFilterOptions(
        types: List<String>,
        diets: List<String>,
        selectedType: String?,
        selectedDiet: String?
    )

    fun showAnimals(animals: List<Animal>)
    fun showEmptyState(isEmpty: Boolean)
    fun showDeleteUndo(animalName: String)
    fun showPersistenceError()
    fun openAnimalEditor(animalId: Long)
}
