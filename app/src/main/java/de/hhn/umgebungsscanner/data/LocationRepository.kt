package de.hhn.umgebungsscanner.data

import android.content.Context
import com.google.android.gms.location.LocationServices
import android.Manifest
import android.annotation.SuppressLint
import android.location.LocationManager
import androidx.core.location.LocationManagerCompat
import com.google.android.gms.location.Priority
import de.hhn.umgebungsscanner.scanner.isGranted
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

/** Jede Antwort des Systems kann "nein" oder "nichts" sein. Deshalb ein Ergebnis pro Fall. */
sealed interface LocationResult {
    data class Success(
        val latitude: Double,
        val longitude: Double,
        val accuracyMeters: Float?,
        val approximate: Boolean,
    ) : LocationResult

    /** Kein Standortrecht. */
    data object NoPermission : LocationResult

    /** Recht da, aber die Standortdienste (GPS) sind ausgeschaltet. */
    data object ServicesDisabled : LocationResult

    /** Innerhalb des Timeouts kam keine Position (z. B. Emulator ohne gesetzte Position). */
    data object NoFix : LocationResult

    data class Failure(val reason: String) : LocationResult
}

class LocationRepository(context: Context) {

    private val appContext = context.applicationContext
    private val fused = LocationServices.getFusedLocationProviderClient(appContext)

    /**
     * Fragt eine aktuelle Position ab.
     *
     * Darf in keinem Fall abstürzen und nie endlos laden.
     */
    @SuppressLint("MissingPermission")
    suspend fun currentLocation(): LocationResult {
        val fine = appContext.isGranted(Manifest.permission.ACCESS_FINE_LOCATION)
        val coarse = appContext.isGranted(Manifest.permission.ACCESS_COARSE_LOCATION)
        if (!fine && !coarse) return LocationResult.NoPermission

        val locationManager = appContext.getSystemService(LocationManager::class.java)
        if (!LocationManagerCompat.isLocationEnabled(locationManager)) {
            return LocationResult.ServicesDisabled
        }

        return try {
            val loc = withTimeoutOrNull(5_000) {
                fused.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null).await()
            }
            if (loc == null) {
                LocationResult.NoFix
            } else {
                LocationResult.Success(loc.latitude, loc.longitude, loc.accuracy, approximate = !fine)
            }
        } catch (e: Exception) {
            LocationResult.Failure(e.message ?: "Unbekannter Fehler")
        }
    }
}