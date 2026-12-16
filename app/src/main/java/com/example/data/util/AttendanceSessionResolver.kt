package com.example.data.util

import com.example.data.config.AttendanceConfig
import com.example.data.model.AttendanceLogEntry
import java.text.SimpleDateFormat
import java.util.*

data class AttendanceSession(
    val sessionDateKey: String,
    val masuk: AttendanceLogEntry?,
    val pulang: AttendanceLogEntry?,
    val isCrossDay: Boolean
)

data class CurrentShiftStatus(
    val activeMasuk: AttendanceLogEntry?,
    val displayMasuk: AttendanceLogEntry?,
    val displayPulang: AttendanceLogEntry?,
    val isCrossDay: Boolean,
    val canClockIn: Boolean,
    val canClockOut: Boolean,
    val kerjaBagusUntilLabel: String? = null
)

object AttendanceSessionResolver {
    const val MAX_SHIFT_WINDOW_MS = 24L * 60L * 60L * 1000L

    private val MONTHS_SHORT = listOf(
        "Jan", "Feb", "Mar", "Apr", "Mei", "Jun",
        "Jul", "Agu", "Sep", "Okt", "Nov", "Des"
    )

    fun pairSessions(userLogs: List<AttendanceLogEntry>): List<AttendanceSession> {
        if (userLogs.isEmpty()) return emptyList()

        val chronological = userLogs.sortedBy {
            CsvParser.parseSortTimestamp(it.dateKey, it.timeLabel)
        }

        val sessions = mutableListOf<AttendanceSession>()
        var openMasuk: AttendanceLogEntry? = null
        var openMasukTs = 0L

        for (log in chronological) {
            val ts = CsvParser.parseSortTimestamp(log.dateKey, log.timeLabel)
            when {
                log.jenisAbsen.equals("Masuk", ignoreCase = true) -> {
                    if (openMasuk != null) {
                        sessions.add(
                            AttendanceSession(
                                sessionDateKey = openMasuk.dateKey,
                                masuk = openMasuk,
                                pulang = null,
                                isCrossDay = false
                            )
                        )
                    }
                    openMasuk = log
                    openMasukTs = ts
                }
                log.jenisAbsen.equals("Pulang", ignoreCase = true) -> {
                    val currentMasuk = openMasuk
                    if (currentMasuk != null && ts >= openMasukTs && (ts - openMasukTs) <= MAX_SHIFT_WINDOW_MS) {
                        sessions.add(
                            AttendanceSession(
                                sessionDateKey = currentMasuk.dateKey,
                                masuk = currentMasuk,
                                pulang = log,
                                isCrossDay = currentMasuk.dateKey != log.dateKey
                            )
                        )
                        openMasuk = null
                        openMasukTs = 0L
                    } else {
                        if (currentMasuk != null) {
                            sessions.add(
                                AttendanceSession(
                                    sessionDateKey = currentMasuk.dateKey,
                                    masuk = currentMasuk,
                                    pulang = null,
                                    isCrossDay = false
                                )
                            )
                            openMasuk = null
                            openMasukTs = 0L
                        }
                        sessions.add(
                            AttendanceSession(
                                sessionDateKey = log.dateKey,
                                masuk = null,
                                pulang = log,
                                isCrossDay = false
                            )
                        )
                    }
                }
            }
        }

        if (openMasuk != null) {
            sessions.add(
                AttendanceSession(
                    sessionDateKey = openMasuk.dateKey,
                    masuk = openMasuk,
                    pulang = null,
                    isCrossDay = false
                )
            )
        }

        return sessions
    }

