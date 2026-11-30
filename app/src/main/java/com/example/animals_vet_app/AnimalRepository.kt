package com.example.animals_vet_app

import java.util.concurrent.atomic.AtomicLong

class AnimalRepository {
    private val animals = ArrayList<Animal>()
    private val lastId = AtomicLong(0L)
    var onChange: (() -> Unit)? = null

    fun findAll(): List<Animal> {
        return animals
    }

    fun create(animal: Animal) {
        animal.validate()
        animal.id = lastId.incrementAndGet()
        animals.add(animal)
        try {
            onChange?.invoke()
        } catch (error: Exception) {
            animals.remove(animal)
            throw error
        }
    }

    fun update(animal: Animal): Boolean {
        animal.validate()

        val foundAnimal = findOne(animal.id)
        return if (foundAnimal != null) {
            val previous = foundAnimal.copy()
            foundAnimal.name = animal.name
            foundAnimal.type = animal.type
            foundAnimal.features = animal.features
            foundAnimal.imageUri = animal.imageUri
            try {
                onChange?.invoke()
            } catch (error: Exception) {
                foundAnimal.name = previous.name
                foundAnimal.type = previous.type
                foundAnimal.features = previous.features
                foundAnimal.imageUri = previous.imageUri
                throw error
            }
            true
        } else {
            false
        }
    }

    fun delete(id: Long): Boolean {
        val foundAnimal = findOne(id)
        return if (foundAnimal != null) {
            val index = animals.indexOf(foundAnimal)
            animals.remove(foundAnimal)
            try {
                onChange?.invoke()
            } catch (error: Exception) {
                animals.add(index, foundAnimal)
                throw error
            }
            true
        } else {
            false
        }
    }

    fun indexOf(id: Long): Int = animals.indexOfFirst { it.id == id }

    fun restore(animal: Animal, index: Int) {
        val position = index.coerceIn(0, animals.size)
        animals.add(position, animal)
        try {
            onChange?.invoke()
        } catch (error: Exception) {
            animals.removeAt(position)
            throw error
        }
    }

    fun replaceAll(items: List<Animal>) {
        animals.clear()
        animals.addAll(items)
        lastId.set(items.maxOfOrNull { it.id } ?: 0L)
    }

    fun findOne(id: Long): Animal? {
        return animals.find { p -> p.id == id }
    }
}
