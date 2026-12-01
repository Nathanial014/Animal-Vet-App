package com.example.animals_vet_app

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.content.res.AppCompatResources
import androidx.activity.result.contract.ActivityResultContracts
import com.google.firebase.auth.FirebaseAuth
import com.google.android.material.appbar.MaterialToolbar
import java.io.IOException
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker

class Vets : AppCompatActivity() {
    private lateinit var map: MapView
    private val locations = mutableListOf<VetLocation>()
    private var editingIndex: Int? = null
    private var selectedIndex: Int? = null
    private val mapPicker = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val index = editingIndex
        editingIndex = null
        if (result.resultCode == Activity.RESULT_OK) {
            val data = result.data
            val latitude = data?.getDoubleExtra(MapPickerActivity.EXTRA_LATITUDE, Double.NaN)
            val longitude = data?.getDoubleExtra(MapPickerActivity.EXTRA_LONGITUDE, Double.NaN)
            if (index == null || index !in locations.indices ||
                latitude == null || latitude !in -90.0..90.0 ||
                longitude == null || longitude !in -180.0..180.0
            ) {
                Toast.makeText(this, R.string.vet_update_failed, Toast.LENGTH_LONG).show()
            } else {
                val updated = locations.toMutableList()
                updated[index] = updated[index].copy(latitude = latitude, longitude = longitude)
                if (saveLocations(updated)) {
                    locations[index] = updated[index]
                    refreshMarkers()
                    showSelection()
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!AccountData.requireSession(this)) return
        VetMap.configure(this)
        setContentView(R.layout.activity_vets)
        findViewById<View>(R.id.root).applySystemBarsPadding()
        findViewById<MaterialToolbar>(R.id.toolbar).setNavigationOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }

        map = findViewById(R.id.vetMap)
        VetMap.setup(map)
        val savedViewport = loadMapViewport(savedInstanceState)
        editingIndex = savedInstanceState?.getInt(STATE_EDITING_INDEX, -1)?.takeIf { it >= 0 }
        map.controller.setZoom(savedViewport.zoom)
        map.controller.setCenter(GeoPoint(savedViewport.latitude, savedViewport.longitude))
        map.overlays.add(MapEventsOverlay(object : MapEventsReceiver {
            override fun singleTapConfirmedHelper(point: GeoPoint): Boolean {
                addLocation(point)
                return true
            }

            override fun longPressHelper(point: GeoPoint): Boolean = false
        }))

        loadLocations()
        selectedIndex = savedInstanceState?.getInt(STATE_SELECTED_INDEX, -1)
            ?.takeIf { it in locations.indices }
        refreshMarkers()
        showSelection()
        findViewById<Button>(R.id.editVetDetails).setOnClickListener {
            selectedIndex?.let { showDetailsDialog(it, null) }
        }
        findViewById<Button>(R.id.editVetPosition).setOnClickListener { editPosition() }
        findViewById<Button>(R.id.deleteVet).setOnClickListener { deleteSelected() }
    }

    private fun loadLocations() {
        locations.addAll(AccountData.locations())
    }

    private fun saveLocations(updated: List<VetLocation>): Boolean {
        try {
            AccountData.saveLocations(updated)
        } catch (error: IOException) {
            Toast.makeText(this, R.string.vet_save_failed, Toast.LENGTH_LONG).show()
            return false
        }
        return true
    }

    private fun addLocation(point: GeoPoint) {
        showDetailsDialog(null, point)
    }

