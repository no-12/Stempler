package com.example.ui

import android.app.Application
import android.location.Location
import android.nfc.NfcAdapter
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.WorkDatabase
import com.example.data.model.Absence
import com.example.data.model.AbsenceType
import com.example.data.model.RoundingMode
import com.example.data.model.UserProfile
import com.example.data.model.WorkLocation
import com.example.data.model.WorkPeriod
import com.example.data.model.WorkSession
import com.example.data.repository.TagScanResult
import com.example.data.repository.WorkRepository
import com.example.location.LocationHelper
import com.example.util.NfcScanComponent
import com.example.util.TimeUtils
import com.example.util.WorkBalance
import com.example.util.WorkSchedule
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.GregorianCalendar
import java.util.Locale

data class MonthOverviewData(
    val year: Int,
    val month: Int, // 1 - 12
    val monthName: String,
    val totalWorkedMinutesExact: Int,
    val totalWorkedMinutesRounded: Int,
    val totalWorkedHoursExact: Double,
    val totalWorkedHoursRounded: Double,
    val targetHours: Double,
    val overtimeHours: Double, // positive = surplus, negative = deficit
    val balanceUntil: String?, // last day included in target and overtime
    val sickDaysCount: Double,
    val vacationDaysCount: Double,
    val locationDistribution: Map<Long, Int>, // location id to days
    val sessionsInMonth: List<WorkSession>
)

data class YearOverviewData(
    val year: Int,
    val totalWorkedHoursExact: Double,
    val totalWorkedHoursRounded: Double,
    val targetHours: Double,
    val overtimeHours: Double,
    val balanceUntil: String?,
    val totalSickDays: Double,
    val totalVacationDays: Double,
    val locationDistribution: Map<Long, Int>
)

/** What a tag is being read for. */
sealed interface TagTarget {
    /** The tag in the profile; the position decides the workplace. */
    data object AnyPlace : TagTarget
    data class Location(val id: Long, val name: String) : TagTarget
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val db = WorkDatabase.getDatabase(application)
    private val repository = WorkRepository(db)
    private val locationHelper = LocationHelper(application)

    val activeSession: StateFlow<WorkSession?> = repository.activeSession
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val allSessions: StateFlow<List<WorkSession>> = repository.allSessions
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allAbsences: StateFlow<List<Absence>> = repository.allAbsences
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allLocations: StateFlow<List<WorkLocation>> = repository.allLocations
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val profile: StateFlow<UserProfile> = repository.profile
        .combine(MutableStateFlow(UserProfile())) { dbProfile, defaultProfile ->
            dbProfile ?: defaultProfile
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, UserProfile())

    val schedule: StateFlow<WorkSchedule> = repository.schedule
        .stateIn(viewModelScope, SharingStarted.Eagerly, WorkSchedule())

    val vacationAdjustments: StateFlow<Map<Int, Double>> = repository.vacationAdjustments
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    // Live counter for ongoing session duration in seconds
    private val _liveDurationSeconds = MutableStateFlow(0L)
    val liveDurationSeconds: StateFlow<Long> = _liveDurationSeconds.asStateFlow()

    // Suggested by the position
    private val _suggestedLocationId = MutableStateFlow<Long?>(null)
    val suggestedLocationId: StateFlow<Long?> = _suggestedLocationId.asStateFlow()

    // Last determined position (latitude, longitude)
    private val _deviceCoordinates = MutableStateFlow<Pair<Double, Double>?>(null)
    val deviceCoordinates: StateFlow<Pair<Double, Double>?> = _deviceCoordinates.asStateFlow()
    private var suggestionJob: Job? = null

    // Event notifications for RFID scans / UI toasts
    private val _notificationMessage = MutableSharedFlow<String>()
    val notificationMessage: SharedFlow<String> = _notificationMessage.asSharedFlow()

    // While set, the next scanned tag is only read for this target and does not stamp
    private val _learningTagFor = MutableStateFlow<TagTarget?>(null)
    val learningTagFor: StateFlow<TagTarget?> = _learningTagFor.asStateFlow()

    // Read for the profile, which is only stored when the user saves it
    private val _learnedTagUid = MutableStateFlow<String?>(null)
    val learnedTagUid: StateFlow<String?> = _learnedTagUid.asStateFlow()