    fun resolveCrossDayKerjaBagusCutoffMs(session: AttendanceSession): Long? {
        val pulangDateKey = session.pulang?.dateKey ?: return null
        val dateParts = pulangDateKey.trim().split("-")
        if (dateParts.size != 3) return null
        val year = dateParts[0].toIntOrNull() ?: return null
        val month = (dateParts[1].toIntOrNull() ?: return null) - 1
        val day = dateParts[2].toIntOrNull() ?: return null

        val rawShift = session.masuk?.shift?.ifBlank { null } ?: session.pulang.shift
        val normalizedShift = AttendanceConfig.normalizeShiftId(rawShift)
        val masukParts = session.masuk?.timeLabel?.trim()?.split(":")
        val masukHour = masukParts?.getOrNull(0)?.toIntOrNull()
        val masukMin = masukParts?.getOrNull(1)?.toIntOrNull() ?: 0

        val (startHour, startMinute) = when {
            normalizedShift == "malam" ->
                AttendanceConfig.NIGHT_SHIFT_START_HOUR to AttendanceConfig.NIGHT_SHIFT_START_MINUTE
            normalizedShift == "sore" && (masukHour == null || masukHour < 18) -> 14 to 0
            masukHour != null && masukHour in 16..20 -> masukHour to masukMin
            else -> AttendanceConfig.NIGHT_SHIFT_START_HOUR to AttendanceConfig.NIGHT_SHIFT_START_MINUTE
        }

        val cal = Calendar.getInstance().apply {
            set(year, month.coerceIn(0, 11), day.coerceIn(1, 31), startHour, startMinute, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis - (AttendanceConfig.CROSS_DAY_CARD_CUTOFF_HOURS_BEFORE_WORK * 60L * 60L * 1000L)
    }

    fun formatHourMinute(timeMs: Long): String {
        return SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(timeMs))
    }

    fun resolveCurrentStatus(
        userLogs: List<AttendanceLogEntry>,
        nowMs: Long = System.currentTimeMillis()
    ): CurrentShiftStatus {
        val todayDateKey = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date(nowMs))
        val sessions = pairSessions(userLogs)

        // 1. Active open Masuk (either today, or cross-day from yesterday within 24 hours)
        val latestOpen = sessions.lastOrNull { it.masuk != null && it.pulang == null }
        val openMasuk = latestOpen?.masuk
        if (openMasuk != null) {
            val openTs = CsvParser.parseSortTimestamp(openMasuk.dateKey, openMasuk.timeLabel)
            val isSameDay = openMasuk.dateKey == todayDateKey
            val isActiveCrossDay = openMasuk.dateKey < todayDateKey &&
                openTs > 0L &&
                (nowMs - openTs) in 0L..MAX_SHIFT_WINDOW_MS

            if (isSameDay || isActiveCrossDay) {
                return CurrentShiftStatus(
                    activeMasuk = openMasuk,
                    displayMasuk = openMasuk,
                    displayPulang = null,
                    isCrossDay = !isSameDay,
                    canClockIn = false,
                    canClockOut = true
                )
            }
        }

        // 2. Completed shift that started today
        val todayCompleted = sessions.lastOrNull {
            it.masuk?.dateKey == todayDateKey && it.pulang != null
        }
        if (todayCompleted != null) {
            return CurrentShiftStatus(
                activeMasuk = null,
                displayMasuk = todayCompleted.masuk,
                displayPulang = todayCompleted.pulang,
                isCrossDay = todayCompleted.isCrossDay,
                canClockIn = false,
                canClockOut = false
            )
        }

        // 3. Cross-day shift that started earlier and clocked out today
        // Show "Kerja Bagus" card until H-2 hours before the next night shift starts
        val crossDayCompletedToday = sessions.lastOrNull {
            it.masuk != null && it.pulang?.dateKey == todayDateKey && it.masuk.dateKey != todayDateKey
        }
        if (crossDayCompletedToday != null) {
            val cutoffMs = resolveCrossDayKerjaBagusCutoffMs(crossDayCompletedToday)
            if (cutoffMs == null || nowMs < cutoffMs) {
                return CurrentShiftStatus(
                    activeMasuk = null,
                    displayMasuk = crossDayCompletedToday.masuk,
                    displayPulang = crossDayCompletedToday.pulang,
                    isCrossDay = true,
                    canClockIn = true,
                    canClockOut = false,
                    kerjaBagusUntilLabel = cutoffMs?.let { formatHourMinute(it) }
                )
            }
        }

        // 4. Unpaired Pulang recorded today
        val unpairedPulangToday = sessions.lastOrNull {
            it.masuk == null && it.pulang?.dateKey == todayDateKey
        }
        if (unpairedPulangToday != null) {
            return CurrentShiftStatus(
                activeMasuk = null,
                displayMasuk = null,
                displayPulang = unpairedPulangToday.pulang,
                isCrossDay = false,
                canClockIn = true,
                canClockOut = false
            )
        }

        // 5. Fresh state (no shift today and no active cross-day shift)
        return CurrentShiftStatus(
            activeMasuk = null,
            displayMasuk = null,
            displayPulang = null,
            isCrossDay = false,
            canClockIn = true,
            canClockOut = true
        )
    }

    fun resolveClockOutShift(
        openMasuk: AttendanceLogEntry?,
        savedMasukShift: String? = null,
        savedMasukDateKey: String? = null,
        currentUiShift: String = "",
        defaultShift: String? = null,
        todayDateKey: String = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
    ): String {
        val openShift = openMasuk?.shift?.trim().orEmpty()
        if (openShift.isNotEmpty()) {
            return openShift
        }

        val persistedShift = savedMasukShift?.trim().orEmpty()
        if (persistedShift.isNotEmpty()) {
            val persistedDate = savedMasukDateKey?.trim().orEmpty()
            val openDate = openMasuk?.dateKey?.trim().orEmpty()
            val matchesOpenDate = openDate.isNotEmpty() && (persistedDate.isEmpty() || persistedDate == openDate)
            val matchesToday = openDate.isEmpty() && (persistedDate.isEmpty() || persistedDate == todayDateKey)
            if (matchesOpenDate || matchesToday) {
                return persistedShift
            }
        }

        val uiShift = currentUiShift.trim()
        if (uiShift.isNotEmpty()) {
            return uiShift
        }

        val fallback = defaultShift?.trim().orEmpty()
        if (fallback.isNotEmpty()) {
            return fallback
        }

        return "pagi"
    }

    fun formatShortDate(dateKey: String): String {
        val parts = dateKey.trim().split("-")
        if (parts.size != 3) return dateKey
        val day = parts[2].toIntOrNull() ?: return dateKey
        val monthIdx = (parts[1].toIntOrNull() ?: 1) - 1
        val monthStr = MONTHS_SHORT.getOrElse(monthIdx) { parts[1] }
        return "$day $monthStr"
    }
}
