package com.example.animals_vet_app

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.gson.Gson
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class VetLocationJsonTest {
    @Test
    fun oldVetLocationsRemainReadable() {
        val location = vetFromJson(JSONObject("""{"name":"Vet","latitude":52.0,"longitude":-7.0}"""))
        assertEquals(VetLocation("Vet", 52.0, -7.0), location)
    }

    @Test
    fun newDetailsRoundTripThroughJson() {
        val location = VetLocation("Vet", 52.0, -7.0, "Open weekdays", "https://example.com/vet.png")
        val restored = vetFromJson(JSONObject(Gson().toJson(location)))
        assertEquals(location, restored)
        assertEquals(location.copy(latitude = 53.0), restored.copy(latitude = 53.0))
    }
}