    /** Whether the app wants to receive tags while it is in the foreground. */
    val isNfcNeeded: StateFlow<Boolean> = combine(
        repository.hasRegisteredTag.onStart { emit(false) },
        _learningTagFor
    ) { hasTag, target ->
        hasTag || target != null
    }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private var lastScannedUid: String? = null
    private var lastScanMillis = 0L

    // Overview filter: Year & Month
    private val currentCalendar = Calendar.getInstance()
    private val _selectedYear = MutableStateFlow(currentCalendar.get(Calendar.YEAR))
    val selectedYear: StateFlow<Int> = _selectedYear.asStateFlow()

    private val _selectedMonth = MutableStateFlow(currentCalendar.get(Calendar.MONTH) + 1) // 1-12
    val selectedMonth: StateFlow<Int> = _selectedMonth.asStateFlow()

    init {
        // Initialize default profile and default locations (Home, Office)
        viewModelScope.launch {
            repository.ensureDefaultLocationsAndProfile()
            refreshSuggestedLocation()
        }

        viewModelScope.launch {
            repository.hasRegisteredTag.collect {
                NfcScanComponent.setEnabled(application, enabled = it)
            }
        }

        // Live timer tick every 1 second
        viewModelScope.launch {
            while (true) {
                val current = activeSession.value
                if (current != null) {
                    val now = System.currentTimeMillis()
                    val totalSec = ((now - current.startTimeMillis) / 1000L).coerceAtLeast(0)
                    var pauseSec = (current.pauseDurationMinutes * 60).toLong()
                    if (current.currentPauseStartMillis != null) {
                        pauseSec += ((now - current.currentPauseStartMillis) / 1000L).coerceAtLeast(0)
                    }
                    _liveDurationSeconds.value = (totalSec - pauseSec).coerceAtLeast(0)
                } else {
                    _liveDurationSeconds.value = 0L
                }
                delay(1000L)
            }
        }
    }

    fun setSelectedPeriod(year: Int, month: Int) {
        _selectedYear.value = year
        _selectedMonth.value = month
    }

    fun refreshSuggestedLocation() {
        suggestionJob?.cancel()
        suggestionJob = viewModelScope.launch {
            val locations = repository.getActiveLocations()
            // Determining the position can take a while, never suggest a deleted location meanwhile
            if (locations.none { it.id == _suggestedLocationId.value }) {
                _suggestedLocationId.value = LocationHelper.suggestLocation(locations, null).id
            }
            _suggestedLocationId.value = LocationHelper.suggestLocation(locations, determineLocation()).id
        }
    }

    private suspend fun determineLocation(): Location? =
        locationHelper.currentLocation()?.also { _deviceCoordinates.value = it.latitude to it.longitude }

    fun startWork(location: WorkLocation, tagUid: String? = null, transportation: String? = null) {
        viewModelScope.launch {
            if (repository.startWork(location.id, tagUid, transportation) != null) {
                vibrateFeedback()
                val transportInfo = if (!transportation.isNullOrBlank()) " (${TimeUtils.getTransportEmoji(transportation)} $transportation)" else ""
                _notificationMessage.emit("Arbeitszeit gestartet an: ${location.name}$transportInfo")
            }
        }
    }

    fun pauseWork() {
        viewModelScope.launch {
            val session = activeSession.value ?: return@launch
            repository.pauseWork(session)
            vibrateFeedback()
            _notificationMessage.emit("Pause gestartet")
        }
    }

    fun resumeWork() {
        viewModelScope.launch {
            val session = activeSession.value ?: return@launch
            repository.resumeWork(session)
            vibrateFeedback()
            _notificationMessage.emit("Pause beendet – Weiter geht's!")
        }
    }

    fun stopWork(notes: String = "") {
        viewModelScope.launch {
            val session = activeSession.value ?: return@launch
            repository.stopWork(session, notes.ifBlank { null })
            vibrateFeedback()
            _notificationMessage.emit("Arbeitstag beendet und gespeichert")
        }
    }

