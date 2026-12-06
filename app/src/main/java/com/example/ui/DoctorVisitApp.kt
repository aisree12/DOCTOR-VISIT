package com.example.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import android.content.pm.PackageManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.outlined.MedicalServices
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.SupportAgent
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.domain.model.BookingType
import com.example.domain.model.UserRole
import com.example.domain.model.DoctorLocationStatus
import com.example.ui.admin.AdminScreen
import com.example.ui.auth.StaffAuthGateScreen
import com.example.ui.components.ClinicSurfaceCard
import com.example.ui.components.DeveloperCreditFooter
import com.example.ui.components.DoctorVisitTopBar
import com.example.ui.components.LanguageSelectionDialog
import com.example.ui.components.NetworkAndSyncBanner
import com.example.ui.doctor.DoctorDashboardScreen
import com.example.ui.patient.BookingConfirmationScreen
import com.example.ui.patient.BookingWizardScreen
import com.example.ui.patient.DirectoryScreen
import com.example.ui.patient.LiveQueueScreen
import com.example.ui.patient.PatientHomeScreen
import com.example.ui.patient.QrScannerScreen
import com.example.ui.reception.ReceptionDashboardScreen
import com.example.ui.reception.ReceptionQrArrivalScreen
import com.example.ui.theme.DeepTeal
import com.example.ui.theme.DoctorVisitTheme
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SecondaryInk
import com.example.ui.theme.TealTint
import com.example.ui.theme.WarmIvory

object PatientRoutes {
    const val HOME = "patient_home"
    const val DIRECTORY = "patient_directory"
    const val BOOKING = "patient_booking"
    const val CONFIRMATION = "patient_confirmation"
    const val LIVE_QUEUE = "patient_live_queue"
    const val QR_SCANNER = "patient_qr_scanner"
}

private data class RoleNavItem(
    val role: UserRole,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

@Composable
fun DoctorVisitApp(
    viewModel: MainViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val licenseStatus by viewModel.licenseStatus.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var notificationPermissionRequested by remember { mutableStateOf(false) }
    val trialNotificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            licenseStatus?.let {
                TrialReminderNotifier.notifyIfDue(context, state.activeHospital?.id.orEmpty(), it)
            }
        }
    }
    LaunchedEffect(licenseStatus, state.activeHospital?.id) {
        val currentStatus = licenseStatus
        val clinicId = state.activeHospital?.id.orEmpty()
        if (currentStatus?.status == "TRIAL" && clinicId.isNotBlank()) {
            // Schedule background delivery while the app is closed. Every worker
            // revalidates against the licensing server before it can notify.
            TrialReminderScheduler.sync(context, clinicId, currentStatus)
            if (Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                if (!notificationPermissionRequested) {
                    notificationPermissionRequested = true
                    trialNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            } else {
                TrialReminderNotifier.notifyIfDue(context, clinicId, currentStatus)
            }
        } else if (clinicId.isNotBlank()) {
            TrialReminderScheduler.cancel(context, clinicId)
        }
    }
    val navController = rememberNavController()
    val strings = state.strings

    var showClinicSettings by remember { mutableStateOf(false) }
    var showReceptionQrVerifier by remember { mutableStateOf(false) }

    BackHandler(enabled = showClinicSettings && state.activeRole != UserRole.PATIENT) {
        showClinicSettings = false
    }

    // Simplified 3-role bottom/rail navigation: Patient, Doctor (Clinic Owner), Reception
    val navItems = listOf(
        RoleNavItem(
            role = UserRole.PATIENT,
            label = strings.rolePatient,
            selectedIcon = Icons.Filled.Person,
            unselectedIcon = Icons.Outlined.Person,
            testTag = "nav_role_patient"
        ),
        RoleNavItem(
            role = UserRole.DOCTOR,
            label = strings.roleDoctor,
            selectedIcon = Icons.Filled.MedicalServices,
            unselectedIcon = Icons.Outlined.MedicalServices,
            testTag = "nav_role_doctor"
        ),
        RoleNavItem(
            role = UserRole.RECEPTIONIST,
            label = strings.roleReception,
            selectedIcon = Icons.Filled.SupportAgent,
            unselectedIcon = Icons.Outlined.SupportAgent,
            testTag = "nav_role_reception"
        )
    )

    val effectiveTabRole = if (state.activeRole == UserRole.ADMIN) UserRole.DOCTOR else state.activeRole

    DoctorVisitTheme(language = state.language) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 640.dp

            Scaffold(
                containerColor = WarmIvory,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                topBar = {
                    DoctorVisitTopBar(
                        strings = strings,
                        currentLanguage = state.language,
                        onLanguageClick = viewModel::openLanguagePicker,
                        modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars)
                    )
                },
                bottomBar = {
                    if (!useRail) {
                        Column(modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)) {
                            DeveloperCreditFooter(creditText = strings.developerCredit)
                            NavigationBar(
                                containerColor = PureWhite,
                                tonalElevation = 0.dp
                            ) {
                                navItems.forEach { item ->
                                    val selected = effectiveTabRole == item.role
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = {
                                            showClinicSettings = false
                                            viewModel.setActiveRole(item.role)
                                        },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                                contentDescription = item.label
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = item.label,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        },
                                        modifier = Modifier.testTag(item.testTag),
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = DeepTeal,
                                            selectedTextColor = DeepTeal,
                                            indicatorColor = TealTint,
                                            unselectedIconColor = SecondaryInk,
                                            unselectedTextColor = SecondaryInk
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useRail) {
                        NavigationRail(
                            containerColor = PureWhite,
                            modifier = Modifier
                                .fillMaxHeight()
                                .windowInsetsPadding(WindowInsets.navigationBars)
                        ) {
                            Spacer(modifier = Modifier.weight(0.1f))
                            navItems.forEach { item ->
                                val selected = effectiveTabRole == item.role
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = {
                                        showClinicSettings = false
                                        viewModel.setActiveRole(item.role)
                                    },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                            contentDescription = item.label
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = item.label,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    modifier = Modifier.testTag(item.testTag),
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = DeepTeal,
                                        selectedTextColor = DeepTeal,
                                        indicatorColor = TealTint,
                                        unselectedIconColor = SecondaryInk,
                                        unselectedTextColor = SecondaryInk
                                    )
                                )
                            }
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    ) {
                        NetworkAndSyncBanner(
                            isOnline = state.isOnline,
                            pendingDraftCount = state.pendingBookingDrafts.size,
                            strings = strings,
                            onRetrySync = viewModel::retryPendingBookingDrafts
                        )
                        if (licenseStatus != null) {
                            val license = licenseStatus!!
                            val expiryText = license.expiresAt?.take(10) ?: "date unavailable"
                            Surface(
                                color = if (license.isActive) TealTint else MaterialTheme.colorScheme.errorContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = when (license.status) {
                                        "PAID" -> "Licence active"
                                        "TRIAL" -> "Free trial: ${license.daysRemaining} day(s) remaining · Expires $expiryText"
                                        "EXPIRED" -> "Trial expired · Contact SVANAM SOFTS to renew"
                                        "SUSPENDED" -> "Licence suspended · Contact SVANAM SOFTS"
                                        else -> "Licence status: ${license.status}"
                                    },
                                    color = if (license.isActive) DeepTeal else MaterialTheme.colorScheme.onErrorContainer,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                                )
                            }
                        }
                        if (!state.backendConfigured) {
                            Surface(
                                color = TealTint,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = when (state.language) {
                                        com.example.domain.model.AppLanguage.KANNADA -> "ಡೆಮೊ ಮೋಡ್: ಬ್ಯಾಕ್‌ಎಂಡ್ URL ಹೊಂದಿಸಲಾಗಿಲ್ಲ. ನೈಜ ರೋಗಿಗಳ ಮಾಹಿತಿಯನ್ನು ನಮೂದಿಸಬೇಡಿ."
                                        com.example.domain.model.AppLanguage.HINDI -> "डेमो मोड: बैकएंड URL सेट नहीं है। वास्तविक मरीजों का डेटा दर्ज न करें।"
                                        else -> "DEMO MODE: Backend URL is not configured. Do not enter real patient records."
                                    },
                                    color = DeepTeal,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                                )
                            }
                        }
                        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            val session = state.staffSession
                            val sameHospitalSession = session?.takeIf {
                                state.activeHospital == null || it.hospitalId == state.activeHospital?.id
                            }

                            when (effectiveTabRole) {
                                UserRole.PATIENT -> {
                                    NavHost(
                                        navController = navController,
                                        startDestination = PatientRoutes.HOME
                                    ) {
                                        composable(PatientRoutes.HOME) {
                                            PatientHomeScreen(
                                                strings = strings,
                                                hospital = state.activeHospital,
                                                doctor = state.activeDoctor,
                                                hospitalCount = state.hospitals.size,
                                                onFindHospital = { navController.navigate(PatientRoutes.DIRECTORY) },
                                                onBookAppointment = { navController.navigate(PatientRoutes.BOOKING) },
                                                onMyBookingLiveQueue = { navController.navigate(PatientRoutes.LIVE_QUEUE) },
                                                onScanQr = { navController.navigate(PatientRoutes.QR_SCANNER) }
                                            )
                                        }
                                        composable(PatientRoutes.DIRECTORY) {
                                            DirectoryScreen(
                                                strings = strings,
                                                hospitals = state.hospitals,
                                                doctors = state.doctors,
                                                onSelectAndBook = { hosp ->
                                                    viewModel.selectHospital(hosp.id)
                                                    navController.navigate(PatientRoutes.BOOKING)
                                                },
                                                onBack = { navController.popBackStack() }
                                            )
                                        }
                                        composable(PatientRoutes.BOOKING) {
                                            BookingWizardScreen(
                                                strings = strings,
                                                hospitals = state.hospitals,
                                                doctors = state.doctors,
                                                activeHospital = state.activeHospital,
                                                activeDateIso = state.activeDateIso,
                                                existingAppointments = state.activeAppointments,
                                                onSelectHospital = viewModel::selectHospital,
                                                onSubmitBookingAsync = { hId, dId, date, window, name, mobile, owner, village, payToken, paymentAmount, onRes ->
                                                    viewModel.submitBookingAsync(
                                                        hospitalId = hId,
                                                        doctorId = dId,
                                                        dateIso = date,
                                                        arrivalWindow = window,
                                                        patientName = name,
                                                        mobileNumber = mobile,
                                                        phoneOwner = owner,
                                                        villagePlace = village,
                                                        bookingType = BookingType.ONLINE_PATIENT,
                                                        payTokenNowViaUpi = payToken,
                                                        bookingPaymentRupees = paymentAmount,
                                                        onResult = onRes
                                                    )
                                                },
                                                onBookingConfirmed = {
                                                    navController.navigate(PatientRoutes.CONFIRMATION) {
                                                        popUpTo(PatientRoutes.HOME)
                                                    }
                                                },
                                                onBack = { navController.popBackStack() }
                                            )
                                        }
                                        composable(PatientRoutes.CONFIRMATION) {
                                            val appt = state.latestConfirmedAppointment
                                            val hosp = state.hospitals.firstOrNull { it.id == appt?.hospitalId } ?: state.activeHospital
                                            val doc = state.doctors.firstOrNull { it.id == appt?.doctorId } ?: state.activeDoctor
                                            if (appt != null && hosp != null && doc != null) {
                                                BookingConfirmationScreen(
                                                    strings = strings,
                                                    appointment = appt,
                                                    hospital = hosp,
                                                    doctor = doc,
                                                    onTrackLiveQueue = {
                                                        navController.navigate(PatientRoutes.LIVE_QUEUE)
                                                    },
                                                    onBackToHome = {
                                                        navController.popBackStack(PatientRoutes.HOME, inclusive = false)
                                                    }
                                                )
                                            } else {
                                                Column(
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .padding(24.dp),
                                                    verticalArrangement = Arrangement.Center,
                                                    horizontalAlignment = Alignment.CenterHorizontally
                                                ) {
                                                    ClinicSurfaceCard {
                                                        Text(
                                                            text = strings.noBookingsFound,
                                                            style = MaterialTheme.typography.titleMedium,
                                                            color = DeepTeal
                                                        )
                                                        Spacer(modifier = Modifier.height(12.dp))
                                                        Button(
                                                            onClick = {
                                                                navController.popBackStack(PatientRoutes.HOME, inclusive = false)
                                                            },
                                                            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
                                                            colors = ButtonDefaults.buttonColors(containerColor = DeepTeal)
                                                        ) {
                                                            Text(strings.backToHomeBtn)
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                        composable(PatientRoutes.LIVE_QUEUE) {
                                            LiveQueueScreen(
                                                strings = strings,
                                                hospital = state.activeHospital,
                                                doctor = state.activeDoctor,
                                                appointments = state.activeAppointments,
                                                initialHighlightedRef = state.latestConfirmedAppointment?.bookingRef,
                                                voiceAlertsEnabled = state.voiceAlertsEnabled,
                                                onToggleVoiceAlerts = viewModel::setVoiceAlertsEnabled,
                                                onTriggerAppointmentAlert = viewModel::triggerAlertForAppointment,
                                                onAcknowledgeAlert = viewModel::acknowledgeAlert,
                                                onSearch = viewModel::findBookingsByQuery,
                                                onRefreshQueue = viewModel::refreshLiveQueue,
                                                onViewReceipt = { appt ->
                                                    viewModel.selectAppointmentForReceipt(appt)
                                                    navController.navigate(PatientRoutes.CONFIRMATION)
                                                },
                                                onBack = { navController.popBackStack() }
                                            )
                                        }
                                        composable(PatientRoutes.QR_SCANNER) {
                                            QrScannerScreen(
                                                strings = strings,
                                                pilotHospitalQrPayload = state.activeHospital?.qrPayload.orEmpty(),
                                                onResolveQr = viewModel::resolveQrPayloadAsync,
                                                onHospitalMatched = {
                                                    navController.navigate(PatientRoutes.BOOKING) {
                                                        popUpTo(PatientRoutes.HOME)
                                                    }
                                                },
                                                onBookingMatched = { appt ->
                                                    viewModel.selectAppointmentForReceipt(appt)
                                                    navController.navigate(PatientRoutes.CONFIRMATION) {
                                                        popUpTo(PatientRoutes.HOME)
                                                    }
                                                },
                                                onBack = { navController.popBackStack() }
                                            )
                                        }
                                    }
                                }

                                UserRole.DOCTOR -> {
                                    val allowed = sameHospitalSession != null &&
                                        (sameHospitalSession.role == UserRole.DOCTOR || sameHospitalSession.role == UserRole.ADMIN)
                                    if (!allowed) {
                                        StaffAuthGateScreen(
                                            strings = strings,
                                            hospital = state.activeHospital,
                                            requestedRole = UserRole.DOCTOR,
                                            staffSession = sameHospitalSession,
                                            adminClaimRequired = state.adminClaimRequired,
                                            authBusy = state.authBusy,
                                            authError = state.authError,
                                            onRegisterClinic = viewModel::registerClinic,
                                            onLogin = viewModel::loginStaff,
                                            onLogout = {
                                                showClinicSettings = false
                                                viewModel.logoutStaff()
                                            }
                                        )
                                    } else {
                                        DoctorDashboardScreen(
                                            strings = strings,
                                            hospital = state.activeHospital,
                                            doctor = state.activeDoctor,
                                            activeDateIso = state.activeDateIso,
                                            appointments = state.activeAppointments,
                                            signedInStaffName = sameHospitalSession.fullName,
                                            bannerMessage = state.bannerMessage,
                                            queueAlertLogs = state.queueAlertLogs,
                                            onDismissBanner = viewModel::clearBannerMessage,
                                            onLogout = {
                                                showClinicSettings = false
                                                viewModel.logoutStaff()
                                            },
                                            onQuickAddPatient = { type, name, mobile, village, owner, window, override ->
                                                val hosp = state.activeHospital
                                                val doc = state.activeDoctor
                                                if (hosp == null || doc == null) {
                                                    Result.failure(IllegalStateException("Missing clinic"))
                                                } else {
                                                    viewModel.createBooking(
                                                        hospitalId = hosp.id,
                                                        doctorId = doc.id,
                                                        dateIso = state.activeDateIso,
                                                        arrivalWindow = window,
                                                        patientName = name,
                                                        mobileNumber = mobile,
                                                        phoneOwner = owner,
                                                        villagePlace = village,
                                                        bookingType = type,
                                                        payTokenNowViaUpi = false,
                                                        notes = "Added by doctor",
                                                        staffOverride = override
                                                    )
                                                }
                                            },
                                            onStartConsultation = { id -> viewModel.startConsultation(id) },
                                            onCompleteConsultation = { id -> viewModel.completeConsultation(id) },
                                            onMarkAbsent = viewModel::markAbsent,
                                            onMarkPatientReturnedPriority = viewModel::markPatientReturnedPriority,
                                            onToggleEmergency = viewModel::toggleEmergencyPriority,
                                            onUpdateQueueAndTiming = { id, q, timing ->
                                                viewModel.updateAppointmentQueueAndTiming(id, q, timing, UserRole.DOCTOR)
                                            },
                                            onRetryPendingAlerts = viewModel::retryPendingAlerts,
                                            onUpdateLocationStatus = { loc ->
                                                viewModel.updateDoctorLocationStatus(loc, UserRole.DOCTOR)
                                            },
                                            onUpdateChamberStatus = { ch, delay ->
                                                viewModel.updateDoctorChamberStatus(ch, delay, UserRole.DOCTOR)
                                            },
                                            onAddBreak = { mins -> viewModel.addBreak(mins, UserRole.DOCTOR) },
                                            onResumeEarly = { viewModel.resumeEarly(UserRole.DOCTOR) },
                                            onExtendHours = { mins -> viewModel.extendHours(mins, UserRole.DOCTOR) },
                                            onSetFutureLocation = viewModel::setFutureLocationStatus,
                                            onSetScheduleVisibility = { start, end, vis, holiday, loc, reason ->
                                                viewModel.setScheduleVisibility(start, end, vis, holiday, loc, reason, UserRole.DOCTOR)
                                            },
                                            onTogglePublishPhone = viewModel::togglePublishDoctorPhone
                                        )
                                    }
                                }

                                UserRole.RECEPTIONIST -> {
                                    // Doctor is clinic owner and can also access Reception counter directly
                                    val allowed = sameHospitalSession != null &&
                                        (sameHospitalSession.role == UserRole.RECEPTIONIST ||
                                            sameHospitalSession.role == UserRole.ADMIN ||
                                            sameHospitalSession.role == UserRole.DOCTOR)
                                    if (!allowed) {
                                        StaffAuthGateScreen(
                                            strings = strings,
                                            hospital = state.activeHospital,
                                            requestedRole = UserRole.RECEPTIONIST,
                                            staffSession = sameHospitalSession,
                                            adminClaimRequired = state.adminClaimRequired,
                                            authBusy = state.authBusy,
                                            authError = state.authError,
                                            onRegisterClinic = viewModel::registerClinic,
                                            onLogin = viewModel::loginStaff,
                                            onLogout = {
                                                showClinicSettings = false
                                                viewModel.logoutStaff()
                                            }
                                        )
                                    } else {
                                        val liveStaff = state.staffMembers.firstOrNull { it.id == sameHospitalSession.staffId }
                                        val isOwnerRole = sameHospitalSession.role == UserRole.DOCTOR || sameHospitalSession.role == UserRole.ADMIN
                                        val canUpdateStatus = isOwnerRole || (liveStaff?.canUpdateDoctorStatus ?: sameHospitalSession.canUpdateDoctorStatus)
                                        val canVerify = isOwnerRole || (liveStaff?.canVerifyUpi ?: sameHospitalSession.canVerifyUpi)
                                        val canClose = isOwnerRole || (liveStaff?.canCloseRegister ?: sameHospitalSession.canCloseRegister)
                                        val hasFullAuthority = isOwnerRole || (canUpdateStatus && canVerify && canClose)

                                        if (showReceptionQrVerifier) {
                                            ReceptionQrArrivalScreen(
                                                strings = strings,
                                                pilotHospitalQrPayload = state.activeHospital?.qrPayload.orEmpty(),
                                                onResolveQr = viewModel::resolveQrPayloadAsync,
                                                onConfirmArrival = viewModel::confirmStaffQrArrivalAsync,
                                                onBack = { showReceptionQrVerifier = false }
                                            )
                                        } else if (showClinicSettings && hasFullAuthority) {
                                            AdminScreen(
                                                strings = strings,
                                                currentLanguage = state.language,
                                                hospital = state.activeHospital,
                                                doctor = state.activeDoctor,
                                                staffMembers = state.staffMembers,
                                                savedRegisters = state.savedRegisters,
                                                signedInStaffName = sameHospitalSession.fullName,
                                                usageMetrics = state.usageMetrics,
                                                pendingDriveUploads = state.pendingDriveUploads,
                                                driveConnectInfo = state.driveConnectInfo,
                                                onBack = { showClinicSettings = false },
                                                onLogout = {
                                                    showClinicSettings = false
                                                    viewModel.logoutStaff()
                                                },
                                                onSaveHospital = viewModel::saveHospitalConfig,
                                                onUpdateDoctor = viewModel::updateDoctorProfile,
                                                onToggleStaffPermission = viewModel::toggleStaffPermission,
                                                onGrantFullAuthority = viewModel::grantReceptionFullAuthority,
                                                onCreateStaffAccount = viewModel::createStaffAccount,
                                                onConnectGoogleDrive = viewModel::loadDriveConnectInfo,
                                                onDisconnectDrive = viewModel::disconnectDrive,
                                                onRetryDriveBackups = viewModel::retryPendingDriveUploads,
                                                onRefreshUsage = viewModel::refreshUsageMetrics,
                                                onOpenLanguagePicker = viewModel::openLanguagePicker
                                            )
                                        } else {
                                            ReceptionDashboardScreen(
                                                strings = strings,
                                                hospital = state.activeHospital,
                                                doctor = state.activeDoctor,
                                                activeDateIso = state.activeDateIso,
                                                appointments = state.activeAppointments,
                                                dailySummary = state.dailySummary,
                                                staffMembers = state.staffMembers,
                                                auditLogs = state.auditLogs,
                                                closingDialogState = state.closingDialogState,
                                                bannerMessage = state.bannerMessage,
                                                signedInStaffName = sameHospitalSession.fullName,
                                                canUpdateDoctorStatus = canUpdateStatus,
                                                canVerifyUpi = canVerify,
                                                canCloseRegister = canClose,
                                                hasFullClinicAuthority = hasFullAuthority,
                                                onMarkSundayWorkingDay = if (canUpdateStatus) {
                                                    {
                                                        viewModel.setScheduleVisibility(
                                                            state.activeDateIso,
                                                            state.activeDateIso,
                                                            true,
                                                            false,
                                                            state.activeDoctor?.futureLocationOverrides
                                                                ?.firstOrNull { it.dateIso == state.activeDateIso }?.locationStatus
                                                                ?: state.activeDoctor?.locationStatus
                                                                ?: DoctorLocationStatus.NOT_CONFIRMED,
                                                            "Receptionist marked Sunday as working",
                                                            UserRole.RECEPTIONIST
                                                        )
                                                    }
                                                } else null,
                                                clinicClosedToday = state.activeDoctor?.blockedReason
                                                    ?.contains("Clinic closed by receptionist", ignoreCase = true) == true,
                                                onToggleClinicOpen = if (canUpdateStatus) {
                                                    {
                                                        val closed = state.activeDoctor?.blockedReason
                                                            ?.contains("Clinic closed by receptionist", ignoreCase = true) == true
                                                        viewModel.setScheduleVisibility(
                                                            state.activeDateIso,
                                                            state.activeDateIso,
                                                            closed,
                                                            !closed,
                                                            state.activeDoctor?.futureLocationOverrides
                                                                ?.firstOrNull { it.dateIso == state.activeDateIso }?.locationStatus
                                                                ?: state.activeDoctor?.locationStatus
                                                                ?: DoctorLocationStatus.NOT_CONFIRMED,
                                                            if (closed) "" else "Clinic closed by receptionist",
                                                            UserRole.RECEPTIONIST
                                                        )
                                                    }
                                                } else null,
                                                onOpenClinicSettings = if (hasFullAuthority) {
                                                    {
                                                        viewModel.refreshUsageMetrics()
                                                        showClinicSettings = true
                                                    }
                                                } else null,
                                                onLogout = {
                                                    showClinicSettings = false
                                                    viewModel.logoutStaff()
                                                },
                                                onRegisterPatient = { type, name, mobile, village, owner, window, override ->
                                                    val hosp = state.activeHospital
                                                    val doc = state.activeDoctor
                                                    if (hosp == null || doc == null) {
                                                        Result.failure(IllegalStateException("Missing clinic"))
                                                    } else {
                                                        viewModel.createBooking(
                                                            hospitalId = hosp.id,
                                                            doctorId = doc.id,
                                                            dateIso = state.activeDateIso,
                                                            arrivalWindow = window,
                                                            patientName = name,
                                                            mobileNumber = mobile,
                                                            phoneOwner = owner,
                                                            villagePlace = village,
                                                            bookingType = type,
                                                            payTokenNowViaUpi = false,
                                                            notes = if (type == BookingType.WALK_IN) "Walk-in at reception" else "Booked at reception",
                                                            staffOverride = override
                                                        )
                                                    }
                                                },
                                                onCollectCash = viewModel::collectCashFull,
                                                onSubmitUpiRef = viewModel::submitUpiTransactionRef,
                                                onVerifyUpi = viewModel::verifyUpiPayment,
                                                onMarkBalanceDue = viewModel::markBalanceDue,
                                                onRefundPayment = viewModel::refundPayment,
                                                onStartConsult = { id -> viewModel.startConsultation(id) },
                                                onCompleteConsult = { id -> viewModel.completeConsultation(id) },
                                                 onMarkPatientReturnedPriority = viewModel::markPatientReturnedPriority,
                                                onUpdateQueueAndTiming = { id, q, timing ->
                                                    viewModel.updateAppointmentQueueAndTiming(id, q, timing, UserRole.RECEPTIONIST)
                                                },
                                                onUpdateChamberStatus = { ch ->
                                                    viewModel.updateDoctorChamberStatus(ch, 15, UserRole.RECEPTIONIST)
                                                },
                                                onOpenQrVerifier = {
                                                    // Keep the receptionist session active while verifying and checking in the patient.
                                                    viewModel.refreshLiveQueue()
                                                    showReceptionQrVerifier = true
                                                },
                                                onViewReceipt = { appt ->
                                                    viewModel.selectAppointmentForReceipt(appt)
                                                    viewModel.setActiveRole(UserRole.PATIENT)
                                                    navController.navigate(PatientRoutes.CONFIRMATION)
                                                },
                                                onInitiateCloseRegister = { receptionistName ->
                                                    viewModel.initiateCloseTodayRegister(context, receptionistName)
                                                },
                                                onConfirmStartFreshTomorrow = viewModel::confirmStartFreshTomorrow,
                                                onDismissClosingDialog = viewModel::dismissClosingDialog,
                                                onDismissBanner = viewModel::clearBannerMessage
                                            )
                                        }
                                    }
                                }

                                UserRole.ADMIN -> Unit
                            }
                        }

                        if (useRail) {
                            DeveloperCreditFooter(
                                creditText = strings.developerCredit,
                                modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
                            )
                        }
                    }
                }
            }

            if (state.showLanguagePicker) {
                LanguageSelectionDialog(
                    currentLanguage = state.language,
                    strings = strings,
                    onSelectLanguage = viewModel::setLanguage,
                    onDismiss = viewModel::closeLanguagePicker
                )
            }
        }
    }
}
