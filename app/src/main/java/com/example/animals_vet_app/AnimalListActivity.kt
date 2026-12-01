package com.example.animals_vet_app

import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.Spinner
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.snackbar.Snackbar

class AnimalListActivity : AppCompatActivity(), AnimalListView {
    private lateinit var presenter: AnimalListPresenter
    private lateinit var recyclerView: RecyclerView
    private lateinit var adapter: AnimalAdapter
    private lateinit var searchInput: EditText
    private lateinit var typeFilter: Spinner
    private lateinit var lifespanFilter: Spinner
    private lateinit var dietFilter: Spinner
    private lateinit var emptyText: View

    private var typeOptions: List<String> = emptyList()
    private var dietOptions: List<String> = emptyList()
    private var filterOptionsReady = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!AccountData.requireSession(this)) return

        setContentView(R.layout.activity_animal_list)
        findViewById<View>(R.id.root).applySystemBarsPadding()

        recyclerView = findViewById(R.id.animalRecyclerView)
        searchInput = findViewById(R.id.searchInput)
        typeFilter = findViewById(R.id.typeFilter)
        lifespanFilter = findViewById(R.id.lifespanFilter)
        dietFilter = findViewById(R.id.dietFilter)
        emptyText = findViewById(R.id.emptyText)

        presenter = AnimalListPresenter(AppData.animals, this)

        adapter = AnimalAdapter(
            animals = emptyList(),
            onEdit = presenter::editAnimal,
            onDelete = presenter::deleteAnimal
        )
        recyclerView.layoutManager = LinearLayoutManager(this)
        recyclerView.adapter = adapter

        lifespanFilter.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            listOf(
                getString(R.string.filter_any_lifespan),
                getString(R.string.filter_short_lifespan),
                getString(R.string.filter_medium_lifespan),
                getString(R.string.filter_long_lifespan)
            )
        )

        val filterListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                updatePresenterFilters()
            }

            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }
        typeFilter.onItemSelectedListener = filterListener
        lifespanFilter.onItemSelectedListener = filterListener
        dietFilter.onItemSelectedListener = filterListener

        searchInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) = updatePresenterFilters()
        })

        findViewById<MaterialToolbar>(R.id.toolbar).setNavigationOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }
    }

    override fun onResume() {
        super.onResume()
        if (isFinishing || !::presenter.isInitialized) return
        presenter.refresh()
    }

    private fun updatePresenterFilters() {
        if (!::presenter.isInitialized || !filterOptionsReady) return

        val type = typeOptions.getOrNull(typeFilter.selectedItemPosition - 1)
            .takeIf { typeFilter.selectedItemPosition > 0 }
        val diet = dietOptions.getOrNull(dietFilter.selectedItemPosition - 1)
            .takeIf { dietFilter.selectedItemPosition > 0 }
        val lifespan = LifespanFilter.values()
            .getOrElse(lifespanFilter.selectedItemPosition) { LifespanFilter.ANY }

        presenter.updateFilters(searchInput.text.toString(), type, diet, lifespan)
    }

    override fun showFilterOptions(
        types: List<String>,
        diets: List<String>,
        selectedType: String?,
        selectedDiet: String?
    ) {
        typeOptions = types
        dietOptions = diets
        typeFilter.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            listOf(getString(R.string.filter_all_types)) + types
        )
        dietFilter.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            listOf(getString(R.string.filter_all_diets)) + diets
        )
        typeFilter.setSelection(selectedType?.let(types::indexOf)?.plus(1) ?: 0)
        dietFilter.setSelection(selectedDiet?.let(diets::indexOf)?.plus(1) ?: 0)
        filterOptionsReady = true
    }

    override fun showAnimals(animals: List<Animal>) {
        adapter.updateAnimals(animals)
    }

    override fun showEmptyState(isEmpty: Boolean) {
        emptyText.visibility = if (isEmpty) View.VISIBLE else View.GONE
    }

    override fun showDeleteUndo(animalName: String) {
        Snackbar.make(
            recyclerView,
            getString(R.string.animal_deleted, animalName),
            Snackbar.LENGTH_LONG
        )
            .setAction(R.string.undo) { presenter.undoLastDelete() }
            .show()
    }

    override fun showPersistenceError() {
        Snackbar.make(recyclerView, R.string.backup_save_failed, Snackbar.LENGTH_LONG).show()
    }

    override fun openAnimalEditor(animalId: Long) {
        startActivity(AnimalEditActivity.createIntent(this, animalId))
    }
}
