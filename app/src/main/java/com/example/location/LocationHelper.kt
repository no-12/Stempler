package com.example.location

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import androidx.core.content.ContextCompat
import com.example.data.model.WorkLocation
import com.example.util.TimeUtils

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
     * Determines which saved location is closest to the user's current GPS position.
     * If no location has coordinates, or GPS is unavailable, returns default (e.g. Office or first in list).
     */
    fun suggestWorkplace(locations: List<WorkLocation>): String {
        val defaultLocation = locations.firstOrNull { !TimeUtils.isHomeWorkplace(it.name) }?.name
            ?: locations.firstOrNull()?.name
            ?: "Office"

        val coords = getCurrentCoordinates() ?: return defaultLocation
        val (curLat, curLng) = coords

        var closestLocation: WorkLocation? = null
        var minDistance = Float.MAX_VALUE

        for (loc in locations) {
            if (loc.latitude != null && loc.longitude != null) {
                val results = FloatArray(1)
                Location.distanceBetween(
                    curLat, curLng,
                    loc.latitude, loc.longitude,
                    results
                )
                val dist = results[0]
                if (dist < minDistance) {
                    minDistance = dist
                    closestLocation = loc
                }
            }
        }

        return closestLocation?.name ?: defaultLocation
    }
}
