package com.example.animals_vet_app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class AnimalRepositoryTest {
    private fun animal(name: String, id: Long = 0) =
        Animal(name, "Mammal", Features(), id)

    @Test
    fun replacingDataPreservesIdsForNewAnimals() {
        val repository = AnimalRepository()
        repository.replaceAll(listOf(animal("Existing", 42)))
        val added = animal("New")
        repository.create(added)
        assertEquals(43L, added.id)
    }

    @Test
    fun failedPersistenceRollsBackMutations() {
        val repository = AnimalRepository()
        val original = animal("Original")
        repository.create(original)
        repository.onChange = { throw IOException("disk full") }
        fun fails(block: () -> Unit) {
            try {
                block()
                throw AssertionError("Expected IOException")
            } catch (_: IOException) {
            }
        }
        fails { repository.create(animal("New")) }
        fails { repository.update(animal("Changed", original.id)) }
        fails { repository.delete(original.id) }
        fails { repository.restore(animal("Restored", 10), 0) }
        assertEquals(listOf("Original"), repository.findAll().map { it.name })
    }

    @Test
    fun successfulMutationsNotifyPersistence() {
        val repository = AnimalRepository()
        var changes = 0
        repository.onChange = { changes++ }
        val item = animal("Original")
        repository.create(item)
        assertTrue(repository.update(animal("Updated", item.id)))
        assertFalse(repository.delete(999))
        assertTrue(repository.delete(item.id))
        repository.restore(item, 0)
        assertEquals(4, changes)
    }
}
