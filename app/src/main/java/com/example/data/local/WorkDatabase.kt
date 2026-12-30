package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import com.example.data.model.Transport
import com.example.data.model.Absence
import com.example.data.model.AbsenceType
import com.example.data.model.FederalState
import com.example.data.model.RoadDistance
import com.example.data.model.RoundingMode
import com.example.data.model.UserProfile
import com.example.data.model.VacationAdjustment
import com.example.data.model.WorkLocation
import com.example.data.model.WorkPeriod
import com.example.data.model.WorkSession

class Converters {
    @TypeConverter
    fun fromAbsenceType(type: AbsenceType): String = type.name

    @TypeConverter
    fun toAbsenceType(value: String): AbsenceType =
        try { AbsenceType.valueOf(value) } catch (e: Exception) { AbsenceType.URLAUB }

    @TypeConverter
    fun fromRoundingMode(mode: RoundingMode): String = mode.name

    @TypeConverter
    fun toRoundingMode(value: String): RoundingMode =
        try { RoundingMode.valueOf(value) } catch (e: Exception) { RoundingMode.FIFTEEN_MIN }

    @TypeConverter
    fun fromFederalState(state: FederalState?): String? = state?.name

    @TypeConverter
    fun toFederalState(value: String?): FederalState? =
        FederalState.values().firstOrNull { it.name == value }

    @TypeConverter
    fun fromTransport(transport: Transport?): String? = transport?.displayName

    @TypeConverter
    fun toTransport(value: String?): Transport? = Transport.entries.firstOrNull { it.displayName == value }
}

/** The first version of a release. Every later one needs a migration, see "Datenbank ändern" in README.md. */
internal const val DATABASE_VERSION = 1

@Database(
    entities = [WorkSession::class, Absence::class, UserProfile::class, WorkLocation::class,
        WorkPeriod::class, VacationAdjustment::class, RoadDistance::class
    ],
    version = DATABASE_VERSION,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class WorkDatabase : RoomDatabase() {
    abstract fun workSessionDao(): WorkSessionDao
    abstract fun absenceDao(): AbsenceDao
    abstract fun userProfileDao(): UserProfileDao
    abstract fun workLocationDao(): WorkLocationDao
    abstract fun workPeriodDao(): WorkPeriodDao
    abstract fun vacationAdjustmentDao(): VacationAdjustmentDao
    abstract fun roadDistanceDao(): RoadDistanceDao
    abstract fun backupDao(): BackupDao

    companion object {
        // Before the version started again at 1 the file was called "zeiterfassung_db". Room cannot open
        // that one any more, not even if Android restores it from a backup.
        private const val FILE_NAME = "stempler_db"

        @Volatile
        private var INSTANCE: WorkDatabase? = null

        fun getDatabase(context: Context): WorkDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: buildDatabase(context, FILE_NAME).also { INSTANCE = it }
            }
        }

        // No destructive fallback: a missing migration must fail loudly instead of
        // silently deleting all recorded working times.
        internal fun buildDatabase(context: Context, name: String): WorkDatabase =
            Room.databaseBuilder(context.applicationContext, WorkDatabase::class.java, name)
                .build()
    }
}
