package de.hhn.umgebungsscanner.scanner

import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.app.ActivityCompat

/** Ist das Recht aktuell erteilt? */
fun Context.isGranted(permission: String): Boolean =
    ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

/**
 * Wurde das Recht dauerhaft verweigert? Erst im Callback NACH dem Dialog aufrufen.
 */
fun Activity?.isPermanentlyDenied(vararg permissions: String): Boolean {
    if (this == null) return false
    for (permission in permissions) {
        if (ActivityCompat.shouldShowRequestPermissionRationale(this, permission)) {
            return false
        }
    }
    return true
}


/** Öffnet die Einstellungsseite dieser App (dort kann der Nutzer Rechte selbst erteilen). */
fun Context.openAppSettings() {
    val intent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.fromParts("package", packageName, null)
    )
    startActivity(intent)
}

/** Öffnet die Standort-Einstellungen des Systems (für den Fall "GPS aus"). */
fun Context.openLocationSettings() {
    startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
}


fun Context.hasCameraHardware(): Boolean =
    packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)