    private fun showDetailsDialog(index: Int?, point: GeoPoint?) {
        val existing = index?.let { locations.getOrNull(it) }
        if (index != null && existing == null) {
            Toast.makeText(this, R.string.vet_update_failed, Toast.LENGTH_LONG).show()
            return
        }
        val form = layoutInflater.inflate(R.layout.dialog_vet_details, null)
        val nameInput = form.findViewById<EditText>(R.id.vetNameInput)
        val descriptionInput = form.findViewById<EditText>(R.id.vetDescriptionInput)
        val imageInput = form.findViewById<EditText>(R.id.vetImageUrlInput)
        nameInput.setText(existing?.name.orEmpty())
        descriptionInput.setText(existing?.description.orEmpty())
        imageInput.setText(existing?.imageUrl.orEmpty())
        val dialog = AlertDialog.Builder(this)
            .setTitle(if (existing == null) R.string.add_vet_title else R.string.edit_vet_details)
            .setView(form)
            .setPositiveButton(R.string.save, null)
            .setNegativeButton(R.string.cancel, null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val name = nameInput.text.toString().trim()
                val imageUrl = imageInput.text.toString().trim()
                if (name.isEmpty()) {
                    nameInput.error = getString(R.string.vet_name_required)
                    return@setOnClickListener
                }
                if (imageUrl.isNotEmpty()) {
                    val uri = Uri.parse(imageUrl)
                    if (!uri.scheme.equals("https", ignoreCase = true) || uri.host.isNullOrBlank()) {
                        imageInput.error = getString(R.string.image_url_invalid)
                        return@setOnClickListener
                    }
                }
                val location = VetLocation(
                    name = name,
                    latitude = existing?.latitude ?: requireNotNull(point).latitude,
                    longitude = existing?.longitude ?: requireNotNull(point).longitude,
                    description = descriptionInput.text.toString().trim(),
                    imageUrl = imageUrl
                )
                val updated = locations.toMutableList()
                if (index == null) updated.add(location) else updated[index] = location
                if (saveLocations(updated)) {
                    locations.clear()
                    locations.addAll(updated)
                    selectedIndex = index ?: locations.lastIndex
                    refreshMarkers()
                    showSelection()
                    dialog.dismiss()
                }
            }
        }
        dialog.show()
    }

    private fun addMarker(index: Int, location: VetLocation) {
        val marker = Marker(map).apply {
            position = GeoPoint(location.latitude, location.longitude)
            title = location.name
            icon = requireNotNull(AppCompatResources.getDrawable(this@Vets, R.drawable.ic_vet_marker))
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
            setOnMarkerClickListener { _, _ ->
                selectedIndex = index
                showSelection()
                true
            }
        }
        map.overlays.add(marker)
        map.invalidate()
    }

    private fun refreshMarkers() {
        map.overlays.removeAll { it is Marker }
        locations.forEachIndexed(::addMarker)
        map.invalidate()
    }

    private fun showSelection() {
        val location = selectedIndex?.let { locations.getOrNull(it) }
        findViewById<View>(R.id.selectedVetEmpty).visibility = if (location == null) View.VISIBLE else View.GONE
        findViewById<View>(R.id.selectedVetDetails).visibility = if (location == null) View.GONE else View.VISIBLE
        val image = findViewById<ImageView>(R.id.selectedVetImage)
        if (location == null) {
            AnimalImages.show(image, null, "ic_vet_marker")
            return
        }
        findViewById<TextView>(R.id.selectedVetName).text = location.name
        findViewById<TextView>(R.id.selectedVetDescription).text =
            location.description.ifBlank { getString(R.string.vet_no_description) }
        AnimalImages.show(image, location.imageUrl, "ic_vet_marker") {
            Toast.makeText(this, R.string.image_load_failed, Toast.LENGTH_SHORT).show()
        }
    }

    private fun editPosition() {
        val index = selectedIndex ?: return
        val location = locations.getOrNull(index) ?: return
        editingIndex = index
        mapPicker.launch(
            Intent(this, MapPickerActivity::class.java)
                .putExtra(MapPickerActivity.EXTRA_LATITUDE, location.latitude)
                .putExtra(MapPickerActivity.EXTRA_LONGITUDE, location.longitude)
                .putExtra(MapPickerActivity.EXTRA_TITLE, location.name)
        )
    }

    private fun deleteSelected() {
        val index = selectedIndex ?: return
        val location = locations.getOrNull(index) ?: return
        AlertDialog.Builder(this)
            .setTitle(location.name)
            .setMessage(R.string.delete_vet_message)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.delete) { _, _ ->
                val updated = locations.toMutableList()
                updated.removeAt(index)
                if (saveLocations(updated)) {
                    locations.removeAt(index)
                    selectedIndex = null
                    refreshMarkers()
                    showSelection()
                }
            }
            .show()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        if (!::map.isInitialized) {
            super.onSaveInstanceState(outState)
            return
        }
        outState.putDouble("latitude", map.mapCenter.latitude)
        outState.putDouble("longitude", map.mapCenter.longitude)
        outState.putDouble("zoom", map.zoomLevelDouble)
        editingIndex?.let { outState.putInt(STATE_EDITING_INDEX, it) }
        selectedIndex?.let { outState.putInt(STATE_SELECTED_INDEX, it) }
        super.onSaveInstanceState(outState)
    }

    private fun loadMapViewport(savedInstanceState: Bundle?): MapViewport {
        val userId = FirebaseAuth.getInstance().currentUser?.uid
        val preferences = getSharedPreferences(MAP_VIEWPORT_PREFERENCES, MODE_PRIVATE)
        val savedLatitude = savedInstanceState?.takeIf { it.containsKey(STATE_LATITUDE) }
            ?.getDouble(STATE_LATITUDE)
        val savedLongitude = savedInstanceState?.takeIf { it.containsKey(STATE_LONGITUDE) }
            ?.getDouble(STATE_LONGITUDE)
        val savedZoom = savedInstanceState?.takeIf { it.containsKey(STATE_ZOOM) }
            ?.getDouble(STATE_ZOOM)

        val latitude = savedLatitude
            ?: userId?.let { preferences.getString("$it.latitude", null)?.toDoubleOrNull() }
                ?.takeIf { it.isFinite() && it in -90.0..90.0 }
            ?: 0.0
        val longitude = savedLongitude
            ?: userId?.let { preferences.getString("$it.longitude", null)?.toDoubleOrNull() }
                ?.takeIf { it.isFinite() && it in -180.0..180.0 }
            ?: 0.0
        val zoom = savedZoom?.takeIf { it.isFinite() }
            ?: userId?.let { preferences.getString("$it.zoom", null)?.toDoubleOrNull() }
                ?.takeIf { it.isFinite() }
            ?: 2.0
        return MapViewport(latitude, longitude, zoom)
    }

    private fun saveMapViewport() {
        val userId = FirebaseAuth.getInstance().currentUser?.uid ?: return
        getSharedPreferences(MAP_VIEWPORT_PREFERENCES, MODE_PRIVATE).edit()
            .putString("$userId.latitude", map.mapCenter.latitude.toString())
            .putString("$userId.longitude", map.mapCenter.longitude.toString())
            .putString("$userId.zoom", map.zoomLevelDouble.toString())
            .apply()
    }

    override fun onResume() {
        super.onResume()
        if (::map.isInitialized) map.onResume()
    }

    override fun onPause() {
        if (::map.isInitialized) {
            saveMapViewport()
            map.onPause()
        }
        super.onPause()
    }

    private data class MapViewport(val latitude: Double, val longitude: Double, val zoom: Double)

    companion object {
        private const val MAP_VIEWPORT_PREFERENCES = "vet_map_viewport"
        private const val STATE_LATITUDE = "latitude"
        private const val STATE_LONGITUDE = "longitude"
        private const val STATE_ZOOM = "zoom"
        private const val STATE_EDITING_INDEX = "editing_index"
        private const val STATE_SELECTED_INDEX = "selected_index"
    }
}
