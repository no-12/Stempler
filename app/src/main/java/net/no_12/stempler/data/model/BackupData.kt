package net.no_12.stempler.data.model

/** Everything that is stored in the database. */
data class BackupData(
    val locations: List<WorkLocation>,
    val roadDistances: List<RoadDistance>,
    val sessions: List<WorkSession>,
    val absences: List<Absence>,
    val periods: List<WorkPeriod>,
    val vacationAdjustments: List<VacationAdjustment>,
    val profile: UserProfile?
)
