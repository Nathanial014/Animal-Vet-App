package com.example.animals_vet_app

import android.content.Context
import android.util.AtomicFile
import android.util.Log
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageException
import com.google.firebase.auth.FirebaseAuth
import com.google.gson.Gson
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException

data class VetLocation(
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val description: String = "",
    val imageUrl: String = ""
)

private data class Snapshot(
    val version: Int = 1,
    val animals: List<Animal>,
    val vets: List<VetLocation>,
    val dirty: Boolean
)

object AccountData {
    private val gson = Gson()
    private lateinit var context: Context
    private var uid: String? = null
    private var vets: List<VetLocation> = emptyList()
    private var dirty = false
    private var revision = 0L
    private var uploading = false
    private var ready = false
    private var status: String? = null
    private var openGeneration = 0L
    private var statusListener: ((String) -> Unit)? = null

    fun setStatusListener(listener: ((String) -> Unit)?) {
        statusListener = listener
        if (listener != null) listener(status ?: context.getString(if (dirty) R.string.sync_pending else R.string.sync_complete))
    }

    fun needsCloudRefresh(): Boolean =
        !dirty && status == context.getString(R.string.sync_offline)

    fun requireSession(activity: androidx.appcompat.app.AppCompatActivity): Boolean {
        if (ready && uid == FirebaseAuth.getInstance().currentUser?.uid) return true
        activity.startActivity(android.content.Intent(activity, AuthActivity::class.java).apply {
            addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK)
        })
        activity.finish()
        return false
    }

    private fun report(message: String) {
        status = message
        statusListener?.invoke(message)
    }

    fun open(context: Context, userId: String, done: (String?) -> Unit) {
        this.context = context.applicationContext
        uid = userId
        ready = false
        status = null
        val generation = ++openGeneration
        AppData.animals.onChange = null
        val local = try {
            readLocal(userId)
        } catch (error: Exception) {
            Log.e("AccountData", "Unable to read local backup", error)
            done(context.getString(R.string.backup_load_failed))
            return
        }
        val reference = try {
            FirebaseStorage.getInstance().apply {
                maxDownloadRetryTimeMillis = 15_000
                maxUploadRetryTimeMillis = 15_000
            }.reference.child("users/$userId/data.json")
        } catch (error: IllegalArgumentException) {
            Log.e("AccountData", "Firebase Storage bucket is not configured", error)
            done(context.getString(R.string.firebase_setup_required))
            return
        } catch (error: IllegalStateException) {
            Log.e("AccountData", "Firebase Storage is not configured", error)
            done(context.getString(R.string.firebase_setup_required))
            return
        }
        if (local?.dirty == true) {
            try {
                install(local)
                importLegacyPins()
                ready = true
                done(null)
                sync()
            } catch (error: Exception) {
                Log.e("AccountData", "Unable to restore local backup", error)
                done(context.getString(R.string.backup_load_failed))
            }
            return
        }
        reference.getBytes(MAX_BYTES).addOnSuccessListener { bytes ->
            if (uid != userId || generation != openGeneration) return@addOnSuccessListener
            try {
                install(parse(bytes.toString(Charsets.UTF_8)))
                persist(false)
                importLegacyPins()
                ready = true
                done(null)
                sync()
            } catch (error: Exception) {
                Log.e("AccountData", "Unable to restore cloud backup", error)
                done(context.getString(R.string.backup_load_failed))
            }
        }.addOnFailureListener { error ->
            if (uid != userId || generation != openGeneration) return@addOnFailureListener
            try {
                when {
                    error is StorageException && error.errorCode == StorageException.ERROR_OBJECT_NOT_FOUND -> {
                        if (local != null) {
                            install(local)
                        } else {
                            install(Snapshot(animals = AppData.sampleAnimals(), vets = emptyList(), dirty = true))
                        }
                        persist(true)
                        importLegacyPins()
                        ready = true
                        done(null)
                        sync()
                    }
                    local != null -> {
                        install(local)
                        importLegacyPins()
                        ready = true
                        report(context.getString(R.string.sync_offline))
                        done(null)
                    }
                    else -> {
                        Log.e("AccountData", "Unable to download cloud backup", error)
                        done(context.getString(R.string.cloud_load_failed))
                    }
                }
            } catch (failure: Exception) {
                Log.e("AccountData", "Unable to restore backup", failure)
                done(context.getString(R.string.backup_load_failed))
            }
        }
    }

    private fun install(snapshot: Snapshot) {
        AppData.animals.onChange = null
        AppData.animals.replaceAll(snapshot.animals)
        vets = snapshot.vets
        dirty = snapshot.dirty
        revision++
        AppData.animals.onChange = { changed() }
    }

    fun locations(): List<VetLocation> = vets.toList()

    fun saveLocations(updated: List<VetLocation>) {
        val previous = vets
        vets = updated.toList()
        try {
            changed()
        } catch (error: IOException) {
            vets = previous
            throw error
        }
    }

    private fun changed() {
        persist(true)
        sync()
    }

    private fun persist(isDirty: Boolean) {
        val userId = checkNotNull(uid)
        val snapshot = Snapshot(animals = AppData.animals.findAll().toList(), vets = vets, dirty = isDirty)
        val bytes = gson.toJson(snapshot).toByteArray(Charsets.UTF_8)
        if (bytes.size > MAX_BYTES) throw IOException("Backup exceeds the supported size")
        val file = AtomicFile(File(context.filesDir, "account-$userId.json"))
        val stream = file.startWrite()
        try {
            stream.write(bytes)
            file.finishWrite(stream)
        } catch (error: Exception) {
            file.failWrite(stream)
            throw IOException("Could not save local backup", error)
        }
        dirty = isDirty
        revision++
    }

    private fun readLocal(userId: String): Snapshot? {
        val file = AtomicFile(File(context.filesDir, "account-$userId.json"))
        val backup = File(file.baseFile.path + ".bak")
        return if (file.baseFile.exists() || backup.exists()) {
            parse(file.openRead().bufferedReader().use { it.readText() })
        } else null
    }

    private fun parse(json: String): Snapshot {
        val root = JSONObject(json)
        require(root.getInt("version") == 1)
        require(root.has("dirty"))
        val animalsJson = root.getJSONArray("animals")
        val vetsJson = root.getJSONArray("vets")
        val animals = mutableListOf<Animal>()
        val ids = mutableSetOf<Long>()
        for (i in 0 until animalsJson.length()) {
            val item = animalsJson.getJSONObject(i)
            val features = item.getJSONObject("features")
            val id = item.getLong("id")
            require(id > 0 && ids.add(id))
            val animal = Animal(
                item.getString("name"), item.getString("type"),
                Features(features.getString("description"), features.getString("lifespan"),
                    features.getString("dietPreferred"), features.optString("typeImage", ""),
                    features.optString("imageUri", "")),
                id, item.optString("imageUri", "")
            )
            animal.validate()
            animals.add(animal)
        }
        val loadedVets = mutableListOf<VetLocation>()
        for (i in 0 until vetsJson.length()) {
            val item = vetsJson.getJSONObject(i)
            val vet = vetFromJson(item)
            require(vet.name.isNotBlank() && vet.latitude in -90.0..90.0 && vet.longitude in -180.0..180.0)
            loadedVets.add(vet)
        }
        return Snapshot(animals = animals, vets = loadedVets, dirty = root.getBoolean("dirty"))
    }

    private fun importLegacyPins() {
        val preferences = context.getSharedPreferences("account_migration", Context.MODE_PRIVATE)
        if (preferences.getBoolean("vets_imported", false)) return
        val legacy = context.getSharedPreferences("Vets", Context.MODE_PRIVATE).getString("locations", "[]") ?: "[]"
        val array = JSONArray(legacy)
        val imported = mutableListOf<VetLocation>()
        for (index in 0 until array.length()) {
            val item = array.getJSONObject(index)
            val vet = vetFromJson(item)
            require(vet.name.isNotBlank() && vet.latitude in -90.0..90.0 && vet.longitude in -180.0..180.0)
            imported.add(vet)
        }
        if (imported.isNotEmpty()) {
            vets = (vets + imported).distinct()
            persist(true)
        }
        if (!preferences.edit().putBoolean("vets_imported", true).commit()) {
            throw IOException("Could not record vet migration")
        }
    }

    fun sync() {
        val userId = uid ?: return
        if (!dirty || uploading) return
        val sentRevision = revision
        val payload = gson.toJson(Snapshot(animals = AppData.animals.findAll().toList(), vets = vets, dirty = false))
        uploading = true
        report(context.getString(R.string.sync_uploading))
        FirebaseStorage.getInstance().reference.child("users/$userId/data.json")
            .putBytes(payload.toByteArray(Charsets.UTF_8))
            .addOnSuccessListener {
                uploading = false
                if (uid != userId) {
                    sync()
                    return@addOnSuccessListener
                }
                if (revision == sentRevision) {
                    try {
                        persist(false)
                        report(context.getString(R.string.sync_complete))
                    } catch (error: IOException) {
                        Log.e("AccountData", "Unable to mark backup synced", error)
                        report(context.getString(R.string.sync_pending))
                    }
                } else {
                    sync()
                }
            }.addOnFailureListener { error ->
                uploading = false
                Log.e("AccountData", "Cloud upload failed", error)
                if (uid == userId) report(context.getString(R.string.sync_pending)) else sync()
            }
    }

    fun close() {
        AppData.animals.onChange = null
        uid = null
        ready = false
        openGeneration++
        statusListener = null
    }

    private const val MAX_BYTES = 5L * 1024 * 1024
}

internal fun vetFromJson(item: JSONObject): VetLocation = VetLocation(
    item.getString("name"),
    item.getDouble("latitude"),
    item.getDouble("longitude"),
    item.optString("description", ""),
    item.optString("imageUrl", "")
)
