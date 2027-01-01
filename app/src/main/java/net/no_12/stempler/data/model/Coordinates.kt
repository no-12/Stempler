package net.no_12.stempler.data.model

import android.location.Location
import java.io.Serializable

data class Coordinates(val latitude: Double, val longitude: Double) : Serializable {

    fun distanceMetersTo(other: Coordinates): Float {
        val result = FloatArray(1)
        Location.distanceBetween(latitude, longitude, other.latitude, other.longitude, result)
        return result[0]
    }

    fun distanceKmTo(other: Coordinates): Double = distanceMetersTo(other) / 1000.0
}