    /**
     * Handles an incoming RFID / NFC tag scan.
     * Automatically suggests the location from coordinates and configured locations.
     */
    fun handleRfidScan(tagUid: String) {
        // Holding a tag to the phone can report it several times in a row
        val now = SystemClock.elapsedRealtime()
        if (tagUid == lastScannedUid && now - lastScanMillis < SCAN_DEBOUNCE_MILLIS) return
        lastScannedUid = tagUid
        lastScanMillis = now

        _learningTagFor.value?.let { target ->
            _learningTagFor.value = null
            vibrateFeedback()
            learnTag(tagUid, target)
            return
        }

        viewModelScope.launch {
            val result = repository.handleTagScan(tagUid) { locations ->
                LocationHelper.suggestLocation(locations, locationHelper.recentLocation())
            }
            val message = when (result) {
                is TagScanResult.Started -> {
                    val transport = result.session.transportation
                    val transportInfo = if (transport != null) " (${TimeUtils.getTransportEmoji(transport)} $transport)" else ""
                    "RFID-Tag erkannt: $tagUid\nEingestempelt (${result.location.name}$transportInfo)"
                }
                TagScanResult.Resumed -> "RFID-Tag erkannt: $tagUid\nPause beendet"
                TagScanResult.Stopped -> "RFID-Tag erkannt: $tagUid\nAusgestempelt und Feierabend!"
                TagScanResult.UnknownTag -> return@launch
            }
            vibrateFeedback()
            _notificationMessage.emit(message)

            // The stamp must not wait for the position, so an unknown one is looked up afterwards
            if (result is TagScanResult.Started && !result.isPlaceFixedByTag) {
                val position = determineLocation() ?: return@launch
                val place = LocationHelper.suggestLocation(repository.getActiveLocations(), position)
                if (repository.correctLocation(result.session, place)) {
                    _notificationMessage.emit("Arbeitsort per Standort angepasst: ${place.name}")
                }
            }
        }
    }

    private fun learnTag(tagUid: String, target: TagTarget) {
        viewModelScope.launch {
            when (target) {
                TagTarget.AnyPlace -> {
                    _learnedTagUid.value = tagUid
                    _notificationMessage.emit("Tag eingelesen. Zum Übernehmen bitte das Profil speichern.")
                }
                is TagTarget.Location -> {
                    val previous = repository.assignTag(target.id, tagUid)
                    val hint = if (previous != null) ", bisher '${previous.name}'" else ""
                    _notificationMessage.emit("Tag für '${target.name}' gespeichert$hint")
                }
            }
        }
    }

    fun removeTag(location: WorkLocation) {
        viewModelScope.launch {
            repository.removeTag(location.id)
            _notificationMessage.emit("Tag von '${location.name}' entfernt")
        }
    }

    fun startLearningTag(target: TagTarget) {
        val adapter = NfcAdapter.getDefaultAdapter(getApplication())
        val problem = when {
            adapter == null -> "Dieses Gerät unterstützt kein NFC"
            !adapter.isEnabled -> "Bitte zuerst NFC in den Android-Einstellungen einschalten"
            else -> null
        }
        if (problem == null) {
            _learningTagFor.value = target
        } else {
            viewModelScope.launch { _notificationMessage.emit(problem) }
        }
    }

    fun stopLearningTag() {
        _learningTagFor.value = null
    }

    fun onLearnedTagShown() {
        _learnedTagUid.value = null
    }

    fun updateSession(session: WorkSession) {
        viewModelScope.launch {
            repository.updateSession(session)
            _notificationMessage.emit("Eintrag aktualisiert")
        }
    }

    fun deleteSession(sessionId: Long) {
        viewModelScope.launch {
            repository.deleteSession(sessionId)
            _notificationMessage.emit("Eintrag gelöscht")
        }
    }

    fun addManualSession(
        date: String,
        startMillis: Long,
        endMillis: Long,
        pauseMinutes: Int,
        locationId: Long,
        transportation: String?,
        notes: String
    ) {
        viewModelScope.launch {
            val session = WorkSession(
                date = date,
                startTimeMillis = startMillis,
                endTimeMillis = endMillis,
                pauseDurationMinutes = pauseMinutes,
                locationId = locationId,
                transportation = transportation,
                notes = notes
            )
            repository.insertManualSession(session)
            _notificationMessage.emit("Arbeitszeit manuell nachgetragen")
        }
    }

    fun saveProfile(updated: UserProfile) {
        viewModelScope.launch {
            repository.saveProfile(updated)
            refreshSuggestedLocation()
            _notificationMessage.emit("Profil gespeichert")
        }
    }

