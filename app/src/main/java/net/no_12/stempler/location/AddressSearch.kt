package net.no_12.stempler.location

import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class FoundAddress(val label: String, val latitude: Double, val longitude: Double)

/** Finds addresses with the geocoding service of the device. */
class AddressSearch(private val context: Context) {

    /** @throws IOException if there is no connection or the device has no such service. */
    suspend fun search(query: String): List<FoundAddress> {
        if (!Geocoder.isPresent()) throw IOException("No geocoding service")
        val geocoder = Geocoder(context, Locale.GERMANY)
        val addresses = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            suspendCancellableCoroutine { continuation ->
                geocoder.getFromLocationName(query, MAX_RESULTS, object : Geocoder.GeocodeListener {
                    override fun onGeocode(addresses: MutableList<Address>) {
                        if (continuation.isActive) continuation.resume(addresses)
                    }

                    override fun onError(errorMessage: String?) {
                        if (continuation.isActive) continuation.resumeWithException(IOException(errorMessage))
                    }
                })
            }
        } else {
            withContext(Dispatchers.IO) {
                @Suppress("DEPRECATION")
                geocoder.getFromLocationName(query, MAX_RESULTS).orEmpty()
            }
        }
        return addresses.filter { it.hasLatitude() && it.hasLongitude() }.map {
            FoundAddress(it.getAddressLine(0) ?: it.featureName ?: query, it.latitude, it.longitude)
        }.distinct()
    }

    private companion object {
        const val MAX_RESULTS = 5
    }
}
