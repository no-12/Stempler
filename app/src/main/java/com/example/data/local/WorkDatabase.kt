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

@Database(
    entities = [WorkSession::class, Absence::class, UserProfile::class, WorkLocation::class,
        WorkPeriod::class, VacationAdjustment::class, RoadDistance::class
    ],
    version = 18,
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

    companion object {
        @Volatile
        private var INSTANCE: WorkDatabase? = null

        fun getDatabase(context: Context): WorkDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: buildDatabase(context, "zeiterfassung_db").also { INSTANCE = it }
            }
        }

        // No destructive fallback: a missing migration must fail loudly instead of
        // silently deleting all recorded working times.
        internal fun buildDatabase(context: Context, name: String): WorkDatabase =
            Room.databaseBuilder(context.applicationContext, WorkDatabase::class.java, name)
                .addMigrations(*MIGRATIONS_TO_V4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10,
                    MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13, MIGRATION_13_14, MIGRATION_14_15,
                    MIGRATION_15_16, MIGRATION_16_17, MIGRATION_17_18
                )
                .build()
    }
}