    fun savePeriod(period: WorkPeriod) {
        viewModelScope.launch {
            _notificationMessage.emit(
                if (repository.savePeriod(period)) "Arbeitszeit gespeichert"
                else "An diesem Tag beginnt schon ein anderer Zeitraum"
            )
        }
    }

    fun deletePeriod(period: WorkPeriod) {
        viewModelScope.launch {
            if (repository.deletePeriod(period)) _notificationMessage.emit("Zeitraum gelöscht")
        }
    }

    fun saveVacationAdjustment(year: Int, days: Double) {
        viewModelScope.launch {
            repository.saveVacationAdjustment(year, days)
            _notificationMessage.emit("Urlaubskorrektur für $year gespeichert")
        }
    }

    // --- Dynamic Locations Management ---

    fun addLocation(name: String, assignCurrentCoordinates: Boolean, isHome: Boolean) {
        viewModelScope.launch {
            val position = if (assignCurrentCoordinates) determineLocation() else null
            if (!repository.insertLocation(name.trim(), position?.latitude, position?.longitude, isHome)) {
                _notificationMessage.emit("Location '${name.trim()}' gibt es bereits")
                return@launch
            }
            refreshSuggestedLocation()
            val hint = if (assignCurrentCoordinates && position == null) " – Standort konnte nicht ermittelt werden" else ""
            _notificationMessage.emit("Location '${name.trim()}' hinzugefügt$hint")
        }
    }

    fun deleteLocation(location: WorkLocation) {
        viewModelScope.launch {
            val active = repository.getActiveLocations()
            if (location.isHome && active.count { it.isHome } <= 1) {
                _notificationMessage.emit("Home hat einen Sonderstatus als Referenz-Standort und kann nicht gelöscht werden.")
                return@launch
            }
            if (active.size <= 1) {
                _notificationMessage.emit("Mindestens eine Location muss erhalten bleiben.")
                return@launch
            }
            val isArchived = repository.deleteLocation(location)
            refreshSuggestedLocation()
            _notificationMessage.emit(
                if (isArchived) "'${location.name}' archiviert, vorhandene Einträge behalten den Ort"
                else "Location '${location.name}' entfernt"
            )
        }
    }

    fun renameLocation(location: WorkLocation, name: String) {
        viewModelScope.launch {
            _notificationMessage.emit(
                if (repository.renameLocation(location.id, name.trim())) "'${location.name}' heißt jetzt '${name.trim()}'"
                else "Location '${name.trim()}' gibt es bereits"
            )
        }
    }

    fun restoreLocation(location: WorkLocation) {
        viewModelScope.launch {
            _notificationMessage.emit(
                if (repository.restoreLocation(location)) "'${location.name}' ist wieder auswählbar"
                else "Location '${location.name}' gibt es bereits"
            )
        }
    }

    fun assignCurrentLocationTo(location: WorkLocation) {
        viewModelScope.launch {
            val position = determineLocation()
            if (position == null) {
                _notificationMessage.emit("Standort konnte nicht ermittelt werden (Berechtigung und Ortung prüfen)")
                return@launch
            }
            repository.updateCoordinates(location.id, position.latitude, position.longitude)
            refreshSuggestedLocation()
            _notificationMessage.emit("Standort für '${location.name}' aktualisiert")
        }
    }

    fun updateLocationCoordinates(location: WorkLocation, lat: Double, lng: Double) {
        viewModelScope.launch {
            repository.updateCoordinates(location.id, lat, lng)
            refreshSuggestedLocation()
            _notificationMessage.emit("Koordinaten für '${location.name}' auf der Karte gespeichert")
        }
    }

    // --- Absences ---

    fun addAbsence(absence: Absence) {
        viewModelScope.launch {
            repository.insertAbsence(absence)
            _notificationMessage.emit("${absence.type.displayName} hinzugefügt")
        }
    }

    fun deleteAbsence(absence: Absence) {
        viewModelScope.launch {
            repository.deleteAbsence(absence)
            _notificationMessage.emit("Abwesenheit gelöscht")
        }
    }

    // --- Overviews ---

