package com.example.ui.patient

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.domain.logic.QueueCalculator
import com.example.domain.model.AlertDeliveryStatus
import com.example.domain.model.Appointment
import com.example.domain.model.Doctor
import com.example.domain.model.Hospital
import com.example.domain.model.QueueStatus
import com.example.i18n.AppStrings
import com.example.notifications.AlertPlaybackResult
import com.example.notifications.QueueAlertNotifier
import com.example.ui.MainViewModel
import com.example.ui.components.ClinicSurfaceCard
import com.example.ui.components.DoctorStatusSummaryRow
import com.example.ui.components.WarningBanner
import com.example.ui.theme.AmberTint
import com.example.ui.theme.DarkCharcoal
import com.example.ui.theme.DeepTeal
import com.example.ui.theme.DelayAmber
import com.example.ui.theme.MutedSage
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SageTint
import com.example.ui.theme.SecondaryInk
import com.example.ui.theme.SubtleDivider
import com.example.ui.theme.TealTint
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.google.zxing.BinaryBitmap
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import java.util.concurrent.Executors

@Composable
fun DirectoryScreen(
    strings: AppStrings,
    hospitals: List<Hospital>,
    doctors: List<Doctor>,
    onSelectAndBook: (Hospital) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    var searchQuery by remember { mutableStateOf("") }

    val filtered = remember(hospitals, doctors, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isBlank()) hospitals
        else hospitals.filter { hosp ->
            val doc = doctors.firstOrNull { it.hospitalId == hosp.id }
            hosp.name.lowercase().contains(q) ||
                hosp.branchPlace.lowercase().contains(q) ||
                (doc?.name?.lowercase()?.contains(q) == true) ||
                (doc?.speciality?.lowercase()?.contains(q) == true)
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item {
            Column(
                modifier = Modifier.widthIn(max = 720.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("directory_back_btn")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.backLabel, tint = DeepTeal)
                    }
                    Text(strings.findHospitalDoctor, style = MaterialTheme.typography.titleLarge, color = DeepTeal)
                }

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text(strings.searchHospitalHint) },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("directory_search_input")
                )

                filtered.forEach { hosp ->
                    val doc = doctors.firstOrNull { it.hospitalId == hosp.id }
                    ClinicSurfaceCard {
                        Text(hosp.name, style = MaterialTheme.typography.titleMedium, color = DeepTeal, fontWeight = FontWeight.SemiBold)
                        Text(hosp.address, style = MaterialTheme.typography.bodySmall, color = SecondaryInk)
                        if (doc != null) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text("${doc.name} • ${doc.speciality}", style = MaterialTheme.typography.bodyMedium, color = DarkCharcoal)
                            Text("${strings.consultationFeeLabel}: ₹${hosp.consultationFee}", style = MaterialTheme.typography.labelLarge, color = MutedSage)
                            Spacer(modifier = Modifier.height(8.dp))
                            DoctorStatusSummaryRow(
                                locationStatus = doc.locationStatus,
                                chamberStatus = doc.chamberStatus,
                                strings = strings
                            )
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(
                            onClick = { onSelectAndBook(hosp) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("directory_book_${hosp.id}"),
                            colors = ButtonDefaults.buttonColors(containerColor = DeepTeal)
                        ) {
                            Text(strings.bookAppointment)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun LiveQueueScreen(
    strings: AppStrings,
    hospital: Hospital?,
    doctor: Doctor?,
    appointments: List<Appointment>,
    initialHighlightedRef: String?,
    voiceAlertsEnabled: Boolean = true,
    onToggleVoiceAlerts: (Boolean) -> Unit = {},
    onTriggerAppointmentAlert: (Appointment, Boolean) -> AlertPlaybackResult? = { _, _ -> null },
    onAcknowledgeAlert: (String, String) -> Unit = { _, _ -> },
    onSearch: (String) -> List<Appointment>,
    onRefreshQueue: () -> Unit,
    onViewReceipt: (Appointment) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    var query by remember(initialHighlightedRef) { mutableStateOf(initialHighlightedRef.orEmpty()) }
    var matchedBookings by remember(appointments, query) {
        mutableStateOf(
            if (query.isNotBlank()) onSearch(query) else emptyList()
        )
    }

    var notificationGranted by remember {
        mutableStateOf(QueueAlertNotifier.hasNotificationPermission(context))
    }
    var notificationDeniedExplicitly by remember { mutableStateOf(false) }
    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        notificationGranted = granted
        notificationDeniedExplicitly = !granted
    }

    LaunchedEffect(query) {
        while (true) {
            delay(15_000)
            if (query.trim().length >= 3) onRefreshQueue()
        }
    }

    LaunchedEffect(matchedBookings) {
        matchedBookings.forEach { appt ->
            if (appt.alertStatus == AlertDeliveryStatus.SENT ||
                appt.alertStatus == AlertDeliveryStatus.QUEUED_RETRY
            ) {
                onTriggerAppointmentAlert(appt, false)
            }
        }
    }

    val currentServing = appointments.firstOrNull { it.status == QueueStatus.IN_CONSULTATION }
    val waitingCount = appointments.count { it.status == QueueStatus.WAITING }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item {
            Column(
                modifier = Modifier.widthIn(max = 720.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("queue_back_btn")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.backLabel, tint = DeepTeal)
                    }
                    Text(strings.myBookingLiveQueue, style = MaterialTheme.typography.titleLarge, color = DeepTeal)
                }

                // Live Clinic Pulse Banner
                ClinicSurfaceCard(containerColor = TealTint) {
                    if (hospital != null && doctor != null) {
                        Text("${hospital.name} • ${doctor.name}", style = MaterialTheme.typography.titleSmall, color = DeepTeal)
                        Spacer(modifier = Modifier.height(6.dp))
                        DoctorStatusSummaryRow(doctor.locationStatus, doctor.chamberStatus, strings)
                        Spacer(modifier = Modifier.height(10.dp))
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(strings.nowServingLabel, style = MaterialTheme.typography.labelMedium, color = SecondaryInk)
                            Text(
                                text = currentServing?.let { "Q-${it.queueNumber}" } ?: "-",
                                fontSize = 28.sp,
                                fontWeight = FontWeight.Bold,
                                color = DeepTeal
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(strings.waitingCountLabel, style = MaterialTheme.typography.labelMedium, color = SecondaryInk)
                            Text(
                                text = "$waitingCount",
                                fontSize = 28.sp,
                                fontWeight = FontWeight.Bold,
                                color = MutedSage
                            )
                        }
                    }
                }

                // Lookup Box
                ClinicSurfaceCard {
                    OutlinedTextField(
                        value = query,
                        onValueChange = {
                            query = it
                            matchedBookings = onSearch(it)
                        },
                        label = { Text(strings.enterRefOrMobileHint) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("queue_lookup_input")
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = { matchedBookings = onSearch(query) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("queue_search_btn"),
                        colors = ButtonDefaults.buttonColors(containerColor = DeepTeal)
                    ) {
                        Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.searchBookingBtn)
                    }
                }

                // Kannada Voice & Notification Preferences
                ClinicSurfaceCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Filled.VolumeUp, contentDescription = null, tint = DeepTeal, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = strings.voiceAlertsToggleLabel,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = DeepTeal
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = voiceAlertsEnabled,
                            onCheckedChange = onToggleVoiceAlerts,
                            modifier = Modifier.testTag("switch_voice_alerts")
                        )
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !notificationGranted) {
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = {
                                notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("btn_enable_queue_notifications")
                        ) {
                            Icon(Icons.Filled.NotificationsActive, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.enableNotificationsBtn)
                        }
                    }
                    if (notificationDeniedExplicitly && !notificationGranted) {
                        Spacer(modifier = Modifier.height(8.dp))
                        WarningBanner(message = strings.notificationDeniedBanner, isError = false)
                    }
                }

                if (query.isBlank()) {
                    ClinicSurfaceCard {
                        Text(strings.enterRefOrMobileHint, style = MaterialTheme.typography.bodyMedium, color = SecondaryInk)
                    }
                } else if (matchedBookings.isEmpty()) {
                    ClinicSurfaceCard {
                        Text(strings.noBookingsFound, style = MaterialTheme.typography.bodyMedium, color = SecondaryInk)
                    }
                } else {
                    matchedBookings.forEach { appt ->
                        val ahead = appointments.count {
                            it.status == QueueStatus.WAITING &&
                                (it.queueNumber < appt.queueNumber || (it.isEmergencyPriority && !appt.isEmergencyPriority))
                        }
                        ClinicSurfaceCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(appt.patientName, style = MaterialTheme.typography.titleMedium, color = DeepTeal, fontWeight = FontWeight.Bold)
                                    Text(
                                        text = "${strings.fullMobileLabel}: ${appt.mobileNumber} • ${appt.villagePlace}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = DarkCharcoal
                                    )
                                    Text(appt.bookingRef, style = MaterialTheme.typography.bodySmall, color = SecondaryInk)
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Surface(color = SageTint, shape = RoundedCornerShape(10.dp)) {
                                    Text(
                                        text = "Q-${appt.queueNumber}",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MutedSage,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                    )
                                }
                            }
                            val issuedTiming = appt.issuedTimingDisplay
                                .ifBlank { appt.sessionName.ifBlank { hospital?.activeSessionName.orEmpty() } }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("${strings.queueStatusText(appt.status)} • ${strings.hospitalIssuedTimingLabel}: $issuedTiming", style = MaterialTheme.typography.bodyMedium)
                            if (appt.status == QueueStatus.WAITING) {
                                Text(
                                    text = "${strings.patientsAheadLabel}: $ahead • ${strings.estimatedConsultTimeLabel}: ~${QueueCalculator.formatMinutesToClock(appt.estimatedConsultMinutes)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = DeepTeal,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            if (appt.alertStatus != AlertDeliveryStatus.NONE) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Surface(
                                    color = AmberTint,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, DelayAmber.copy(alpha = 0.45f)),
                                    modifier = Modifier.fillMaxWidth().testTag("patient_alert_card_${appt.id}")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Filled.NotificationsActive, contentDescription = null, tint = DelayAmber, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = strings.alertStatusText(appt.alertStatus),
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.Bold,
                                                color = DelayAmber
                                            )
                                        }
                                        Text(
                                            text = strings.kannadaAlertMessageDisplay,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = DarkCharcoal
                                        )
                                        OutlinedButton(
                                            onClick = { onTriggerAppointmentAlert(appt, true) },
                                            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp)
                                        ) {
                                            Icon(Icons.Filled.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(strings.replayVoiceAlertBtn)
                                        }
                                        if (appt.alertStatus != AlertDeliveryStatus.DELIVERED) {
                                            Button(
                                                onClick = { onAcknowledgeAlert(appt.id, appt.alertedTurnKey) },
                                                modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
                                                colors = ButtonDefaults.buttonColors(containerColor = MutedSage)
                                            ) {
                                                Text(strings.acknowledgeAlertBtn)
                                            }
                                        }
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            OutlinedButton(
                                onClick = { onViewReceipt(appt) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 48.dp)
                            ) {
                                Text(strings.viewReceiptQrBtn)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun QrScannerScreen(
    strings: AppStrings,
    pilotHospitalQrPayload: String,
    onResolveQr: (String, (MainViewModel.QrResolutionResult, String?) -> Unit) -> Unit,
    onHospitalMatched: (Hospital) -> Unit,
    onBookingMatched: (Appointment) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    var manualInput by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var resolvingQr by remember { mutableStateOf(false) }
    val scannerScope = rememberCoroutineScope()

    fun handleScanned(code: String) {
        scannerScope.launch {
            if (resolvingQr) return@launch
            resolvingQr = true
            onResolveQr(code) { result, serverError ->
                scannerScope.launch {
                    resolvingQr = false
                    when (result) {
                        is MainViewModel.QrResolutionResult.HospitalFound -> {
                            errorMessage = null
                            onHospitalMatched(result.hospital)
                        }
                        is MainViewModel.QrResolutionResult.BookingFound -> {
                            errorMessage = null
                            onBookingMatched(result.appointment)
                        }
                        MainViewModel.QrResolutionResult.Invalid -> {
                            errorMessage = serverError ?: strings.invalidQrMessage
                        }
                    }
                }
            }
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isCompactPhone = maxWidth < 400.dp
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            item {
                Column(
                    modifier = Modifier.widthIn(max = 680.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("qr_back_btn")) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.backLabel, tint = DeepTeal)
                        }
                        Text(strings.scanHospitalQr, style = MaterialTheme.typography.titleLarge, color = DeepTeal)
                    }

                    ClinicSurfaceCard {
                        if (hasCameraPermission) {
                            CameraQrPreviewBox(
                                onCodeDetected = { detected -> handleScanned(detected) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(240.dp)
                                    .clip(RoundedCornerShape(12.dp))
                            )
                        } else {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(Icons.Filled.CameraAlt, contentDescription = null, tint = DeepTeal, modifier = Modifier.size(40.dp))
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(strings.cameraPermissionTitle, style = MaterialTheme.typography.titleMedium, color = DeepTeal)
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(strings.cameraPermissionBody, style = MaterialTheme.typography.bodySmall, color = SecondaryInk)
                                Spacer(modifier = Modifier.height(12.dp))
                                Button(
                                    onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("btn_grant_camera"),
                                    colors = ButtonDefaults.buttonColors(containerColor = DeepTeal)
                                ) {
                                    Text(strings.grantCameraPermissionBtn)
                                }
                            }
                        }
                    }

                    ClinicSurfaceCard {
                        OutlinedTextField(
                            value = manualInput,
                            onValueChange = {
                                manualInput = it
                                errorMessage = null
                            },
                            label = { Text(strings.manualQrCodeHint) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("input_manual_qr")
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        if (isCompactPhone) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { handleScanned(manualInput) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("btn_resolve_manual_qr"),
                                    colors = ButtonDefaults.buttonColors(containerColor = DeepTeal)
                                ) {
                                    Text(strings.resolveQrBtn)
                                }
                                OutlinedButton(
                                    onClick = { handleScanned(pilotHospitalQrPayload) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("btn_scan_demo_clinic_qr")
                                ) {
                                    Icon(Icons.Filled.QrCode2, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(strings.simulateClinicQrBtn)
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = { handleScanned(manualInput) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("btn_resolve_manual_qr"),
                                    colors = ButtonDefaults.buttonColors(containerColor = DeepTeal)
                                ) {
                                    Text(strings.resolveQrBtn)
                                }
                                OutlinedButton(
                                    onClick = { handleScanned(pilotHospitalQrPayload) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("btn_scan_demo_clinic_qr")
                                ) {
                                    Icon(Icons.Filled.QrCode2, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(strings.simulateClinicQrBtn)
                                }
                            }
                        }
                    }

                    if (errorMessage != null) {
                        WarningBanner(message = errorMessage!!, isError = true)
                    }
                }
            }
        }
    }
}

@Composable
private fun CameraQrPreviewBox(
    onCodeDetected: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val executor = remember { Executors.newSingleThreadExecutor() }
    val reader = remember { MultiFormatReader() }
    var lastDecoded by remember { mutableStateOf("") }

    DisposableEffect(Unit) {
        onDispose { executor.shutdown() }
    }

    Box(modifier = modifier) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                val previewView = PreviewView(ctx)
                val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                cameraProviderFuture.addListener({
                    try {
                        val cameraProvider = cameraProviderFuture.get()
                        val preview = Preview.Builder().build().also {
                            it.surfaceProvider = previewView.surfaceProvider
                        }
                        val analysis = ImageAnalysis.Builder()
                            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                            .build()
                            .also { imageAnalysis ->
                                imageAnalysis.setAnalyzer(executor) { imageProxy ->
                                    try {
                                        val plane = imageProxy.planes.firstOrNull()
                                        if (plane != null) {
                                            val buffer = plane.buffer
                                            val data = ByteArray(buffer.remaining())
                                            buffer.get(data)
                                            val source = PlanarYUVLuminanceSource(
                                                data,
                                                imageProxy.width,
                                                imageProxy.height,
                                                0,
                                                0,
                                                imageProxy.width,
                                                imageProxy.height,
                                                false
                                            )
                                            val bitmap = BinaryBitmap(HybridBinarizer(source))
                                            val result = reader.decodeWithState(bitmap)
                                            val text = result.text
                                            if (text.isNotBlank() && text != lastDecoded) {
                                                lastDecoded = text
                                                ContextCompat.getMainExecutor(context).execute {
                                                    onCodeDetected(text)
                                                }
                                            }
                                        }
                                    } catch (_: Exception) {
                                        // Frame did not contain a readable QR code
                                    } finally {
                                        reader.reset()
                                        imageProxy.close()
                                    }
                                }
                            }
                        cameraProvider.unbindAll()
                        cameraProvider.bindToLifecycle(
                            lifecycleOwner,
                            CameraSelector.DEFAULT_BACK_CAMERA,
                            preview,
                            analysis
                        )
                    } catch (_: Exception) {
                        // Camera may be unavailable in headless or emulator environments
                    }
                }, ContextCompat.getMainExecutor(ctx))
                previewView
            }
        )
    }
}
