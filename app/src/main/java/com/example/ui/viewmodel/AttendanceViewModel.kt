package com.example.ui.viewmodel

import android.app.Application
import android.graphics.Bitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.config.AttendanceConfig
import com.example.data.model.*
import com.example.data.repository.AttendanceRepository
import com.example.data.util.Haversine
import com.example.data.util.SelfieProcessor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

data class AttendanceScreenUiState(
    val isLoggedIn: Boolean = false,
    val employeeId: String = "",
    val nama: String = "",
    val role: String = "Petugas",
    val profilePhotoBase64: String? = null,
    val sheetEmployees: List<SheetEmployee> = emptyList(),
    val matchedEmployee: SheetEmployee? = null,
    val loginInputId: String = "",
    val loginInputPassword: String = "",
    val loginError: String? = null,
    val isLoginLoading: Boolean = false,
    val currentTab: AppTab = AppTab.ATTENDANCE,
    val attendanceStep: AttendanceStep = AttendanceStep.HOME,
    val jenisAbsen: String = "Masuk",
    val shift: String = "pagi",
    val lokasiKeterangan: String = "Pos Masuk",
    val isRadiusExempt: Boolean = false,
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
    val hasCameraPermission: Boolean = false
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
            val savedPhoto = prefs.profilePhotoBase64

            val employees = repository.loadInitialEmployees()
            val history = repository.loadInitialAttendanceHistory()
            val overtime = prefs.loadOvertimeEntries()
            val leave = prefs.loadLeaveRequests()
            val patrol = prefs.loadVehiclePatrols()

            val matched = employees.find { it.idPegawai.equals(savedId, ignoreCase = true) }
            val effectiveName = if (savedName.isNotEmpty()) savedName else (matched?.nama ?: savedId)
            val effectiveRole = if (savedRole.isNotEmpty()) savedRole else (matched?.role ?: "Petugas")

            _uiState.update {
                it.copy(
                    isLoggedIn = savedLoggedIn,
                    employeeId = savedId,
                    nama = effectiveName,
                    role = effectiveRole,
                    shift = savedShift,
                    lokasiKeterangan = savedLocation,
                    profilePhotoBase64 = savedPhoto,
                    runtimeConfig = config,
                    sheetEmployees = employees,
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
            }
        }
    }

    // Login handlers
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

        val employees = _uiState.value.sheetEmployees
        val matched = employees.find { it.idPegawai.uppercase() == id }

        if (matched == null) {
            _uiState.update {
                it.copy(loginError = "ID Pegawai \"$id\" tidak terdaftar di database.")
            }
            return
        }

        if (matched.password != null && matched.password.isNotEmpty()) {
            if (pass.isEmpty()) {
                _uiState.update { it.copy(loginError = "Password wajib diisi.") }
                return
            }
            if (pass != matched.password) {
                _uiState.update { it.copy(loginError = "Password tidak sesuai.") }
                return
            }
        }

        val role = matched.role.ifEmpty { "Petugas" }
        val shift = matched.defaultShift.ifEmpty { "pagi" }
        val location = matched.defaultLocation.ifEmpty { "Pos Masuk" }

        prefs.isLoggedIn = true
        prefs.employeeId = matched.idPegawai
        prefs.employeeName = matched.nama
        prefs.employeeRole = role
        prefs.employeeShift = shift
        prefs.employeeLocation = location

        _uiState.update {
            it.copy(
                isLoggedIn = true,
                employeeId = matched.idPegawai,
                nama = matched.nama,
                role = role,
                shift = shift,
                lokasiKeterangan = location,
                matchedEmployee = matched,
                loginError = null,
                loginInputPassword = ""
            )
        }

        refreshLocation()
    }

    fun logout() {
        prefs.clearSession()
        _uiState.update {
            it.copy(
                isLoggedIn = false,
                attendanceStep = AttendanceStep.HOME,
                currentTab = AppTab.ATTENDANCE
            )
        }
    }

    // Tab Navigation
    fun selectTab(tab: AppTab) {
        _uiState.update { it.copy(currentTab = tab) }
        if (tab == AppTab.ATTENDANCE || tab == AppTab.OVERTIME || tab == AppTab.PATROL) {
            refreshLocation()
        }
    }

    // Attendance Flow
    fun startAttendanceFlow(jenisAbsen: String) {
        val role = _uiState.value.role
        val shift = _uiState.value.shift
        val isExempt = AttendanceConfig.isRadiusExempt(role, shift)

        _uiState.update {
            it.copy(
                jenisAbsen = jenisAbsen,
                isRadiusExempt = isExempt,
                attendanceStep = AttendanceStep.CHECK_LOCATION
            )
        }
        refreshLocation()
    }

    fun stepBack() {
        _uiState.update {
            when (it.attendanceStep) {
                AttendanceStep.CHECK_LOCATION -> it.copy(attendanceStep = AttendanceStep.HOME)
                AttendanceStep.TAKE_PHOTO -> it.copy(attendanceStep = AttendanceStep.CHECK_LOCATION)
                AttendanceStep.CONFIRM_SAVE -> it.copy(attendanceStep = AttendanceStep.TAKE_PHOTO)
                AttendanceStep.HOME -> it
            }
        }
    }

    fun proceedToTakePhoto() {
        _uiState.update { it.copy(attendanceStep = AttendanceStep.TAKE_PHOTO) }
    }

    fun onShiftSelect(shift: String) {
        val isExempt = AttendanceConfig.isRadiusExempt(_uiState.value.role, shift)
        prefs.employeeShift = shift
        _uiState.update {
            it.copy(
                shift = shift,
                isRadiusExempt = isExempt
            )
        }
        refreshLocation()
    }

    fun onGuardPostChange(post: String) {
        prefs.employeeLocation = post
        _uiState.update { it.copy(lokasiKeterangan = post) }
    }

    fun onSelfieCaptured(bitmap: Bitmap, isFront: Boolean = true) {
        val state = _uiState.value
        val coordText = when (val gps = state.gpsState) {
            is GpsUiState.Available -> "${String.format(Locale.US, "%.6f", gps.latitude)}, ${String.format(Locale.US, "%.6f", gps.longitude)}"
            else -> if (state.isRadiusExempt) "Mode Mobile (SPV)" else "GPS Belum Tersedia"
        }

        val captured = SelfieProcessor.processBitmap(
            source = bitmap,
            employeeId = state.employeeId,
            coordinateLabel = coordText,
            filePrefix = state.jenisAbsen,
            isFrontCamera = isFront
        )

        _uiState.update {
            it.copy(
                capturedSelfie = captured,
                attendanceStep = AttendanceStep.CONFIRM_SAVE
            )
        }
    }

    fun onRetakeSelfie() {
        _uiState.update {
            it.copy(
                capturedSelfie = null,
                attendanceStep = AttendanceStep.TAKE_PHOTO
            )
        }
    }

    fun submitAttendance() {
        val state = _uiState.value
        val selfie = state.capturedSelfie ?: return

        val lat = when (val gps = state.gpsState) {
            is GpsUiState.Available -> gps.latitude
            else -> state.runtimeConfig.targetLat
        }
        val lng = when (val gps = state.gpsState) {
            is GpsUiState.Available -> gps.longitude
            else -> state.runtimeConfig.targetLng
        }
        val dist = when (val gps = state.gpsState) {
            is GpsUiState.Available -> gps.distanceMeters
            else -> 0.0
        }
        val coordStr = "$lat,$lng"

        val payload = AttendancePayload(
            idPegawai = state.employeeId,
            nama = state.nama,
            role = state.role,
            jenisAbsen = state.jenisAbsen,
            lokasiKeterangan = state.lokasiKeterangan,
            status = "Hadir",
            koordinat = coordStr,
            jarak = dist,
            latitude = lat,
            longitude = lng,
            shift = state.shift,
            imageBase64 = selfie.base64DataUri,
            fileName = selfie.fileName
        )

        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true) }
            val result = repository.submitAttendance(state.runtimeConfig.gasWebAppUrl, payload)

            val now = Date()
            val dateKeyFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
            val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.getDefault())

            val entry = AttendanceLogEntry(
                id = "log_${System.currentTimeMillis()}",
                dateKey = dateKeyFormat.format(now),
                timeLabel = timeFormat.format(now),
                idPegawai = state.employeeId,
                nama = state.nama,
                role = state.role,
                jenisAbsen = state.jenisAbsen,
                shift = state.shift,
                lokasiKeterangan = state.lokasiKeterangan,
                status = "Hadir",
                koordinat = coordStr,
                jarakMeter = dist,
                isWithinRadius = state.isRadiusExempt || dist <= state.runtimeConfig.maxRadiusMeter,
                fileName = selfie.fileName,
                serverMessage = result.message,
                driveUrl = result.driveUrl ?: ""
            )

            val updatedHistory = prefs.saveAttendanceHistory(entry)

            _uiState.update {
                it.copy(
                    isSubmitting = false,
                    attendanceStep = AttendanceStep.HOME,
                    capturedSelfie = null,
                    attendanceHistory = updatedHistory,
                    feedback = SubmissionFeedback(
                        isSuccess = result.isOk,
                        title = if (result.isOk) "Absensi Berhasil!" else "Pemberitahuan",
                        message = result.message
                    )
                )
            }
        }
    }

    // Overtime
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

    // Leave Request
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

    // Vehicle Patrol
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

    // Server Config
    fun saveServerConfig(config: RuntimeServerConfig) {
        prefs.saveServerConfig(config)
        _uiState.update { it.copy(runtimeConfig = config) }
        refreshLocation()
    }

    fun resetServerConfig() {
        val default = prefs.resetServerConfig()
        _uiState.update { it.copy(runtimeConfig = default) }
        refreshLocation()
    }

    fun syncEmployeesOnline() {
        val state = _uiState.value
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncing = true, syncMessage = "Menyinkronkan data Google Sheet...") }
            val res = repository.syncEmployeesOnline(
                csvUrl = state.runtimeConfig.googleSheetCsvUrl,
                gasUrl = state.runtimeConfig.gasWebAppUrl
            )
            if (res.isSuccess) {
                val employees = res.getOrThrow()
                _uiState.update {
                    it.copy(
                        isSyncing = false,
                        syncMessage = "Berhasil! ${employees.size} petugas tersinkron.",
                        sheetEmployees = employees
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        isSyncing = false,
                        syncMessage = "Sinkronisasi gagal: ${res.exceptionOrNull()?.message ?: "Periksa URL"}"
                    )
                }
            }
        }
    }

    fun saveProfilePhoto(base64: String?) {
        prefs.profilePhotoBase64 = base64
        _uiState.update { it.copy(profilePhotoBase64 = base64) }
    }

    fun updateProfile(name: String, role: String) {
        prefs.employeeName = name
        prefs.employeeRole = role
        _uiState.update { it.copy(nama = name, role = role) }
    }

    fun refreshLocation() {
        val state = _uiState.value
        val config = state.runtimeConfig
        viewModelScope.launch {
            _uiState.update { it.copy(gpsState = GpsUiState.Loading) }
            val result = repository.updateLocation(
                targetLat = config.targetLat,
                targetLng = config.targetLng,
                maxRadiusMeter = config.maxRadiusMeter,
                isRadiusExempt = state.isRadiusExempt
            )
            _uiState.update { it.copy(gpsState = result) }
        }
    }

    fun dismissFeedback() {
        _uiState.update { it.copy(feedback = null) }
    }

    fun updatePermissionState(hasLocation: Boolean, hasCamera: Boolean) {
        _uiState.update {
            it.copy(
                hasLocationPermission = hasLocation,
                hasCameraPermission = hasCamera
            )
        }
    }
}
