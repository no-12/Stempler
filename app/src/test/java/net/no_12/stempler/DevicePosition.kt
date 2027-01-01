package net.no_12.stempler

import android.Manifest
import android.app.Application
import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.os.SystemClock
import androidx.test.core.app.ApplicationProvider
import org.robolectric.Shadows.shadowOf

/** All tests move along the same meridian, 0.001 degrees are 111 m. */
object DevicePosition {
    const val HOME = 50.0
    const val OFFICE = 50.1
    const val ELSEWHERE = 51.0

    private val app get() = ApplicationProvider.getApplicationContext<Application>()
    private val provider = LocationManager.NETWORK_PROVIDER
    private val manager get() = shadowOf(app.getSystemService(Context.LOCATION_SERVICE) as LocationManager)

    fun allow() = shadowOf(app).grantPermissions(Manifest.permission.ACCESS_COARSE_LOCATION)

    fun switchOn() = manager.setProviderEnabled(provider, true)

    fun at(latitude: Double, accuracy: Float = 20f, ageSeconds: Long = 0) = Location(provider).apply {
        this.latitude = latitude
        longitude = 8.0
        this.accuracy = accuracy
        time = System.currentTimeMillis() - ageSeconds * 1000
        elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos() - ageSeconds * 1_000_000_000
    }

    fun wasAt(latitude: Double, ageSeconds: Long, provider: String = this.provider) {
        manager.setProviderEnabled(provider, true)
        manager.setLastKnownLocation(provider, at(latitude, ageSeconds = ageSeconds).also { it.provider = provider })
    }

    fun moveTo(latitude: Double, accuracy: Float = 20f) {
        switchOn()
        val position = at(latitude, accuracy)
        manager.setLastKnownLocation(provider, position)
        manager.simulateLocation(position)
    }
}
