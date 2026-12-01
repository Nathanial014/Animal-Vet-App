package com.example.animals_vet_app

import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AnimalListPresenterTest {
    @Test
    fun refreshBuildsFilterOptionsAndAppliesSelectedFilters() {
        val repository = AnimalRepository()
        val lion = animal("Lion", "Feline", "10-14 years", "Meat")
        repository.create(lion)
        repository.create(animal("Cat", "Feline", "2 years", "Meat"))
        repository.create(animal("Elephant", "Mammal", "60-70 years", "Plants"))
        val view = TestAnimalListView()
        val presenter = AnimalListPresenter(repository, view)

        presenter.refresh()
        presenter.updateFilters(
            query = "large",
            type = "Feline",
            diet = "Meat",
            lifespanFilter = LifespanFilter.MEDIUM
        )

        assertEquals(listOf("Feline", "Mammal"), view.types)
        assertEquals(listOf("Meat", "Plants"), view.diets)
        assertEquals(listOf(lion), view.displayedAnimals)
        assertFalse(view.isEmpty)
    }

    @Test
    fun deleteCanBeUndoneAtOriginalPosition() {
        val repository = AnimalRepository()
        val first = animal("First")
        val deleted = animal("Deleted")
        val last = animal("Last")
        repository.create(first)
        repository.create(deleted)
        repository.create(last)
        val view = TestAnimalListView()
        val presenter = AnimalListPresenter(repository, view)

        presenter.refresh()
        presenter.deleteAnimal(deleted)
        assertEquals(listOf(first, last), view.displayedAnimals)
        assertEquals("Deleted", view.deletedAnimalName)

        presenter.undoLastDelete()

        assertEquals(listOf(first, deleted, last), repository.findAll())
        assertEquals(listOf(first, deleted, last), view.displayedAnimals)
    }

    @Test
    fun failedDeleteReportsErrorAndLeavesDataUntouched() {
        val repository = AnimalRepository()
        val lion = animal("Lion")
        repository.create(lion)
        val view = TestAnimalListView()
        val presenter = AnimalListPresenter(repository, view)
        repository.onChange = { throw IOException("disk full") }

        presenter.deleteAnimal(lion)

        assertEquals(listOf(lion), repository.findAll())
        assertEquals(1, view.persistenceErrors)
        assertEquals(null, view.deletedAnimalName)
    }

    @Test
    fun failedUndoCanBeRetried() {
        val repository = AnimalRepository()
        val lion = animal("Lion")
        repository.create(lion)
        val view = TestAnimalListView()
        val presenter = AnimalListPresenter(repository, view)
        presenter.deleteAnimal(lion)
        repository.onChange = { throw IOException("disk full") }

        presenter.undoLastDelete()

        assertTrue(repository.findAll().isEmpty())
        assertEquals(1, view.persistenceErrors)

        repository.onChange = null
        presenter.undoLastDelete()

        assertEquals(listOf(lion), repository.findAll())
    }

    private fun animal(
        name: String,
        type: String = "Mammal",
        lifespan: String = "10 years",
        diet: String = "Plants"
    ) = Animal(
        name = name,
        type = type,
        features = Features(
            description = if (name == "Lion") "Large cat" else "$name description",
            lifespan = lifespan,
            dietPreferred = diet
        )
    )

    private class TestAnimalListView : AnimalListView {
        var types: List<String> = emptyList()
        var diets: List<String> = emptyList()
        var displayedAnimals: List<Animal> = emptyList()
        var isEmpty = true
        var deletedAnimalName: String? = null
        var persistenceErrors = 0

        override fun showFilterOptions(
            types: List<String>,
            diets: List<String>,
            selectedType: String?,
            selectedDiet: String?
        ) {
            this.types = types
            this.diets = diets
        }

        override fun showAnimals(animals: List<Animal>) {
            displayedAnimals = animals
        }

        override fun showEmptyState(isEmpty: Boolean) {
            this.isEmpty = isEmpty
        }

        override fun showDeleteUndo(animalName: String) {
            deletedAnimalName = animalName
        }

        override fun showPersistenceError() {
            persistenceErrors++
        }

        override fun openAnimalEditor(animalId: Long) = Unit
    }
}
