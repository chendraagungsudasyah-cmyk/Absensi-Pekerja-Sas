package com.example.ui.viewmodel

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.config.AttendanceConfig
import com.example.data.model.*
import com.example.data.repository.AttendanceRepository
import com.example.data.util.AttendanceSessionResolver
import com.example.data.util.CsvParser
import com.example.data.util.SelfieProcessor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.*

data class AttendanceScreenUiState(
    val isLoggedIn: Boolean = false,
    val employeeId: String = "",
    val nama: String = "",
    val role: String = "Petugas",
    val profilePhotoBase64: String? = null,
    val sheetEmployees: List<SheetEmployee> = emptyList(),
    val siteLocations: List<SiteLocation> = emptyList(),
    val shiftSchedules: List<ShiftSchedule> = emptyList(),
    val matchedEmployee: SheetEmployee? = null,
    val loginInputId: String = "",
    val loginInputPassword: String = "",
    val loginError: String? = null,
    val isLoginLoading: Boolean = false,
    val currentTab: AppTab = AppTab.ATTENDANCE,
    val attendanceStep: AttendanceStep = AttendanceStep.HOME,
    val jenisAbsen: String = "Masuk",
    val shift: String = "pagi",
    val idLokasi: String = "",
    val lokasiKeterangan: String = "",
    val isRadiusExempt: Boolean = false,
    val maxRadiusMeter: Double = AttendanceConfig.MAX_RADIUS_METER,
    val isCheckingLocation: Boolean = false,
    val checkingJenisAbsen: String? = null,
    val radiusAlertMessage: String? = null,
    val gpsState: GpsUiState = GpsUiState.Loading,
    val capturedSelfie: CapturedSelfie? = null,
    val isSubmitting: Boolean = false,
    val feedback: SubmissionFeedback? = null,
    val runtimeConfig: RuntimeServerConfig = RuntimeServerConfig(),
    val isSyncing: Boolean = false,
    val syncMessage: String? = null,
    val attendanceHistory: List<AttendanceLogEntry> = emptyList(),
    val overtimeEntries: List<OvertimeEntry> = emptyList(),
    val leaveRequests: List<LeaveRequestEntry> = emptyList(),
    val vehiclePatrols: List<VehiclePatrolEntry> = emptyList(),
    val hasLocationPermission: Boolean = false,
    val hasCameraPermission: Boolean = false,
    val showHistoryDialog: Boolean = false
)

private data class AssignedSiteTarget(
    val idLokasi: String,
    val namaLokasi: String,
    val latitude: Double,
    val longitude: Double,
    val maxRadiusMeter: Double
)

class AttendanceViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = AttendanceRepository(application)
    private val prefs = repository.getPreferences()

    private val _uiState = MutableStateFlow(AttendanceScreenUiState())
    val uiState: StateFlow<AttendanceScreenUiState> = _uiState.asStateFlow()

    init {
        loadInitialData()
    }

    private fun loadInitialData() {
        viewModelScope.launch {
            val config = prefs.loadServerConfig()
            val savedId = prefs.employeeId
            val savedLoggedIn = prefs.isLoggedIn
            val savedName = prefs.employeeName
            val savedRole = prefs.employeeRole
            val savedShift = prefs.employeeShift
            val savedLocation = prefs.employeeLocation
            val savedLocationId = prefs.employeeLocationId
            val savedPhoto = if (savedId.isNotEmpty()) prefs.loadProfilePhoto(savedId) else prefs.profilePhotoBase64

            val employees = repository.loadInitialEmployees()
            val locations = repository.loadInitialLocations()
            val shiftSchedules = repository.loadInitialShiftSchedules()
            val history = repository.loadInitialAttendanceHistory()
            val overtime = prefs.loadOvertimeEntries()
            val leave = prefs.loadLeaveRequests()
            val patrol = prefs.loadVehiclePatrols()

            val matched = employees.find { it.idPegawai.equals(savedId, ignoreCase = true) }
            val effectiveName = if (savedName.isNotEmpty()) savedName else (matched?.nama ?: savedId)
            val effectiveRole = if (savedRole.isNotEmpty()) savedRole else (matched?.role ?: "Petugas")
            val effectiveIdLokasi = matched?.idLokasi?.ifEmpty { savedLocationId } ?: savedLocationId
            val effectiveLocation = resolveLocationNameFromId(
                idLokasi = effectiveIdLokasi,
                siteLocations = locations,
                matchedEmployee = matched,
                fallbackLocation = savedLocation
            )

            val userHistory = history.filter { it.idPegawai.equals(savedId, ignoreCase = true) }
            val currentShiftStatus = AttendanceSessionResolver.resolveCurrentStatus(userHistory)
            val activeOrTodayMasuk = currentShiftStatus.activeMasuk ?: currentShiftStatus.displayMasuk
            val savedMasukPair = prefs.loadLastMasukShift(savedId, activeOrTodayMasuk?.dateKey)
            val initialShift = if (activeOrTodayMasuk != null) {
                AttendanceSessionResolver.resolveClockOutShift(
                    openMasuk = activeOrTodayMasuk,
                    savedMasukShift = savedMasukPair?.first,
                    savedMasukDateKey = savedMasukPair?.second,
                    currentUiShift = savedShift,
                    defaultShift = matched?.defaultShift
                )
            } else {
                savedShift
            }
            if (currentShiftStatus.activeMasuk != null && currentShiftStatus.activeMasuk.shift.isNotBlank()) {
                prefs.saveLastMasukShift(savedId, currentShiftStatus.activeMasuk.dateKey, currentShiftStatus.activeMasuk.shift)
            }
            val selectedSchedule = shiftSchedules.find { it.idShift.equals(initialShift, ignoreCase = true) }
            val initialRadiusExempt = AttendanceConfig.isShiftRadiusExempt(effectiveRole, initialShift, selectedSchedule)
            val initialSite = resolveAssignedSite(
                employeeId = savedId,
                matchedEmployee = matched,
                idLokasi = effectiveIdLokasi,
                lokasiKeterangan = effectiveLocation,
                siteLocations = locations,
                sheetEmployees = employees,
                config = config
            )

            _uiState.update {
                it.copy(
                    isLoggedIn = savedLoggedIn,
                    employeeId = savedId,
                    nama = effectiveName,
                    role = effectiveRole,
                    shift = initialShift,
                    idLokasi = initialSite.idLokasi,
                    lokasiKeterangan = initialSite.namaLokasi.ifBlank { effectiveLocation },
                    profilePhotoBase64 = savedPhoto,
                    isRadiusExempt = initialRadiusExempt,
                    maxRadiusMeter = initialSite.maxRadiusMeter,
                    runtimeConfig = config,
                    sheetEmployees = employees,
                    siteLocations = locations,
                    shiftSchedules = shiftSchedules,
                    matchedEmployee = matched,
                    loginInputId = savedId,
                    attendanceHistory = history,
                    overtimeEntries = overtime,
                    leaveRequests = leave,
                    vehiclePatrols = patrol
                )
            }

            if (savedLoggedIn) {
                refreshLocation()
                syncEmployeesOnline()
                syncShiftSchedulesOnline()
                refreshAttendanceFromServer()
            } else if (config.googleSheetCsvUrl.isNotBlank()) {
                syncEmployeesOnline()
                syncShiftSchedulesOnline()
            }
        }
    }

    fun onLoginIdChange(id: String) {
        val clean = id.trim().uppercase()
        val matched = _uiState.value.sheetEmployees.find { it.idPegawai.uppercase() == clean }
        _uiState.update {
            it.copy(
                loginInputId = id,
                loginError = null,
                matchedEmployee = matched
            )
        }
    }

    fun onLoginPasswordChange(password: String) {
        _uiState.update {
            it.copy(
                loginInputPassword = password,
                loginError = null
            )
        }
    }

    fun login() {
        val id = _uiState.value.loginInputId.trim().uppercase()
        val pass = _uiState.value.loginInputPassword.trim()

        if (id.isEmpty()) {
            _uiState.update { it.copy(loginError = "ID Pegawai wajib diisi.") }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isLoginLoading = true, loginError = null) }

            // Fetch and verify employee data from Google Sheet URL setting
            val config = _uiState.value.runtimeConfig
            val syncRes = repository.syncEmployeesOnline(config.googleSheetCsvUrl, config.gasWebAppUrl)
            val employees = if (syncRes.isSuccess) {
                syncRes.getOrThrow()
            } else {
                _uiState.value.sheetEmployees.ifEmpty { repository.loadInitialEmployees() }
            }

            val matched = employees.find { it.idPegawai.uppercase() == id }

            if (matched == null) {
                _uiState.update {
                    it.copy(
                        isLoginLoading = false,
                        sheetEmployees = employees,
                        loginError = "ID Pegawai \"$id\" tidak terdaftar di Google Sheet."
                    )
                }
                return@launch
            }

            if (matched.password != null && matched.password.isNotEmpty()) {
                if (pass.isEmpty()) {
                    _uiState.update { it.copy(isLoginLoading = false, loginError = "Password wajib diisi.") }
                    return@launch
                }
                if (pass != matched.password) {
                    _uiState.update { it.copy(isLoginLoading = false, loginError = "Password tidak sesuai.") }
                    return@launch
                }
            }

            val locations = repository.loadInitialLocations()
            val shiftSchedules = repository.syncShiftSchedulesOnline(config.googleSheetCsvUrl, config.gasWebAppUrl)
                .getOrElse { repository.loadInitialShiftSchedules() }
            val effectiveName = matched.nama.ifEmpty { matched.idPegawai }
            val role = matched.role.ifEmpty { "Petugas" }
            val defaultUserShift = matched.defaultShift.ifEmpty {
                shiftSchedules.firstOrNull { it.matchesLocation(matched.idLokasi) }?.idShift ?: "pagi"
            }
            val currentHistory = _uiState.value.attendanceHistory.ifEmpty { repository.loadInitialAttendanceHistory() }
            val userLogs = currentHistory.filter { it.idPegawai.equals(matched.idPegawai, ignoreCase = true) }
            val shiftStatus = AttendanceSessionResolver.resolveCurrentStatus(userLogs)
            val activeMasuk = shiftStatus.activeMasuk
            val savedMasukPair = prefs.loadLastMasukShift(matched.idPegawai, activeMasuk?.dateKey)
            val shift = if (activeMasuk != null) {
                AttendanceSessionResolver.resolveClockOutShift(
                    openMasuk = activeMasuk,
                    savedMasukShift = savedMasukPair?.first,
                    savedMasukDateKey = savedMasukPair?.second,
                    currentUiShift = defaultUserShift,
                    defaultShift = defaultUserShift
                )
            } else {
                defaultUserShift
            }
            val selectedSchedule = shiftSchedules.find { it.idShift.equals(shift, ignoreCase = true) }
            val idLokasi = matched.idLokasi
            val location = resolveLocationNameFromId(
                idLokasi = idLokasi,
                siteLocations = locations,
                matchedEmployee = matched
            )

            val userPhoto = prefs.loadProfilePhoto(matched.idPegawai)
            prefs.isLoggedIn = true
            prefs.employeeId = matched.idPegawai
            prefs.employeeName = effectiveName
            prefs.employeeRole = role
            prefs.employeeShift = shift
            prefs.employeeLocationId = idLokasi
            prefs.employeeLocation = location
            prefs.profilePhotoBase64 = userPhoto

            val resolvedTarget = resolveAssignedSite(
                employeeId = matched.idPegawai,
                matchedEmployee = matched,
                idLokasi = idLokasi,
                lokasiKeterangan = location,
                siteLocations = locations,
                sheetEmployees = employees,
                config = config
            )

            _uiState.update {
                it.copy(
                    isLoggedIn = true,
                    isLoginLoading = false,
                    employeeId = matched.idPegawai,
                    nama = effectiveName,
                    role = role,
                    shift = shift,
                    idLokasi = resolvedTarget.idLokasi,
                    lokasiKeterangan = resolvedTarget.namaLokasi.ifBlank { location },
                    profilePhotoBase64 = userPhoto,
                    isRadiusExempt = AttendanceConfig.isShiftRadiusExempt(role, shift, selectedSchedule),
                    maxRadiusMeter = resolvedTarget.maxRadiusMeter,
                    radiusAlertMessage = null,
                    sheetEmployees = employees,
                    siteLocations = locations,
                    shiftSchedules = shiftSchedules,
                    matchedEmployee = matched,
                    loginError = null,
                    loginInputPassword = ""
                )
            }

            refreshLocation()
            refreshAttendanceFromServer()
        }
    }

    fun logout() {
        prefs.clearSession()
        _uiState.update {
            it.copy(
                isLoggedIn = false,
                profilePhotoBase64 = null,
                attendanceStep = AttendanceStep.HOME,
                currentTab = AppTab.ATTENDANCE
            )
        }
    }

    fun selectTab(tab: AppTab) {
        _uiState.update { it.copy(currentTab = tab) }
        if (tab == AppTab.ATTENDANCE) {
            refreshLocation()
            refreshAttendanceFromServer()
        } else if (tab == AppTab.OVERTIME || tab == AppTab.PATROL) {
            refreshLocation()
        }
    }

    fun startAttendanceFlow(jenisAbsen: String) {
        val currentState = _uiState.value
        if (currentState.isCheckingLocation || currentState.isSubmitting) return

        val role = currentState.role
        val userLogs = currentState.attendanceHistory.filter {
            it.idPegawai.equals(currentState.employeeId, ignoreCase = true)
        }
        val shiftStatus = AttendanceSessionResolver.resolveCurrentStatus(userLogs)

        if (jenisAbsen.equals("Masuk", ignoreCase = true) && !shiftStatus.canClockIn) {
            return
        }

        if (jenisAbsen.equals("Pulang", ignoreCase = true) && !shiftStatus.canClockOut) {
            return
        }

        if (jenisAbsen.equals("Masuk", ignoreCase = true)) {
            val schedules = currentState.shiftSchedules
            val locationSchedules = schedules.filter { it.matchesLocation(currentState.idLokasi) }
                .ifEmpty { schedules }
            val candidateShift = listOf(
                currentState.shift,
                currentState.matchedEmployee?.defaultShift.orEmpty()
            ).firstOrNull { cand ->
                cand.isNotBlank() && locationSchedules.any { it.idShift.equals(cand, ignoreCase = true) }
            } ?: locationSchedules.firstOrNull()?.idShift
                ?: currentState.shift.ifBlank { "pagi" }
            val matchedSchedule = schedules.find { it.idShift.equals(candidateShift, ignoreCase = true) }
            val isExempt = AttendanceConfig.isShiftRadiusExempt(role, candidateShift, matchedSchedule)
            val siteTarget = resolveAssignedSite(currentState)

            _uiState.update {
                it.copy(
                    jenisAbsen = "Masuk",
                    shift = candidateShift,
                    isRadiusExempt = isExempt,
                    maxRadiusMeter = siteTarget.maxRadiusMeter,
                    radiusAlertMessage = null,
                    attendanceStep = AttendanceStep.SELECT_SHIFT
                )
            }
            syncShiftSchedulesOnline()
            return
        }

        val activeMasuk = shiftStatus.activeMasuk
        val todayKey = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
        val savedMasukPair = prefs.loadLastMasukShift(currentState.employeeId, activeMasuk?.dateKey)
        val effectiveShift = AttendanceSessionResolver.resolveClockOutShift(
            openMasuk = activeMasuk,
            savedMasukShift = savedMasukPair?.first,
            savedMasukDateKey = savedMasukPair?.second,
            currentUiShift = currentState.shift,
            defaultShift = currentState.matchedEmployee?.defaultShift,
            todayDateKey = todayKey
        )

        checkRadiusAndOpenCamera(
            jenisAbsen = jenisAbsen,
            effectiveShift = effectiveShift,
            returnStepOnFailure = AttendanceStep.HOME
        )
    }

    fun confirmShiftAndProceedToPhoto() {
        val currentState = _uiState.value
        if (currentState.isCheckingLocation || currentState.isSubmitting) return
        val effectiveShift = currentState.shift.ifBlank {
            currentState.shiftSchedules.firstOrNull { it.matchesLocation(currentState.idLokasi) }?.idShift
                ?: currentState.shiftSchedules.firstOrNull()?.idShift
                ?: "pagi"
        }
        checkRadiusAndOpenCamera(
            jenisAbsen = "Masuk",
            effectiveShift = effectiveShift,
            returnStepOnFailure = AttendanceStep.SELECT_SHIFT
        )
    }

    private fun checkRadiusAndOpenCamera(
        jenisAbsen: String,
        effectiveShift: String,
        returnStepOnFailure: AttendanceStep
    ) {
        val currentState = _uiState.value
        val role = currentState.role
        val selectedSchedule = currentState.shiftSchedules.find { it.idShift.equals(effectiveShift, ignoreCase = true) }
        val isExempt = AttendanceConfig.isShiftRadiusExempt(role, effectiveShift, selectedSchedule)
        val siteTarget = resolveAssignedSite(currentState)

        _uiState.update {
            it.copy(
                jenisAbsen = jenisAbsen,
                shift = effectiveShift,
                isRadiusExempt = isExempt,
                maxRadiusMeter = siteTarget.maxRadiusMeter,
                isCheckingLocation = true,
                checkingJenisAbsen = jenisAbsen,
                radiusAlertMessage = null,
                gpsState = GpsUiState.Loading
            )
        }

        viewModelScope.launch {
            val latestState = _uiState.value
            val target = resolveAssignedSite(latestState)
            val gpsResult = repository.updateLocation(
                targetLat = target.latitude,
                targetLng = target.longitude,
                maxRadiusMeter = target.maxRadiusMeter,
                isRadiusExempt = isExempt
            )

            when (gpsResult) {
                is GpsUiState.Available -> {
                    if (gpsResult.isWithinRadius || isExempt) {
                        _uiState.update {
                            it.copy(
                                gpsState = gpsResult,
                                idLokasi = target.idLokasi,
                                lokasiKeterangan = target.namaLokasi,
                                maxRadiusMeter = target.maxRadiusMeter,
                                isCheckingLocation = false,
                                checkingJenisAbsen = null,
                                radiusAlertMessage = null,
                                attendanceStep = AttendanceStep.TAKE_PHOTO
                            )
                        }
                    } else {
                        val jarakText = com.example.data.util.Haversine.formatDistance(gpsResult.distanceMeters)
                        val batasText = "${target.maxRadiusMeter.toInt()} m"
                        val alertMsg = "Jarak Anda sekarang ($jarakText) tidak sesuai dengan jarak yang ditentukan untuk lokasi ${target.namaLokasi} (maksimal $batasText). Silakan mendekat ke area tugas Anda."
                        _uiState.update {
                            it.copy(
                                gpsState = gpsResult,
                                idLokasi = target.idLokasi,
                                lokasiKeterangan = target.namaLokasi,
                                maxRadiusMeter = target.maxRadiusMeter,
                                isCheckingLocation = false,
                                checkingJenisAbsen = null,
                                attendanceStep = returnStepOnFailure,
                                radiusAlertMessage = alertMsg,
                                feedback = SubmissionFeedback(
                                    isSuccess = false,
                                    title = "Jarak Tidak Sesuai",
                                    message = alertMsg
                                )
                            )
                        }
                    }
                }
                is GpsUiState.PermissionRequired -> {
                    val alertMsg = "Izin lokasi GPS diperlukan untuk memeriksa radius absensi di lokasi ${target.namaLokasi}."
                    _uiState.update {
                        it.copy(
                            gpsState = gpsResult,
                            isCheckingLocation = false,
                            checkingJenisAbsen = null,
                            attendanceStep = returnStepOnFailure,
                            radiusAlertMessage = alertMsg,
                            feedback = SubmissionFeedback(
                                isSuccess = false,
                                title = "Izin Lokasi Diperlukan",
                                message = alertMsg
                            )
                        )
                    }
                }
                is GpsUiState.Error -> {
                    val alertMsg = "Lokasi GPS sekarang tidak dapat diperiksa (${gpsResult.message}). Pastikan GPS aktif lalu coba lagi."
                    _uiState.update {
                        it.copy(
                            gpsState = gpsResult,
                            isCheckingLocation = false,
                            checkingJenisAbsen = null,
                            attendanceStep = returnStepOnFailure,
                            radiusAlertMessage = alertMsg,
                            feedback = SubmissionFeedback(
                                isSuccess = false,
                                title = "Lokasi Tidak Terdeteksi",
                                message = alertMsg
                            )
                        )
                    }
                }
                is GpsUiState.Loading -> {
                    _uiState.update {
                        it.copy(
                            isCheckingLocation = false,
                            checkingJenisAbsen = null
                        )
                    }
                }
            }
        }
    }

    fun stepBack() {
        _uiState.update {
            if (it.isSubmitting || it.isCheckingLocation) return@update it
            when (it.attendanceStep) {
                AttendanceStep.SELECT_SHIFT -> it.copy(attendanceStep = AttendanceStep.HOME, radiusAlertMessage = null)
                AttendanceStep.CHECK_LOCATION -> it.copy(attendanceStep = AttendanceStep.HOME)
                AttendanceStep.TAKE_PHOTO -> it.copy(
                    attendanceStep = if (it.jenisAbsen.equals("Masuk", ignoreCase = true)) {
                        AttendanceStep.SELECT_SHIFT
                    } else {
                        AttendanceStep.HOME
                    }
                )
                AttendanceStep.CONFIRM_SAVE -> it.copy(attendanceStep = AttendanceStep.TAKE_PHOTO)
                AttendanceStep.HOME -> it
            }
        }
    }

    fun proceedToTakePhoto() {
        _uiState.update { it.copy(attendanceStep = AttendanceStep.TAKE_PHOTO) }
    }

    fun onShiftSelect(shift: String) {
        val selectedSchedule = _uiState.value.shiftSchedules.find { it.idShift.equals(shift, ignoreCase = true) }
        val isExempt = AttendanceConfig.isShiftRadiusExempt(_uiState.value.role, shift, selectedSchedule)
        prefs.employeeShift = shift
        _uiState.update {
            it.copy(
                shift = shift,
                isRadiusExempt = isExempt,
                radiusAlertMessage = null
            )
        }
    }

    fun onGuardPostChange(post: String) {
        val state = _uiState.value
        val matchedSite = state.siteLocations.find { it.namaLokasi.equals(post, ignoreCase = true) }
        val matchedEmp = state.sheetEmployees.find {
            (it.siteName?.ifEmpty { null } ?: it.defaultLocation).equals(post, ignoreCase = true) ||
                it.idLokasi.equals(post, ignoreCase = true)
        }
        val resolvedIdLokasi = matchedSite?.idLokasi?.ifEmpty { null }
            ?: matchedEmp?.idLokasi?.ifEmpty { null }
            ?: state.idLokasi
        prefs.employeeLocation = post
        prefs.employeeLocationId = resolvedIdLokasi
        _uiState.update { it.copy(lokasiKeterangan = post, idLokasi = resolvedIdLokasi) }
    }

    fun onSelfieCaptured(bitmap: Bitmap, isFront: Boolean = true) {
        val state = _uiState.value
        val coordText = when (val gps = state.gpsState) {
            is GpsUiState.Available -> "${String.format(Locale.US, "%.6f", gps.latitude)}, ${String.format(Locale.US, "%.6f", gps.longitude)}"
            else -> if (state.isRadiusExempt) "Mode Mobile (SPV)" else "GPS Belum Tersedia"
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isSubmitting = true,
                    attendanceStep = AttendanceStep.CONFIRM_SAVE
                )
            }

            val captured = withContext(Dispatchers.Default) {
                SelfieProcessor.processBitmap(
                    source = bitmap,
                    employeeId = state.employeeId,
                    coordinateLabel = coordText,
                    filePrefix = state.jenisAbsen,
                    isFrontCamera = isFront
                )
            }

            _uiState.update {
                it.copy(
                    capturedSelfie = captured,
                    attendanceStep = AttendanceStep.CONFIRM_SAVE,
                    isSubmitting = true
                )
            }

            performSubmitAttendance()
        }
    }

    fun onRetakeSelfie() {
        if (_uiState.value.isSubmitting) return
        _uiState.update {
            it.copy(
                capturedSelfie = null,
                attendanceStep = AttendanceStep.TAKE_PHOTO
            )
        }
    }

    fun submitAttendance() {
        if (_uiState.value.isSubmitting) return
        viewModelScope.launch {
            performSubmitAttendance()
        }
    }

    private suspend fun performSubmitAttendance() {
        val state = _uiState.value
        val selfie = state.capturedSelfie ?: run {
            _uiState.update { it.copy(isSubmitting = false, attendanceStep = AttendanceStep.HOME) }
            return
        }
        val target = resolveAssignedSite(state)

        val lat = when (val gps = state.gpsState) {
            is GpsUiState.Available -> gps.latitude
            else -> target.latitude
        }
        val lng = when (val gps = state.gpsState) {
            is GpsUiState.Available -> gps.longitude
            else -> target.longitude
        }
        val dist = when (val gps = state.gpsState) {
            is GpsUiState.Available -> gps.distanceMeters
            else -> 0.0
        }
        val coordStr = "$lat,$lng"

        val now = Date()
        val dateKeyFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
        val dateKey = dateKeyFormat.format(now)
        val timeLabel = timeFormat.format(now)
        val isMasuk = state.jenisAbsen.equals("Masuk", ignoreCase = true)
        val isPulang = state.jenisAbsen.equals("Pulang", ignoreCase = true)

        val userLogs = state.attendanceHistory.filter {
            it.idPegawai.equals(state.employeeId, ignoreCase = true)
        }
        val activeShiftStatus = AttendanceSessionResolver.resolveCurrentStatus(userLogs, now.time)
        val openMasuk = activeShiftStatus.activeMasuk
        val isCrossDayPulang = isPulang && openMasuk != null && openMasuk.dateKey != dateKey
        val shiftDateKey = if (isCrossDayPulang && openMasuk != null) openMasuk.dateKey else dateKey

        val savedMasukPair = if (isPulang) {
            prefs.loadLastMasukShift(state.employeeId, openMasuk?.dateKey)
        } else null
        val effectiveShift = if (isPulang) {
            AttendanceSessionResolver.resolveClockOutShift(
                openMasuk = openMasuk,
                savedMasukShift = savedMasukPair?.first,
                savedMasukDateKey = savedMasukPair?.second,
                currentUiShift = state.shift,
                defaultShift = state.matchedEmployee?.defaultShift,
                todayDateKey = dateKey
            )
        } else {
            state.shift.ifBlank { state.matchedEmployee?.defaultShift?.ifBlank { "pagi" } ?: "pagi" }
        }

        val selectedSchedule = state.shiftSchedules.find { it.idShift.equals(effectiveShift, ignoreCase = true) }
        val shiftDisplayName = selectedSchedule?.namaShift?.ifBlank { effectiveShift } ?: effectiveShift

        val payload = AttendancePayload(
            idPegawai = state.employeeId,
            nama = state.nama,
            role = state.role,
            jenisAbsen = state.jenisAbsen,
            lokasiKeterangan = target.namaLokasi,
            status = "Hadir",
            koordinat = coordStr,
            jarak = dist,
            latitude = lat,
            longitude = lng,
            shift = effectiveShift,
            imageBase64 = selfie.base64DataUri,
            fileName = selfie.fileName,
            idLokasi = target.idLokasi,
            tanggal = dateKey,
            waktuAbsen = timeLabel,
            waktuMasuk = if (isMasuk) timeLabel else "",
            waktuPulang = if (isPulang) timeLabel else "",
            isCrossDay = isCrossDayPulang,
            shiftDateKey = shiftDateKey,
            shiftName = selectedSchedule?.namaShift ?: "",
            driveFolderId = AttendanceConfig.ATTENDANCE_DRIVE_FOLDER_ID,
            driveFolderUrl = AttendanceConfig.ATTENDANCE_DRIVE_FOLDER_URL
        )

        _uiState.update { it.copy(isSubmitting = true, shift = effectiveShift) }
        val result = repository.submitAttendance(state.runtimeConfig.gasWebAppUrl, payload)

        val entry = AttendanceLogEntry(
            id = "log_${System.currentTimeMillis()}",
            dateKey = dateKey,
            timeLabel = timeLabel,
            idPegawai = state.employeeId,
            nama = state.nama,
            role = state.role,
            jenisAbsen = state.jenisAbsen,
            shift = effectiveShift,
            lokasiKeterangan = target.namaLokasi,
            status = "Hadir",
            koordinat = coordStr,
            jarakMeter = dist,
            isWithinRadius = state.isRadiusExempt || dist <= target.maxRadiusMeter,
            fileName = selfie.fileName,
            serverMessage = result.message,
            driveUrl = result.driveUrl ?: ""
        )

        val updatedHistory = repository.saveLocalAttendanceLog(entry)
        if (isMasuk) {
            prefs.saveLastMasukShift(state.employeeId, dateKey, effectiveShift)
        } else {
            prefs.employeeShift = effectiveShift
        }

        val firstName = state.nama.trim()
            .split(Regex("\\s+"))
            .firstOrNull()
            ?.lowercase()
            ?.replaceFirstChar { it.uppercase() }
            .orEmpty()
        val kerjaBagusGreeting = if (firstName.isNotEmpty()) "Kerja Bagus, $firstName!" else "Kerja Bagus!"

        _uiState.update {
            it.copy(
                isSubmitting = false,
                attendanceStep = AttendanceStep.HOME,
                capturedSelfie = null,
                attendanceHistory = updatedHistory,
                shift = effectiveShift,
                radiusAlertMessage = null,
                feedback = SubmissionFeedback(
                    isSuccess = result.isOk,
                    title = if (result.isOk) {
                        if (isPulang) kerjaBagusGreeting else "Absen Masuk Terkirim!"
                    } else "Pemberitahuan",
                    message = when {
                        result.isOk && isCrossDayPulang && openMasuk != null ->
                            "$kerjaBagusGreeting Absen pulang lintas hari ($timeLabel WIB) untuk shift $shiftDisplayName (${AttendanceSessionResolver.formatShortDate(openMasuk.dateKey)}) di ${target.namaLokasi} telah dikirim ke database & Google Drive!"
                        result.isOk && isPulang ->
                            "$kerjaBagusGreeting Foto & waktu pulang ($timeLabel WIB) shift $shiftDisplayName di ${target.namaLokasi} telah dikirim ke database & Google Drive!"
                        result.isOk ->
                            "Jadwal shift $shiftDisplayName, waktu masuk ($timeLabel WIB) di ${target.namaLokasi}, dan foto telah dikirim ke database & Google Drive!"
                        else -> result.message
                    }
                )
            )
        }
    }

    fun submitOvertime(
        action: String,
        category: String,
        location: String,
        reason: String,
        shift: String,
        selfieBitmap: Bitmap?
    ) {
        val state = _uiState.value
        val now = Date()
        val timeFormat = SimpleDateFormat("HH:mm", Locale.getDefault())
        val dateKeyFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        val dateKey = dateKeyFormat.format(now)
        val timeStr = timeFormat.format(now)

        val coordLabel = when (val gps = state.gpsState) {
            is GpsUiState.Available -> "${gps.latitude}, ${gps.longitude}"
            else -> "Lokal"
        }

        val captured = if (selfieBitmap != null) {
            SelfieProcessor.processBitmap(
                source = selfieBitmap,
                employeeId = state.employeeId,
                coordinateLabel = coordLabel,
                filePrefix = "Lembur"
            )
        } else null

        val entry = OvertimeEntry(
            id = "ot_${System.currentTimeMillis()}",
            dateKey = dateKey,
            startTime = if (action == "Mulai Lembur") timeStr else "",
            endTime = if (action == "Selesai Lembur") timeStr else "",
            durationMinutes = 0,
            idPegawai = state.employeeId,
            nama = state.nama,
            role = state.role,
            category = category,
            location = location,
            reason = reason,
            shift = shift,
            overtimeAction = action,
            syncStatus = "Tersimpan Lokal",
            createdAtLabel = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(now),
            fileName = captured?.fileName ?: ""
        )

        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true) }
            val result = repository.submitOvertime(
                url = state.runtimeConfig.gasWebAppUrl,
                entry = entry,
                selfieBase64 = captured?.base64DataUri ?: ""
            )

            val finalEntry = entry.copy(
                syncStatus = if (result.isOk) "Terkirim ke Server" else "Tersimpan Lokal",
                driveUrl = result.driveUrl ?: ""
            )
            val updated = prefs.saveOvertimeEntry(finalEntry)

            _uiState.update {
                it.copy(
                    isSubmitting = false,
                    overtimeEntries = updated,
                    feedback = SubmissionFeedback(
                        isSuccess = result.isOk,
                        title = "Lembur Tercatat",
                        message = result.message
                    )
                )
            }
        }
    }

    fun deleteOvertime(id: String) {
        val updated = prefs.deleteOvertimeEntry(id)
        _uiState.update { it.copy(overtimeEntries = updated) }
    }

    fun submitLeaveRequest(
        leaveType: String,
        startDate: String,
        endDate: String,
        totalDays: Int,
        replacementOfficer: String,
        emergencyContact: String,
        reason: String
    ) {
        val state = _uiState.value
        val entry = LeaveRequestEntry(
            id = "leave_${System.currentTimeMillis()}",
            leaveType = leaveType,
            startDate = startDate,
            endDate = endDate,
            totalDays = totalDays,
            idPegawai = state.employeeId,
            nama = state.nama,
            role = state.role,
            replacementOfficer = replacementOfficer,
            emergencyContact = emergencyContact,
            reason = reason,
            approvalStatus = "Menunggu Persetujuan",
            syncStatus = "Tersimpan Lokal",
            createdAtLabel = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date())
        )

        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true) }
            val result = repository.submitLeaveRequest(state.runtimeConfig.gasWebAppUrl, entry)
            val finalEntry = entry.copy(
                syncStatus = if (result.isOk) "Terkirim ke Server" else "Tersimpan Lokal"
            )
            val updated = prefs.saveLeaveRequest(finalEntry)

            _uiState.update {
                it.copy(
                    isSubmitting = false,
                    leaveRequests = updated,
                    feedback = SubmissionFeedback(
                        isSuccess = true,
                        title = "Pengajuan Cuti Terkirim",
                        message = "Pengajuan $leaveType selama $totalDays hari telah dicatat."
                    )
                )
            }
        }
    }

    fun deleteLeaveRequest(id: String) {
        val updated = prefs.deleteLeaveRequest(id)
        _uiState.update { it.copy(leaveRequests = updated) }
    }

    fun submitVehiclePatrol(
        area: String,
        type: String,
        plate: String,
        odometer: String,
        status: String,
        notes: String,
        photoBase64: String?
    ) {
        val state = _uiState.value
        val now = Date()
        val coordText = when (val gps = state.gpsState) {
            is GpsUiState.Available -> "${gps.latitude}, ${gps.longitude}"
            else -> "Lokal"
        }

        val entry = VehiclePatrolEntry(
            id = "patrol_${System.currentTimeMillis()}",
            dateKey = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(now),
            timeLabel = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(now),
            idPegawai = state.employeeId,
            nama = state.nama,
            role = state.role,
            patrolArea = area,
            vehicleType = type,
            vehiclePlate = plate,
            odometerKm = odometer,
            conditionStatus = status,
            coordinateLabel = coordText,
            notes = notes,
            photoBase64 = photoBase64,
            syncStatus = "Tersimpan Lokal"
        )

        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true) }
            val result = repository.submitVehiclePatrol(state.runtimeConfig.gasWebAppUrl, entry)
            val finalEntry = entry.copy(
                syncStatus = if (result.isOk) "Terkirim ke Server" else "Tersimpan Lokal"
            )
            val updated = prefs.saveVehiclePatrol(finalEntry)

            _uiState.update {
                it.copy(
                    isSubmitting = false,
                    vehiclePatrols = updated,
                    feedback = SubmissionFeedback(
                        isSuccess = true,
                        title = "Patroli Dicatat",
                        message = "Laporan patroli $area berhasil disimpan."
                    )
                )
            }
        }
    }

    fun deleteVehiclePatrol(id: String) {
        val updated = prefs.deleteVehiclePatrol(id)
        _uiState.update { it.copy(vehiclePatrols = updated) }
    }

    fun saveServerConfig(config: RuntimeServerConfig) {
        val normalizedConfig = if (config.googleSheetCsvUrl.isBlank()) {
            config.copy(googleSheetCsvUrl = AttendanceConfig.DEFAULT_GOOGLE_SHEET_CSV_URL)
        } else {
            config
        }
        prefs.saveServerConfig(normalizedConfig)
        _uiState.update { it.copy(runtimeConfig = normalizedConfig) }
        refreshLocation()
        syncEmployeesOnline()
    }

    fun resetServerConfig() {
        val default = prefs.resetServerConfig()
        _uiState.update { it.copy(runtimeConfig = default) }
        refreshLocation()
        syncEmployeesOnline()
    }

    fun refreshAttendanceFromServer() {
        val state = _uiState.value
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncing = true, syncMessage = "Memuat data terbaru dari server...") }
            val res = repository.refreshAttendanceFromServer(state.runtimeConfig.googleSheetCsvUrl)
            if (res.isSuccess) {
                val logs = res.getOrThrow()
                val userLogs = logs.filter { it.idPegawai.equals(state.employeeId, ignoreCase = true) }
                val currentStatus = AttendanceSessionResolver.resolveCurrentStatus(userLogs)
                val activeMasuk = currentStatus.activeMasuk
                val savedMasukPair = prefs.loadLastMasukShift(state.employeeId, activeMasuk?.dateKey)
                val syncedShift = if (activeMasuk != null) {
                    AttendanceSessionResolver.resolveClockOutShift(
                        openMasuk = activeMasuk,
                        savedMasukShift = savedMasukPair?.first,
                        savedMasukDateKey = savedMasukPair?.second,
                        currentUiShift = state.shift,
                        defaultShift = state.matchedEmployee?.defaultShift
                    )
                } else {
                    state.shift
                }
                if (activeMasuk != null && activeMasuk.shift.isNotBlank()) {
                    prefs.saveLastMasukShift(state.employeeId, activeMasuk.dateKey, activeMasuk.shift)
                }
                _uiState.update {
                    val matchedSchedule = it.shiftSchedules.find { s -> s.idShift.equals(syncedShift, ignoreCase = true) }
                    it.copy(
                        isSyncing = false,
                        attendanceHistory = logs,
                        shift = syncedShift,
                        isRadiusExempt = AttendanceConfig.isShiftRadiusExempt(it.role, syncedShift, matchedSchedule),
                        syncMessage = "Data absensi berhasil diperbarui dari server."
                    )
                }
            } else {
                syncEmployeesOnline()
            }
        }
    }

    fun syncShiftSchedulesOnline() {
        val state = _uiState.value
        viewModelScope.launch {
            val res = repository.syncShiftSchedulesOnline(
                csvUrl = state.runtimeConfig.googleSheetCsvUrl,
                gasUrl = state.runtimeConfig.gasWebAppUrl
            )
            if (res.isSuccess) {
                val schedules = res.getOrThrow()
                _uiState.update { current ->
                    val matchedSchedule = schedules.find { it.idShift.equals(current.shift, ignoreCase = true) }
                    current.copy(
                        shiftSchedules = schedules,
                        isRadiusExempt = AttendanceConfig.isShiftRadiusExempt(current.role, current.shift, matchedSchedule)
                    )
                }
            }
        }
    }

    fun syncEmployeesOnline() {
        val state = _uiState.value
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncing = true, syncMessage = "Menyinkronkan data Google Sheet...") }
            val res = repository.syncEmployeesOnline(
                csvUrl = state.runtimeConfig.googleSheetCsvUrl,
                gasUrl = state.runtimeConfig.gasWebAppUrl
            )
            val shiftRes = repository.syncShiftSchedulesOnline(
                csvUrl = state.runtimeConfig.googleSheetCsvUrl,
                gasUrl = state.runtimeConfig.gasWebAppUrl
            )
            val updatedSchedules = shiftRes.getOrElse { state.shiftSchedules }

            if (res.isSuccess) {
                val employees = res.getOrThrow()
                val locations = repository.loadInitialLocations()
                val currentId = state.employeeId
                val matched = if (currentId.isNotEmpty()) {
                    employees.find { it.idPegawai.equals(currentId, ignoreCase = true) }
                } else null

                if (matched != null) {
                    val dbName = matched.nama.ifEmpty { state.nama }
                    val dbRole = matched.role.ifEmpty { state.role }
                    val dbIdLokasi = matched.idLokasi.ifEmpty { state.idLokasi }
                    val dbLocation = resolveLocationNameFromId(
                        idLokasi = dbIdLokasi,
                        siteLocations = locations,
                        matchedEmployee = matched,
                        fallbackLocation = state.lokasiKeterangan
                    )

                    prefs.employeeName = dbName
                    prefs.employeeRole = dbRole
                    prefs.employeeLocationId = dbIdLokasi
                    prefs.employeeLocation = dbLocation

                    val syncedTarget = resolveAssignedSite(
                        employeeId = currentId,
                        matchedEmployee = matched,
                        idLokasi = dbIdLokasi,
                        lokasiKeterangan = dbLocation,
                        siteLocations = locations,
                        sheetEmployees = employees,
                        config = state.runtimeConfig
                    )

                    _uiState.update {
                        val matchedSchedule = updatedSchedules.find { s -> s.idShift.equals(it.shift, ignoreCase = true) }
                        it.copy(
                            isSyncing = false,
                            syncMessage = "Berhasil! ${employees.size} petugas & ${updatedSchedules.size} shift tersinkron.",
                            sheetEmployees = employees,
                            siteLocations = locations,
                            shiftSchedules = updatedSchedules,
                            matchedEmployee = matched,
                            nama = dbName,
                            role = dbRole,
                            idLokasi = syncedTarget.idLokasi,
                            lokasiKeterangan = syncedTarget.namaLokasi.ifBlank { dbLocation },
                            isRadiusExempt = AttendanceConfig.isShiftRadiusExempt(dbRole, it.shift, matchedSchedule),
                            maxRadiusMeter = syncedTarget.maxRadiusMeter
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            isSyncing = false,
                            syncMessage = "Berhasil! ${employees.size} petugas & ${updatedSchedules.size} shift tersinkron.",
                            sheetEmployees = employees,
                            siteLocations = locations,
                            shiftSchedules = updatedSchedules
                        )
                    }
                }
            } else {
                _uiState.update {
                    it.copy(
                        isSyncing = false,
                        shiftSchedules = updatedSchedules,
                        syncMessage = "Sinkronisasi gagal: ${res.exceptionOrNull()?.message ?: "Periksa URL"}"
                    )
                }
            }
        }
    }

    fun saveProfilePhoto(base64: String?) {
        val currentId = _uiState.value.employeeId
        prefs.saveProfilePhoto(currentId, base64)
        _uiState.update { it.copy(profilePhotoBase64 = base64) }
    }

    fun importCsvFromUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncing = true, syncMessage = "Mengimpor database CSV...") }
            val text = withContext(Dispatchers.IO) {
                try {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        CsvParser.readStreamToString(stream)
                    } ?: ""
                } catch (_: Exception) {
                    ""
                }
            }
            if (text.isBlank()) {
                _uiState.update {
                    it.copy(
                        isSyncing = false,
                        syncMessage = "Gagal membaca file CSV yang dipilih."
                    )
                }
                return@launch
            }
            val res = repository.importCsvIntoDatabase(text)
            if (res.isSuccess) {
                val (employees, locations, logs) = res.getOrThrow()
                val shiftSchedules = repository.loadInitialShiftSchedules()
                _uiState.update {
                    it.copy(
                        isSyncing = false,
                        sheetEmployees = employees,
                        siteLocations = locations,
                        shiftSchedules = shiftSchedules,
                        attendanceHistory = logs,
                        syncMessage = "Berhasil! ${employees.size} petugas, ${shiftSchedules.size} shift & ${logs.size} catatan diimpor."
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        isSyncing = false,
                        syncMessage = res.exceptionOrNull()?.message ?: "Gagal mengimpor file CSV."
                    )
                }
            }
        }
    }

    fun updateProfile(name: String, role: String, location: String, idLokasi: String = "") {
        val state = _uiState.value
        val currentId = state.employeeId
        val finalName = name.ifEmpty { state.nama }
        val finalRole = role.ifEmpty { state.role }
        val finalIdLokasi = idLokasi.ifEmpty { state.matchedEmployee?.idLokasi ?: state.idLokasi }
        val finalLocation = resolveLocationNameFromId(
            idLokasi = finalIdLokasi,
            siteLocations = state.siteLocations,
            matchedEmployee = state.matchedEmployee,
            fallbackLocation = location.ifEmpty { state.lokasiKeterangan }
        )

        prefs.saveUserProfile(currentId, finalName, finalRole, finalLocation, finalIdLokasi)
        _uiState.update {
            it.copy(
                nama = finalName,
                role = finalRole,
                idLokasi = finalIdLokasi,
                lokasiKeterangan = finalLocation,
                isRadiusExempt = AttendanceConfig.isRadiusExempt(finalRole, it.shift)
            )
        }
    }

    private fun resolveLocationNameFromId(
        idLokasi: String,
        siteLocations: List<SiteLocation>,
        matchedEmployee: SheetEmployee?,
        fallbackLocation: String = ""
    ): String {
        val cleanId = idLokasi.trim()
        if (cleanId.isNotEmpty()) {
            val normalizedCleanId = cleanId.uppercase().replace(Regex("[^A-Z0-9]"), "")
            val matchedSite = siteLocations.find { it.idLokasi.trim().equals(cleanId, ignoreCase = true) }
                ?: siteLocations.find {
                    it.idLokasi.trim().uppercase().replace(Regex("[^A-Z0-9]"), "") == normalizedCleanId
                }
            if (matchedSite != null && matchedSite.namaLokasi.isNotBlank()) {
                return matchedSite.namaLokasi.trim()
            }
        }
        val empSite = matchedEmployee?.siteName?.trim()?.takeIf {
            it.isNotEmpty() && !it.equals(cleanId, ignoreCase = true) && !it.equals("Pos Masuk", ignoreCase = true)
        } ?: matchedEmployee?.defaultLocation?.trim()?.takeIf {
            it.isNotEmpty() && !it.equals(cleanId, ignoreCase = true) && !it.equals("Pos Masuk", ignoreCase = true)
        }
        if (!empSite.isNullOrBlank()) return empSite

        return fallbackLocation.trim().takeIf {
            it.isNotEmpty() && !it.equals("Pos Masuk", ignoreCase = true)
        } ?: cleanId
    }

    private fun resolveAssignedSite(state: AttendanceScreenUiState): AssignedSiteTarget {
        return resolveAssignedSite(
            employeeId = state.employeeId,
            matchedEmployee = state.matchedEmployee,
            idLokasi = state.idLokasi,
            lokasiKeterangan = state.lokasiKeterangan,
            siteLocations = state.siteLocations,
            sheetEmployees = state.sheetEmployees,
            config = state.runtimeConfig
        )
    }

    private fun resolveAssignedSite(
        employeeId: String,
        matchedEmployee: SheetEmployee?,
        idLokasi: String,
        lokasiKeterangan: String,
        siteLocations: List<SiteLocation>,
        sheetEmployees: List<SheetEmployee>,
        config: RuntimeServerConfig
    ): AssignedSiteTarget {
        val emp = sheetEmployees.find { it.idPegawai.equals(employeeId, ignoreCase = true) } ?: matchedEmployee
        val targetIdLokasi = emp?.idLokasi?.trim()?.ifBlank { null } ?: idLokasi.trim()
        val normTargetId = targetIdLokasi.uppercase().replace(Regex("[^A-Z0-9]"), "")

        val matchedSite = siteLocations.find {
            targetIdLokasi.isNotBlank() && (
                it.idLokasi.trim().equals(targetIdLokasi, ignoreCase = true) ||
                    it.idLokasi.trim().uppercase().replace(Regex("[^A-Z0-9]"), "") == normTargetId
                )
        } ?: siteLocations.find { site ->
            val siteNames = listOfNotNull(
                emp?.siteName?.trim()?.takeIf { it.isNotEmpty() },
                emp?.defaultLocation?.trim()?.takeIf { it.isNotEmpty() },
                lokasiKeterangan.trim().takeIf { it.isNotEmpty() }
            )
            siteNames.any { it.equals(site.namaLokasi.trim(), ignoreCase = true) }
        }

        val effectiveLat = if (config.hasCustomLocationOverride) {
            config.targetLat
        } else {
            matchedSite?.latitude ?: emp?.siteLatitude ?: config.targetLat
        }
        val effectiveLng = if (config.hasCustomLocationOverride) {
            config.targetLng
        } else {
            matchedSite?.longitude ?: emp?.siteLongitude ?: config.targetLng
        }
        val effectiveRadius = if (config.hasCustomLocationOverride) {
            config.maxRadiusMeter
        } else {
            matchedSite?.radiusMeter ?: emp?.siteRadiusMeter ?: config.maxRadiusMeter
        }
        val resolvedName = matchedSite?.namaLokasi?.trim()?.ifBlank { null }
            ?: emp?.siteName?.trim()?.ifBlank { null }
            ?: emp?.defaultLocation?.trim()?.ifBlank { null }
            ?: lokasiKeterangan.trim().ifBlank { null }
            ?: "Management Office"
        val resolvedId = matchedSite?.idLokasi?.trim()?.ifBlank { null } ?: targetIdLokasi

        return AssignedSiteTarget(
            idLokasi = resolvedId,
            namaLokasi = resolvedName,
            latitude = effectiveLat,
            longitude = effectiveLng,
            maxRadiusMeter = effectiveRadius
        )
    }

    fun refreshLocation() {
        val state = _uiState.value
        val target = resolveAssignedSite(state)

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    gpsState = GpsUiState.Loading,
                    maxRadiusMeter = target.maxRadiusMeter
                )
            }
            val result = repository.updateLocation(
                targetLat = target.latitude,
                targetLng = target.longitude,
                maxRadiusMeter = target.maxRadiusMeter,
                isRadiusExempt = state.isRadiusExempt
            )

            // Preserve the user's assigned location; only infer nearest site if the user has no assigned site at all
            var finalLocationName = target.namaLokasi
            var finalLocationId = target.idLokasi

            if (finalLocationId.isBlank() && state.matchedEmployee?.siteName.isNullOrBlank() && result is GpsUiState.Available) {
                val candidateSites = state.siteLocations.filter { it.latitude != null && it.longitude != null }
                val nearestSite = candidateSites.minByOrNull { site ->
                    com.example.data.util.Haversine.distanceMeters(
                        result.latitude,
                        result.longitude,
                        site.latitude!!,
                        site.longitude!!
                    )
                }
                if (nearestSite != null && nearestSite.namaLokasi.isNotBlank()) {
                    finalLocationName = nearestSite.namaLokasi
                    finalLocationId = nearestSite.idLokasi
                }
            }

            prefs.employeeLocation = finalLocationName
            if (finalLocationId.isNotBlank()) {
                prefs.employeeLocationId = finalLocationId
            }

            _uiState.update {
                it.copy(
                    gpsState = result,
                    lokasiKeterangan = finalLocationName,
                    idLokasi = finalLocationId,
                    maxRadiusMeter = target.maxRadiusMeter
                )
            }
        }
    }

    fun dismissFeedback() {
        _uiState.update { it.copy(feedback = null) }
    }

    fun dismissRadiusAlert() {
        _uiState.update { it.copy(radiusAlertMessage = null) }
    }

    fun updatePermissionState(hasLocation: Boolean, hasCamera: Boolean) {
        _uiState.update {
            it.copy(
                hasLocationPermission = hasLocation,
                hasCameraPermission = hasCamera
            )
        }
    }

    fun showHistoryDialog(show: Boolean) {
        _uiState.update { it.copy(showHistoryDialog = show) }
    }
}
