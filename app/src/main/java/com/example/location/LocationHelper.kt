package com.example.location

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import androidx.core.content.ContextCompat
import com.example.data.model.UserProfile

class LocationHelper(private val context: Context) {

    fun hasLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    @SuppressLint("MissingPermission")
    fun getCurrentCoordinates(): Pair<Double, Double>? {
        if (!hasLocationPermission()) return null

        val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return null

        val providers = locationManager.getProviders(true)
        var bestLocation: Location? = null

        for (provider in providers) {
            val loc = try {
                locationManager.getLastKnownLocation(provider)
            } catch (e: Exception) {
                null
            }
            if (loc != null && (bestLocation == null || loc.accuracy < bestLocation.accuracy)) {
                bestLocation = loc
            }
        }

        return bestLocation?.let { Pair(it.latitude, it.longitude) }
    }

    /**
     * Determines whether the user is closer to Home Office or Büro based on coordinates.
     * Returns suggested workplace name (e.g. "Büro" or "Home Office") or null if coordinates are not configured.
     */
    fun suggestWorkplace(profile: UserProfile): String {
        val coords = getCurrentCoordinates()
        if (coords == null) {
            return profile.primaryWorkplace.ifBlank { "Büro" }
        }

        val (curLat, curLng) = coords

        var distanceToOffice: Float? = null
        if (profile.officeLatitude != null && profile.officeLongitude != null) {
            val results = FloatArray(1)
            Location.distanceBetween(
                curLat, curLng,
                profile.officeLatitude, profile.officeLongitude,
                results
            )
            distanceToOffice = results[0]
        }

        var distanceToHome: Float? = null
        if (profile.homeLatitude != null && profile.homeLongitude != null) {
            val results = FloatArray(1)
            Location.distanceBetween(
                curLat, curLng,
                profile.homeLatitude, profile.homeLongitude,
                results
            )
            distanceToHome = results[0]
        }

        return when {
            distanceToOffice != null && distanceToHome != null -> {
                if (distanceToOffice < distanceToHome) "Büro" else "Home Office"
            }
            distanceToOffice != null -> {
                // If within 1000m, suggest Büro, else primary or Home Office
                if (distanceToOffice < 1000f) "Büro" else "Home Office"
            }
            distanceToHome != null -> {
                if (distanceToHome < 1000f) "Home Office" else "Büro"
            }
            else -> profile.primaryWorkplace.ifBlank { "Büro" }
        }
    }
}
