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

            val todayDateKey = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
            val todayMasuk = history.find {
                it.idPegawai.equals(savedId, ignoreCase = true) &&
                    it.dateKey == todayDateKey &&
                    it.jenisAbsen.equals("Masuk", ignoreCase = true)
            }
            val initialShift = if (todayMasuk != null && todayMasuk.shift.isNotBlank()) {
                todayMasuk.shift
            } else {
                savedShift
            }

            _uiState.update {
                it.copy(
                    isLoggedIn = savedLoggedIn,
                    employeeId = savedId,
                    nama = effectiveName,
                    role = effectiveRole,
                    shift = initialShift,
                    idLokasi = effectiveIdLokasi,
                    lokasiKeterangan = effectiveLocation,
                    profilePhotoBase64 = savedPhoto,
                    runtimeConfig = config,
                    sheetEmployees = employees,
                    siteLocations = locations,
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
                refreshAttendanceFromServer()
            } else if (config.googleSheetCsvUrl.isNotBlank()) {
                syncEmployeesOnline()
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
            val effectiveName = matched.nama.ifEmpty { matched.idPegawai }
            val role = matched.role.ifEmpty { "Petugas" }
            val shift = matched.defaultShift.ifEmpty { "pagi" }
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

            _uiState.update {
                it.copy(
                    isLoggedIn = true,
                    isLoginLoading = false,
                    employeeId = matched.idPegawai,
                    nama = effectiveName,
                    role = role,
                    shift = shift,
                    idLokasi = idLokasi,
                    lokasiKeterangan = location,
                    profilePhotoBase64 = userPhoto,
                    isRadiusExempt = AttendanceConfig.isRadiusExempt(role, shift),
                    sheetEmployees = employees,
                    siteLocations = locations,
                    matchedEmployee = matched,
                    loginError = null,
                    loginInputPassword = ""
                )
            }

            refreshLocation()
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
        val role = _uiState.value.role
        val todayDateKey = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
        val todayMasuk = _uiState.value.attendanceHistory.find {
            it.idPegawai.equals(_uiState.value.employeeId, ignoreCase = true) &&
                it.dateKey == todayDateKey &&
                it.jenisAbsen.equals("Masuk", ignoreCase = true)
        }

        if (jenisAbsen.equals("Masuk", ignoreCase = true) && todayMasuk != null) {
            return
        }

        val todayPulang = _uiState.value.attendanceHistory.find {
            it.idPegawai.equals(_uiState.value.employeeId, ignoreCase = true) &&
                it.dateKey == todayDateKey &&
                it.jenisAbsen.equals("Pulang", ignoreCase = true)
        }

        if (jenisAbsen.equals("Pulang", ignoreCase = true) && todayPulang != null) {
            return
        }

        val effectiveShift = if (jenisAbsen.equals("Pulang", ignoreCase = true) && todayMasuk != null && todayMasuk.shift.isNotBlank()) {
            todayMasuk.shift
        } else if (_uiState.value.shift.isNotBlank()) {
            _uiState.value.shift
        } else {
            _uiState.value.matchedEmployee?.defaultShift?.ifBlank { "pagi" } ?: "pagi"
        }

        val isExempt = AttendanceConfig.isRadiusExempt(role, effectiveShift)

        _uiState.update {
            it.copy(
                jenisAbsen = jenisAbsen,
                shift = effectiveShift,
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

            val updatedHistory = repository.saveLocalAttendanceLog(entry)
            if (state.jenisAbsen.equals("Masuk", ignoreCase = true)) {
                prefs.employeeShift = state.shift
            }

            _uiState.update {
                it.copy(
                    isSubmitting = false,
                    attendanceStep = AttendanceStep.HOME,
                    capturedSelfie = null,
                    attendanceHistory = updatedHistory,
                    shift = state.shift,
                    feedback = SubmissionFeedback(
                        isSuccess = result.isOk,
                        title = if (result.isOk) {
                            if (state.jenisAbsen.equals("Pulang", ignoreCase = true)) "Kerja Bagus!" else "Absensi Berhasil!"
                        } else "Pemberitahuan",
                        message = if (result.isOk && state.jenisAbsen.equals("Pulang", ignoreCase = true)) {
                            "Kerja bagus! Absen pulang berhasil dicatat. Tugas Anda hari ini telah selesai, selamat beristirahat!"
                        } else {
                            result.message
                        }
                    )
                )
            }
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
                _uiState.update {
                    it.copy(
                        isSyncing = false,
                        attendanceHistory = logs,
                        syncMessage = "Data absensi berhasil diperbarui dari server."
                    )
                }
            } else {
                syncEmployeesOnline()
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

                    _uiState.update {
                        it.copy(
                            isSyncing = false,
                            syncMessage = "Berhasil! ${employees.size} petugas tersinkron.",
                            sheetEmployees = employees,
                            siteLocations = locations,
                            matchedEmployee = matched,
                            nama = dbName,
                            role = dbRole,
                            idLokasi = dbIdLokasi,
                            lokasiKeterangan = dbLocation,
                            isRadiusExempt = AttendanceConfig.isRadiusExempt(dbRole, it.shift)
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            isSyncing = false,
                            syncMessage = "Berhasil! ${employees.size} petugas tersinkron.",
                            sheetEmployees = employees,
                            siteLocations = locations
                        )
                    }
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
                _uiState.update {
                    it.copy(
                        isSyncing = false,
                        sheetEmployees = employees,
                        siteLocations = locations,
                        attendanceHistory = logs,
                        syncMessage = "Berhasil! ${employees.size} petugas & ${logs.size} catatan diimpor."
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

    fun refreshLocation() {
        val state = _uiState.value
        val config = state.runtimeConfig
        val matchedSite = state.siteLocations.find {
            (state.idLokasi.isNotBlank() && it.idLokasi.equals(state.idLokasi, ignoreCase = true)) ||
                (state.lokasiKeterangan.isNotBlank() && it.namaLokasi.equals(state.lokasiKeterangan, ignoreCase = true))
        }
        val effectiveLat = if (config.hasCustomLocationOverride) {
            config.targetLat
        } else {
            matchedSite?.latitude ?: state.matchedEmployee?.siteLatitude ?: config.targetLat
        }
        val effectiveLng = if (config.hasCustomLocationOverride) {
            config.targetLng
        } else {
            matchedSite?.longitude ?: state.matchedEmployee?.siteLongitude ?: config.targetLng
        }
        val effectiveRadius = if (config.hasCustomLocationOverride) {
            config.maxRadiusMeter
        } else {
            matchedSite?.radiusMeter ?: state.matchedEmployee?.siteRadiusMeter ?: config.maxRadiusMeter
        }

        viewModelScope.launch {
            _uiState.update { it.copy(gpsState = GpsUiState.Loading) }
            val result = repository.updateLocation(
                targetLat = effectiveLat,
                targetLng = effectiveLng,
                maxRadiusMeter = effectiveRadius,
                isRadiusExempt = state.isRadiusExempt
            )

            // Automatically detect location name based on officer location/GPS
            var autoLocationName = state.lokasiKeterangan
            var autoLocationId = state.idLokasi

            if (result is GpsUiState.Available) {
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
                    autoLocationName = nearestSite.namaLokasi
                    autoLocationId = nearestSite.idLokasi
                }
            }

            if (autoLocationName.isBlank()) {
                autoLocationName = state.matchedEmployee?.siteName?.ifBlank { null }
                    ?: state.matchedEmployee?.defaultLocation?.ifBlank { null }
                    ?: "Management Office"
            }

            prefs.employeeLocation = autoLocationName
            if (autoLocationId.isNotBlank()) {
                prefs.employeeLocationId = autoLocationId
            }

            _uiState.update {
                it.copy(
                    gpsState = result,
                    lokasiKeterangan = autoLocationName,
                    idLokasi = autoLocationId
                )
            }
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

    fun showHistoryDialog(show: Boolean) {
        _uiState.update { it.copy(showHistoryDialog = show) }
    }
}
