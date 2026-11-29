package de.hhn.umgebungsscanner.scanner

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.outlined.ViewInAr
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.hhn.umgebungsscanner.data.LocationRepository
import de.hhn.umgebungsscanner.data.LocationResult
import de.hhn.umgebungsscanner.ui.components.FeatureCard
import de.hhn.umgebungsscanner.ui.components.IconBubble
import de.hhn.umgebungsscanner.ui.components.NoticeCard
import de.hhn.umgebungsscanner.ui.components.SoftCard
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs
import android.Manifest
import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import de.hhn.umgebungsscanner.data.PermissionLogger
import android.content.ActivityNotFoundException
import androidx.compose.runtime.LaunchedEffect

/**
 * Teil A: Umgebungsscanner.
 *
 * Standort anzeigen, Foto aufnehmen, Permissions zur Laufzeit anfragen und alle Fehlerfälle
 * mit einer verständlichen Meldung behandeln.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    matrikel: String,
    onOpenChallenge: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val locationRepository = remember { LocationRepository(context) }
    val activity = context as? Activity
    val logger = remember { PermissionLogger(context) }
    val locationPermissions = arrayOf(
        Manifest.permission.ACCESS_FINE_LOCATION,
        Manifest.permission.ACCESS_COARSE_LOCATION,
    )

    // Zustand des Scanners. Achtung: remember überlebt das Drehen des Geräts nicht (siehe Bonus).
    var location by remember { mutableStateOf<LocationResult?>(null) }
    var loadingLocation by remember { mutableStateOf(false) }
    var photo by remember { mutableStateOf<Bitmap?>(null) }
    var locationNotice by remember { mutableStateOf<Notice?>(null) }
    var cameraNotice by remember { mutableStateOf<Notice?>(null) }
    var scanRunning by remember { mutableStateOf(false) }

    fun fetchLocation() {
        if (loadingLocation) return
        loadingLocation = true
        locationNotice = null
        scope.launch {
            val result = locationRepository.currentLocation()
            location = result
            loadingLocation = false
            locationNotice = when (result) {
                is LocationResult.Success -> null
                LocationResult.NoPermission -> Notice(
                    title = "Kein Standortrecht",
                    message = "Bitte erlaube den Zugriff auf deinen Standort.",
                    action = NoticeAction.REQUEST_LOCATION_PERMISSION,
                    actionLabel = "Erneut fragen",
                )
                LocationResult.ServicesDisabled -> Notice(
                    title = "Standort ist ausgeschaltet",
                    message = "Schalte die Standortdienste ein, damit die App deine Position finden kann.",
                    action = NoticeAction.OPEN_LOCATION_SETTINGS,
                    actionLabel = "Standort einschalten",
                )
                LocationResult.NoFix -> Notice(
                    title = "Kein Standort gefunden",
                    message = "Innerhalb von 5 Sekunden kam keine Position. Versuche es erneut.",
                    action = NoticeAction.RETRY_LOCATION,
                    actionLabel = "Erneut versuchen",
                )
                is LocationResult.Failure -> Notice(
                    title = "Fehler beim Standort",
                    message = result.reason,
                    action = NoticeAction.RETRY_LOCATION,
                    actionLabel = "Erneut versuchen",
                )
            }
        }
    }

    val locationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result: Map<String, Boolean> ->
        for (permission in locationPermissions) {
            val event = when {
                result[permission] == true -> "ERTEILT"
                activity.isPermanentlyDenied(permission) -> "DAUERHAFT_VERWEIGERT"
                else -> "VERWEIGERT"
            }
            logger.log(permission, event)
        }

        val fine = result[Manifest.permission.ACCESS_FINE_LOCATION] == true
        val coarse = result[Manifest.permission.ACCESS_COARSE_LOCATION] == true

        if (fine || coarse) {
            fetchLocation()
        } else if (activity.isPermanentlyDenied(*locationPermissions)) {
            scanRunning = false
            locationNotice = Notice(
                title = "Standort dauerhaft verweigert",
                message = "Android fragt nicht mehr nach. Du kannst das Recht in den App-Einstellungen erteilen.",
                action = NoticeAction.OPEN_APP_SETTINGS,
                actionLabel = "Einstellungen öffnen",
            )
        } else {
            scanRunning = false
            locationNotice = Notice(
                title = "Standort verweigert",
                message = "Ohne Standortrecht kann die App deine Position nicht anzeigen.",
                action = NoticeAction.REQUEST_LOCATION_PERMISSION,
                actionLabel = "Erneut fragen",
            )
        }
    }

    fun requestLocationPermission() {
        for (permission in locationPermissions) {
            logger.log(permission, "ANGEFRAGT")
        }
        locationLauncher.launch(locationPermissions)
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicturePreview()
    ) { bitmap: Bitmap? ->
        if (bitmap != null) {
            photo = bitmap
            cameraNotice = null
        } else {
            cameraNotice = Notice(
                title = "Aufnahme abgebrochen",
                message = "Es wurde kein Foto aufgenommen. Ein vorhandenes Foto bleibt erhalten.",
                action = NoticeAction.RETRY_CAMERA,
                actionLabel = "Erneut versuchen",
            )
        }
    }

    fun startCamera() {
        try {
            cameraLauncher.launch(null)
        } catch (e: ActivityNotFoundException) {
            cameraNotice = Notice(
                title = "Keine Kamera-App",
                message = "Auf diesem Gerät wurde keine Kamera-App gefunden.",
            )
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted: Boolean ->
        val permanentlyDenied = !granted && activity.isPermanentlyDenied(Manifest.permission.CAMERA)
        val event = when {
            granted -> "ERTEILT"
            permanentlyDenied -> "DAUERHAFT_VERWEIGERT"
            else -> "VERWEIGERT"
        }
        logger.log(Manifest.permission.CAMERA, event)

        if (granted) {
            startCamera()
        } else if (permanentlyDenied) {
            cameraNotice = Notice(
                title = "Kamera dauerhaft verweigert",
                message = "Android fragt nicht mehr nach. Du kannst das Recht in den App-Einstellungen erteilen.",
                action = NoticeAction.OPEN_APP_SETTINGS,
                actionLabel = "Einstellungen öffnen",
            )
        } else {
            cameraNotice = Notice(
                title = "Kamera verweigert",
                message = "Ohne Kamerarecht kann die App kein Foto aufnehmen.",
                action = NoticeAction.REQUEST_CAMERA_PERMISSION,
                actionLabel = "Erneut fragen",
            )
        }
    }

    fun requestCameraPermission() {
        logger.log(Manifest.permission.CAMERA, "ANGEFRAGT")
        cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
    }

    fun startLocationFlow() {
        if (context.isGranted(Manifest.permission.ACCESS_FINE_LOCATION) ||
            context.isGranted(Manifest.permission.ACCESS_COARSE_LOCATION)
        ) {
            fetchLocation()
        } else {
            requestLocationPermission()
        }
    }

    fun startCameraFlow() {
        if (!context.hasCameraHardware()) {
            cameraNotice = Notice(
                title = "Keine Kamera",
                message = "Dieses Gerät hat keine Kamera.",
            )
            return
        }
        if (context.isGranted(Manifest.permission.CAMERA)) {
            startCamera()
        } else {
            requestCameraPermission()
        }
    }

    fun handleAction(action: NoticeAction?) {
        when (action) {
            NoticeAction.REQUEST_LOCATION_PERMISSION -> requestLocationPermission()
            NoticeAction.RETRY_LOCATION -> startLocationFlow()
            NoticeAction.OPEN_LOCATION_SETTINGS -> context.openLocationSettings()
            NoticeAction.REQUEST_CAMERA_PERMISSION -> requestCameraPermission()
            NoticeAction.RETRY_CAMERA -> startCameraFlow()
            NoticeAction.OPEN_APP_SETTINGS -> {
                if (locationNotice?.action == NoticeAction.OPEN_APP_SETTINGS) {
                    for (permission in locationPermissions) {
                        logger.log(permission, "EINSTELLUNGEN_GEOEFFNET")
                    }
                }
                if (cameraNotice?.action == NoticeAction.OPEN_APP_SETTINGS) {
                    logger.log(Manifest.permission.CAMERA, "EINSTELLUNGEN_GEOEFFNET")
                }
                context.openAppSettings()
            }
            null -> {}
        }
    }

    LaunchedEffect(loadingLocation) {
        if (scanRunning && !loadingLocation) {
            scanRunning = false
            startCameraFlow()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconBubble(
                        icon = Icons.Outlined.ViewInAr,
                        size = 46,
                        modifier = Modifier.padding(start = 12.dp, end = 4.dp),
                    )
                },
                title = {
                    Column {
                        Text("Umgebungsscanner", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "Matr.-Nr. $matrikel",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Outlined.Settings, contentDescription = "Einstellungen", tint = MaterialTheme.colorScheme.primary)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = {
                    scanRunning = true
                    startLocationFlow()
                },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                icon = { Icon(Icons.Filled.PlayArrow, contentDescription = null) },
                text = { Text("Scan starten") },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                "Erfasse Informationen über deine aktuelle Umgebung.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp, bottom = 6.dp, end = 24.dp),
            )

            FeatureCard(
                icon = Icons.Outlined.LocationOn,
                title = "Standort",
                subtitle = "Aktuellen Standort abrufen",
                loading = loadingLocation,
                onClick = { startLocationFlow() },
            )
            locationNotice?.let { notice ->
                NoticeCard(notice, onAction = { handleAction(notice.action) }, onDismiss = { locationNotice = null })
            }

            FeatureCard(
                icon = Icons.Outlined.PhotoCamera,
                title = "Kamera",
                subtitle = "Foto aufnehmen",
                onClick = { startCameraFlow() },
            )
            cameraNotice?.let { notice ->
                NoticeCard(notice, onAction = { handleAction(notice.action) }, onDismiss = { cameraNotice = null })
            }

            FeatureCard(
                icon = Icons.Outlined.SportsEsports,
                title = "Sensor Challenge",
                subtitle = "Balance Challenge mit dem Gyroskop",
                highlighted = true,
                onClick = onOpenChallenge,
            )

            CurrentDataCard(
                location = location,
                loadingLocation = loadingLocation,
                photo = photo,
                modifier = Modifier.padding(top = 10.dp),
            )
        }
    }
}

@Composable
private fun CurrentDataCard(
    location: LocationResult?,
    loadingLocation: Boolean,
    photo: Bitmap?,
    modifier: Modifier = Modifier,
) {
    SoftCard(modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 22.dp, vertical = 20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.BarChart, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(16.dp))
                Text("Aktuelle Daten", style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.size(14.dp))

            DataRow(Icons.Outlined.LocationOn, "Standort") {
                when {
                    loadingLocation -> DataValue("Wird ermittelt …")
                    location == null -> DataValue("Noch nicht erfasst")
                    location is LocationResult.Success -> Column {
                        DataValue(formatCoordinates(location.latitude, location.longitude), strong = true)
                        val accuracy = location.accuracyMeters?.let { "Genauigkeit ±${it.toInt()} m" } ?: "Genauigkeit unbekannt"
                        DataValue(if (location.approximate) "$accuracy · ungefähr" else accuracy)
                    }
                    location is LocationResult.Failure -> DataValue(location.reason, isError = true)
                    else -> DataValue("Kein Standort", isError = true)
                }
            }
            DataRow(Icons.Outlined.PhotoCamera, "Foto") {
                DataValue(if (photo != null) "Aufgenommen" else "Kein Foto", strong = photo != null)
            }

            photo?.let {
                Image(
                    bitmap = it.asImageBitmap(),
                    contentDescription = "Aufgenommenes Foto",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .padding(top = 12.dp)
                        .fillMaxWidth()
                        .heightIn(max = 220.dp)
                        .clip(RoundedCornerShape(16.dp)),
                )
            }
        }
    }
}

@Composable
private fun DataRow(icon: ImageVector, label: String, value: @Composable () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(16.dp))
        Text(
            label,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.width(110.dp),
        )
        Column(Modifier.weight(1f)) { value() }
    }
}

@Composable
private fun DataValue(text: String, isError: Boolean = false, strong: Boolean = false) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = if (strong) FontWeight.Medium else FontWeight.Normal,
        color = when {
            isError -> MaterialTheme.colorScheme.error
            strong -> MaterialTheme.colorScheme.onSurface
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        },
        modifier = Modifier.padding(top = 2.dp),
    )
}

private fun formatCoordinates(latitude: Double, longitude: Double): String {
    val lat = String.format(Locale.GERMANY, "%.5f° %s", abs(latitude), if (latitude >= 0) "N" else "S")
    val lon = String.format(Locale.GERMANY, "%.5f° %s", abs(longitude), if (longitude >= 0) "O" else "W")
    return "$lat, $lon"
}