    fun calculateMonthlyOverview(
        sessions: List<WorkSession>,
        absences: List<Absence>,
        schedule: WorkSchedule,
        year: Int,
        month: Int
    ): MonthOverviewData {
        val monthPrefix = String.format(Locale.ROOT, "%04d-%02d", year, month)
        val sessionsInMonth = sessions.filter { it.date.startsWith(monthPrefix) }

        var totalNetMinutesExact = 0
        var totalNetMinutesRounded = 0

        sessionsInMonth.forEach { session ->
            val netMin = TimeUtils.calculateNetMinutes(session)
            totalNetMinutesExact += netMin
            val roundedMin = TimeUtils.roundMinutes(netMin, schedule.roundingAt(session.date))
            totalNetMinutesRounded += roundedMin

        }

        val (from, to) = WorkBalance.monthRange(year, month)
        val balance = WorkBalance.calculate(sessions, absences, schedule, from, to)

        val monthName = SimpleDateFormat("MMMM", Locale.GERMAN).format(GregorianCalendar(year, month - 1, 1).time)

        return MonthOverviewData(
            year = year,
            month = month,
            monthName = monthName,
            totalWorkedMinutesExact = totalNetMinutesExact,
            totalWorkedMinutesRounded = totalNetMinutesRounded,
            totalWorkedHoursExact = totalNetMinutesExact / 60.0,
            totalWorkedHoursRounded = totalNetMinutesRounded / 60.0,
            targetHours = balance.targetHours,
            overtimeHours = balance.overtimeHours,
            balanceUntil = balance.countedUntil,
            sickDaysCount = WorkBalance.absenceDays(absences, AbsenceType.KRANKHEIT, schedule, from, to),
            vacationDaysCount = WorkBalance.absenceDays(absences, AbsenceType.URLAUB, schedule, from, to),
            locationDistribution = daysPerLocation(sessionsInMonth),
            sessionsInMonth = sessionsInMonth
        )
    }

    fun calculateYearlyOverview(
        sessions: List<WorkSession>,
        absences: List<Absence>,
        schedule: WorkSchedule,
        year: Int
    ): YearOverviewData {
        val yearPrefix = String.format(Locale.ROOT, "%04d", year)
        val sessionsInYear = sessions.filter { it.date.startsWith(yearPrefix) }

        var totalNetMinutesExact = 0
        var totalNetMinutesRounded = 0

        sessionsInYear.forEach { session ->
            val netMin = TimeUtils.calculateNetMinutes(session)
            totalNetMinutesExact += netMin
            val roundedMin = TimeUtils.roundMinutes(netMin, schedule.roundingAt(session.date))
            totalNetMinutesRounded += roundedMin
        }

        val (from, to) = WorkBalance.yearRange(year)
        val balance = WorkBalance.calculate(sessions, absences, schedule, from, to)

        return YearOverviewData(
            year = year,
            totalWorkedHoursExact = totalNetMinutesExact / 60.0,
            totalWorkedHoursRounded = totalNetMinutesRounded / 60.0,
            targetHours = balance.targetHours,
            overtimeHours = balance.overtimeHours,
            balanceUntil = balance.countedUntil,
            totalSickDays = WorkBalance.absenceDays(absences, AbsenceType.KRANKHEIT, schedule, from, to),
            totalVacationDays = WorkBalance.absenceDays(absences, AbsenceType.URLAUB, schedule, from, to),
            locationDistribution = daysPerLocation(sessionsInYear)
        )
    }

    private fun daysPerLocation(sessions: List<WorkSession>): Map<Long, Int> =
        sessions.groupBy { it.locationId }.mapValues { (_, entries) -> entries.distinctBy { it.date }.size }

    @Suppress("DEPRECATION")
    private fun vibrateFeedback() {
        try {
            val vibrator = getApplication<Application>().getSystemService(Application.VIBRATOR_SERVICE) as? Vibrator
            if (vibrator != null && vibrator.hasVibrator()) {
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                    vibrator.vibrate(VibrationEffect.createOneShot(120, VibrationEffect.DEFAULT_AMPLITUDE))
                } else {
                    vibrator.vibrate(120)
                }
            }
        } catch (e: Exception) {
            // Non-fatal
        }
    }

    private companion object {
        const val SCAN_DEBOUNCE_MILLIS = 3000L
    }
}
