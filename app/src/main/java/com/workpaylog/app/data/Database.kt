package com.workpaylog.app.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.Update
import com.workpaylog.app.domain.WorkStatus
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

/** One job or client, with the defaults used to pre-fill a day. */
@Entity(tableName = "profiles")
data class Profile(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val currency: String,
    val dayRateMinor: Long,
    val standardMinutes: Int,
    val overtimePercent: Int = 100,
)

/** One day for one job. The unique index guarantees a day is never counted twice. */
@Entity(
    tableName = "entries",
    foreignKeys = [
        ForeignKey(
            entity = Profile::class,
            parentColumns = ["id"],
            childColumns = ["profileId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["profileId", "date"], unique = true), Index("date")],
)
data class WorkEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long,
    val date: LocalDate,
    val status: WorkStatus,
    /** Minute of the day; null when hours were typed in directly. */
    val startMinute: Int? = null,
    val endMinute: Int? = null,
    val breakMinutes: Int = 0,
    val workedMinutes: Int,
    val payMinor: Long,
    /** True when the payment was changed by hand for this day. */
    val payOverridden: Boolean = false,
    val note: String = "",
)

/** Which monthly notes still have to be written. Survives crashes and restarts. */
@Entity(tableName = "month_sync")
data class MonthSync(
    /** yyyy-MM */
    @PrimaryKey val month: String,
    val dirty: Boolean,
    /** Goes up on every change, so a change made during a write is not marked as written. */
    val revision: Int,
)

class Converters {
    @TypeConverter fun toDate(day: Long?): LocalDate? = day?.let(LocalDate::ofEpochDay)
    @TypeConverter fun fromDate(date: LocalDate?): Long? = date?.toEpochDay()
}

@Dao
interface WorkDao {
    @Query("SELECT * FROM profiles ORDER BY id")
    fun profiles(): Flow<List<Profile>>

    @Query("SELECT * FROM profiles ORDER BY id")
    suspend fun profilesNow(): List<Profile>

    @Query("SELECT * FROM profiles WHERE id = :id")
    suspend fun profile(id: Long): Profile?

    @Insert suspend fun insertProfile(profile: Profile): Long
    @Update suspend fun updateProfile(profile: Profile)

    @Query("DELETE FROM profiles WHERE id = :id")
    suspend fun deleteProfile(id: Long)

    @Query("SELECT COUNT(*) FROM entries WHERE profileId = :profileId")
    suspend fun entryCount(profileId: Long): Int

    @Query("SELECT * FROM entries WHERE profileId = :profileId AND date BETWEEN :from AND :to ORDER BY date")
    fun entries(profileId: Long, from: LocalDate, to: LocalDate): Flow<List<WorkEntry>>

    @Query("SELECT * FROM entries WHERE date BETWEEN :from AND :to ORDER BY date")
    suspend fun allEntries(from: LocalDate, to: LocalDate): List<WorkEntry>

    @Query("SELECT * FROM entries WHERE profileId = :profileId AND date = :date")
    suspend fun entryOn(profileId: Long, date: LocalDate): WorkEntry?

    @Query("SELECT * FROM entries WHERE id = :id")
    suspend fun entry(id: Long): WorkEntry?

    @Query("SELECT DISTINCT date FROM entries WHERE profileId = :profileId")
    suspend fun datesOf(profileId: Long): List<LocalDate>

    @Query("SELECT DISTINCT date FROM entries")
    suspend fun allDates(): List<LocalDate>

    @Insert suspend fun insertEntry(entry: WorkEntry): Long
    @Update suspend fun updateEntry(entry: WorkEntry)

    @Query("DELETE FROM entries WHERE id = :id")
    suspend fun deleteEntry(id: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addMonth(month: MonthSync)

    @Query("UPDATE month_sync SET dirty = 1, revision = revision + 1 WHERE month = :month")
    suspend fun touchMonth(month: String)

    @Query("UPDATE month_sync SET dirty = 0 WHERE month = :month AND revision = :revision")
    suspend fun markWritten(month: String, revision: Int)

    @Query("SELECT * FROM month_sync WHERE dirty = 1 ORDER BY month")
    suspend fun dirtyMonths(): List<MonthSync>

    @Query("SELECT COUNT(*) FROM month_sync WHERE dirty = 1")
    fun dirtyCount(): Flow<Int>
}

@Database(entities = [Profile::class, WorkEntry::class, MonthSync::class], version = 1, exportSchema = true)
@TypeConverters(Converters::class)
abstract class WorkDatabase : RoomDatabase() {
    abstract fun dao(): WorkDao

    companion object {
        fun create(context: Context): WorkDatabase =
            Room.databaseBuilder(context, WorkDatabase::class.java, "work-log.db").build()
    }
}
