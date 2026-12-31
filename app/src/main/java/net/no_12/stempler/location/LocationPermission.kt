package net.no_12.stempler.location

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat

/**
 * Android only offers the precise location together with the approximate one. Users may allow just the approximate
 * one. The app accepts that, but it is usually too imprecise to recognize a place of work, see [LocationHelper].
 */
val LOCATION_PERMISSIONS = arrayOf(
    Manifest.permission.ACCESS_FINE_LOCATION,
    Manifest.permission.ACCESS_COARSE_LOCATION
)

fun Context.hasLocationPermission(): Boolean = LOCATION_PERMISSIONS.any(::isGranted)

fun Context.isGranted(permission: String): Boolean =
    ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED
