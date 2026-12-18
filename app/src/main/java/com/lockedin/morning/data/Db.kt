package com.lockedin.morning.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import androidx.room.Upsert
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

// ====================================================================== entities

object VideoStatus {
    const val QUEUED = 0
    const val WATCHING = 1
    const val DONE = 2
    const val SKIPPED = 3
}

/** A video you watched, are watching, or queued (for example shared from the YouTube app). */
@Entity(tableName = "videos")
data class Video(
    @PrimaryKey val id: String,
    val title: String,
    val channel: String,
    val durationSec: Int = 0,
    val genre: String = "",
    val status: Int = VideoStatus.QUEUED,
    val addedAt: Long = System.currentTimeMillis(),
    val completedAt: Long = 0L,
    val watchedSec: Int = 0,
    /** AI notes: a short summary of the video. */
    val summary: String = "",
    /** AI notes: key takeaways, one per line. */
    val takeaways: String = "",
    /** Your own notes. */
    val notes: String = "",
    val quizScore: Int = -1,
    val quizTotal: Int = 0,
    /** Your "explain it back" answer and its grade. */
    val explainText: String = "",
    val explainScore: Int = -1,
    val explainFeedback: String = "",
    val starred: Boolean = false,
)

object CardKind {
    /** Multiple choice: pick one of [Card.options]. */
    const val MCQ = "mcq"
    /** Flashcard: front, flip, rate yourself. */
    const val FLASH = "flash"
}

/** One thing to remember. Scheduled by FSRS (see learn/Fsrs.kt). */
@Entity(tableName = "cards", indices = [Index("videoId"), Index("due")])
data class Card(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val videoId: String,
    val kind: String,
    val front: String,
    val back: String,
    /** MCQ only: options separated by "\n". */
    val options: String = "",
    val answer: Int = 0,
    val explain: String = "",
    /** Timestamp in the video ("12:34") where this is covered. */
    val at: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    // FSRS memory state
    val due: Long = System.currentTimeMillis(),
    val stability: Double = 0.0,
    val difficulty: Double = 0.0,
    val reps: Int = 0,
    val lapses: Int = 0,
    /** 0 new, 1 learning, 2 review, 3 relearning */
    val state: Int = 0,
    val lastReview: Long = 0L,
    val suspended: Boolean = false,
) {
    fun optionList(): List<String> = options.split("\n").filter { it.isNotBlank() }
}

/** One review answer, kept for stats. */
@Entity(tableName = "reviews", indices = [Index("day")])
data class ReviewLog(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val cardId: Long,
    val day: String,
    val t: Long,
    val rating: Int,
    val elapsedDays: Double,
    val stabilityAfter: Double,
)

/** Totals per day: the source for streaks, quests, charts and the heatmap. */
@Entity(tableName = "days")
data class DayStat(
    @PrimaryKey val day: String,
    val xp: Int = 0,
    val watchSec: Int = 0,
    val lessons: Int = 0,
    val reviews: Int = 0,
    val reviewsRight: Int = 0,
    val gateOpens: Int = 0,
    val backOuts: Int = 0,
    val distractSec: Int = 0,
    val focusMin: Int = 0,
    val earnedSec: Int = 0,
    val spentSec: Int = 0,
    val exits: Int = 0,
    val questsClaimed: String = "",
    val frozen: Boolean = false,
)

/** A timeline of what happened (lessons, exits, auto-unlocks, badges). */
@Entity(tableName = "events", indices = [Index("t")])
data class Event(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val t: Long = System.currentTimeMillis(),
    val kind: String,
    val text: String,
    val detail: String = "",
)

/** Per-app time per day for distracting apps. */
@Entity(tableName = "app_time", primaryKeys = ["day", "pkg"])
data class AppTime(val day: String, val pkg: String, val sec: Int, val opens: Int)

/** A small thing you want to do on some days of the week. */
@Entity(tableName = "habits")
data class Habit(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val emoji: String = "✅",
    /** What you do it after, for example "I make coffee". */
    val cue: String = "",
    /** Bit 0 = Monday … bit 6 = Sunday. */
    val days: Int = 127,
    val createdDay: String,
    val archived: Boolean = false,
)

/** A habit on a day. An unticked habit keeps its row (done = false), so XP is given only once. */
@Entity(tableName = "habit_marks", primaryKeys = ["day", "habitId"])
data class HabitMark(val day: String, val habitId: Long, val done: Boolean)

/** The daily check-in. Scores are 1–5, 0 = not answered. [note] never leaves the phone, except in your own backups. */
@Entity(tableName = "checkins")
data class Checkin(
    @PrimaryKey val day: String,
    val mood: Int = 0,
    val energy: Int = 0,
    val sleep: Int = 0,
    val note: String = "",
)

/** One study session. [reached] = the minutes of that day were complete after it. */
@Entity(tableName = "study")
data class StudySession(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val day: String,
    val t: Long,
    val subject: String,
    val kind: String,
    val sec: Int,
    /** How often voices stopped the timer. */
    val stops: Int,
    val reached: Boolean,
)

// ====================================================================== DAOs

@Dao
interface VideoDao {
    @Query("SELECT * FROM videos WHERE id = :id") suspend fun get(id: String): Video?
    @Query("SELECT * FROM videos WHERE id = :id") fun watch(id: String): Flow<Video?>
    @Upsert suspend fun upsert(v: Video)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertIgnore(v: Video): Long
    @Update suspend fun update(v: Video)
    @Query("DELETE FROM videos WHERE id = :id") suspend fun delete(id: String)
    @Query("SELECT * FROM videos WHERE status = 2 ORDER BY completedAt DESC") fun done(): Flow<List<Video>>
    @Query("SELECT * FROM videos WHERE status = 2 ORDER BY completedAt DESC") suspend fun doneNow(): List<Video>
    @Query("SELECT * FROM videos WHERE status = 0 ORDER BY addedAt ASC") fun queue(): Flow<List<Video>>
    @Query("SELECT * FROM videos WHERE status = 0 ORDER BY addedAt ASC LIMIT 1") suspend fun nextQueued(): Video?
    @Query("SELECT id FROM videos WHERE status IN (2,3)") suspend fun seenIds(): List<String>
    /** Notes from study sessions are not lessons. */
    @Query("SELECT COUNT(*) FROM videos WHERE status = 2 AND id NOT LIKE 'study-%'") fun doneCount(): Flow<Int>
    @Query("SELECT id FROM videos WHERE id LIKE 'study-%'") fun studyNotes(): Flow<List<String>>
}

@Dao
interface CardDao {
    @Insert suspend fun insertAll(cards: List<Card>)
    @Update suspend fun update(c: Card)
    @Query("DELETE FROM cards WHERE id = :id") suspend fun delete(id: Long)
    /** Cards of an exam must not wait longer than [cap], if their last review was before it. */
    @Query("UPDATE cards SET due = :cap WHERE videoId IN (:ids) AND state != 0 AND due > :cap AND lastReview < :cap") suspend fun bring(ids: List<String>, cap: Long)
    /** Cards that were wrong in a practice test are due now. */
    @Query("UPDATE cards SET due = :now WHERE id IN (:ids) AND state != 0 AND due > :now") suspend fun missed(ids: List<Long>, now: Long)
    @Query("DELETE FROM cards WHERE videoId = :videoId") suspend fun deleteForVideo(videoId: String)
    @Query("SELECT * FROM cards WHERE videoId = :videoId ORDER BY id") fun forVideo(videoId: String): Flow<List<Card>>
    @Query("SELECT * FROM cards ORDER BY videoId, id") suspend fun all(): List<Card>
    @Query("SELECT COUNT(*) FROM cards WHERE videoId = :videoId") suspend fun countForVideo(videoId: String): Int
    @Query("SELECT * FROM cards WHERE suspended = 0 AND state != 0 AND due <= :now ORDER BY due ASC LIMIT :limit")
    suspend fun dueReviews(now: Long, limit: Int): List<Card>
    @Query("SELECT * FROM cards WHERE suspended = 0 AND state = 0 ORDER BY createdAt ASC LIMIT :limit")
    suspend fun newCards(limit: Int): List<Card>
    @Query("SELECT COUNT(*) FROM cards WHERE suspended = 0 AND state != 0 AND due <= :now") fun dueCount(now: Long): Flow<Int>
    @Query("SELECT COUNT(*) FROM cards WHERE suspended = 0 AND state = 0") fun newCount(): Flow<Int>
    @Query("SELECT COUNT(*) FROM cards") fun total(): Flow<Int>
    @Query("SELECT COUNT(*) FROM cards WHERE state = 2 AND stability >= 21") fun mature(): Flow<Int>
    @Query("SELECT * FROM cards WHERE suspended = 0 AND state != 0 ORDER BY due ASC LIMIT :limit") suspend fun soonest(limit: Int): List<Card>
    /** Cards that you forget again and again: see learn/Hard.kt. */
    @Query("SELECT * FROM cards WHERE suspended = 0 AND lapses >= :lapses ORDER BY lapses DESC, difficulty DESC LIMIT 100") fun hard(lapses: Int): Flow<List<Card>>
    @Query("SELECT * FROM cards WHERE suspended = 1 ORDER BY id DESC LIMIT 100") fun paused(): Flow<List<Card>>
    /** Warm-up on the day of an exam: the hardest cards of the exam first. */
    @Query("SELECT * FROM cards WHERE videoId IN (:ids) AND suspended = 0 AND state != 0 ORDER BY lapses DESC, difficulty DESC LIMIT :limit") suspend fun hardestOf(ids: List<String>, limit: Int): List<Card>
    /** When the cards that you know come back, for the forecast. */
    @Query("SELECT due FROM cards WHERE suspended = 0 AND state != 0 AND due < :until") fun dueBefore(until: Long): Flow<List<Long>>
    @Query("SELECT * FROM cards WHERE id = :id") suspend fun byId(id: Long): Card?
    @Query("SELECT * FROM cards ORDER BY id DESC") fun watchAll(): Flow<List<Card>>
    /** Pocket cards: a due flashcard with a short answer that fits in a notification. */
    @Query("SELECT * FROM cards WHERE suspended = 0 AND state != 0 AND due <= :now AND kind = 'flash' AND length(back) <= 200 ORDER BY due ASC LIMIT 1") suspend fun pocket(now: Long): Card?
    /** All cards of an exam, for the revision sheet. */
    /** Cram the day before an exam: its cards, the weakest first. */
    @Query("SELECT * FROM cards WHERE videoId IN (:ids) AND suspended = 0 ORDER BY lapses DESC, difficulty DESC, due ASC LIMIT :limit") suspend fun cramOf(ids: List<String>, limit: Int): List<Card>
    @Query("SELECT * FROM cards WHERE videoId IN (:ids) ORDER BY videoId, id") suspend fun ofVideos(ids: List<String>): List<Card>
}

data class ReviewMark(val t: Long, val rating: Int)

@Dao
interface ReviewDao {
    @Query("SELECT t, rating FROM reviews WHERE t >= :from") suspend fun marks(from: Long): List<ReviewMark>
    @Insert suspend fun insert(r: ReviewLog)
    @Query("DELETE FROM reviews WHERE id = (SELECT id FROM reviews WHERE cardId = :cardId ORDER BY t DESC LIMIT 1)") suspend fun deleteLast(cardId: Long)
    @Query("SELECT COUNT(*) FROM reviews WHERE day >= :from") suspend fun countSince(from: String): Int
    @Query("SELECT COUNT(*) FROM reviews WHERE day >= :from AND rating > 1") suspend fun rightSince(from: String): Int
}

@Dao
interface DayDao {
    @Query("SELECT * FROM days WHERE day = :day") suspend fun get(day: String): DayStat?
    @Query("SELECT * FROM days WHERE day = :day") fun watch(day: String): Flow<DayStat?>
    @Upsert suspend fun upsert(d: DayStat)
    @Query("SELECT * FROM days WHERE day >= :from ORDER BY day ASC") fun since(from: String): Flow<List<DayStat>>
    @Query("SELECT * FROM days WHERE day >= :from ORDER BY day ASC") suspend fun sinceNow(from: String): List<DayStat>
    @Query("SELECT COALESCE(SUM(xp),0) FROM days") fun totalXp(): Flow<Int>
    @Query("SELECT COALESCE(SUM(xp),0) FROM days") suspend fun totalXpNow(): Int
    @Query("SELECT COALESCE(SUM(watchSec),0) FROM days") fun totalWatch(): Flow<Long>
    @Query("SELECT COALESCE(SUM(backOuts),0) FROM days") fun totalBackOuts(): Flow<Int>
    @Query("SELECT COALESCE(SUM(focusMin),0) FROM days") fun totalFocus(): Flow<Int>
    @Query("SELECT COALESCE(SUM(reviews),0) FROM days") fun totalReviews(): Flow<Int>
}

@Dao
interface EventDao {
    @Insert suspend fun insert(e: Event)
    @Query("SELECT * FROM events WHERE kind != 'gate_open' ORDER BY t DESC LIMIT :limit") fun recent(limit: Int): Flow<List<Event>>
    @Query("SELECT * FROM events WHERE kind = :kind AND t >= :from") suspend fun since(kind: String, from: Long): List<Event>
    @Query("SELECT COUNT(*) FROM events WHERE kind = :kind") suspend fun count(kind: String): Int
}

@Dao
interface AppTimeDao {
    @Query("SELECT * FROM app_time WHERE day = :day AND pkg = :pkg") suspend fun get(day: String, pkg: String): AppTime?
    @Upsert suspend fun upsert(a: AppTime)
    @Query("SELECT * FROM app_time WHERE day >= :from") fun since(from: String): Flow<List<AppTime>>
    @Query("SELECT * FROM app_time WHERE day >= :from") suspend fun sinceNow(from: String): List<AppTime>
}

@Dao
interface GrowDao {
    @Query("SELECT * FROM habits WHERE archived = 0 ORDER BY id") fun habits(): Flow<List<Habit>>
    @Query("SELECT * FROM habits WHERE archived = 0 ORDER BY id") suspend fun habitsNow(): List<Habit>
    @Upsert suspend fun upsert(h: Habit)
    @Query("SELECT * FROM habit_marks WHERE day >= :from") fun marks(from: String): Flow<List<HabitMark>>
    @Query("SELECT * FROM habit_marks WHERE day >= :from") suspend fun marksNow(from: String): List<HabitMark>
    @Query("SELECT * FROM habit_marks WHERE day = :day") suspend fun marksOn(day: String): List<HabitMark>
    @Upsert suspend fun mark(m: HabitMark)
    @Query("SELECT * FROM checkins WHERE day >= :from ORDER BY day ASC") fun checkins(from: String): Flow<List<Checkin>>
    @Query("SELECT * FROM checkins WHERE day >= :from ORDER BY day ASC") suspend fun checkinsNow(from: String): List<Checkin>
    @Query("SELECT * FROM checkins WHERE day = :day") suspend fun checkin(day: String): Checkin?
    @Upsert suspend fun checkin(c: Checkin)
}

@Dao
interface StudyDao {
    @Insert suspend fun insert(s: StudySession)
    @Query("SELECT * FROM study WHERE t = :t") suspend fun at(t: Long): StudySession?
    @Query("SELECT * FROM study WHERE day LIKE :like") suspend fun inYear(like: String): List<StudySession>
    @Query("SELECT * FROM study ORDER BY t DESC LIMIT 1000") fun all(): Flow<List<StudySession>>
    @Query("SELECT * FROM study ORDER BY t DESC LIMIT 200") suspend fun recent(): List<StudySession>
    @Query("SELECT * FROM study WHERE day >= :from ORDER BY t") fun since(from: String): Flow<List<StudySession>>
    @Query("SELECT * FROM study WHERE day >= :from AND day <= :to ORDER BY t") suspend fun between(from: String, to: String): List<StudySession>
}

// ====================================================================== database

@Database(
    entities = [Video::class, Card::class, ReviewLog::class, DayStat::class, Event::class, AppTime::class,
        Habit::class, HabitMark::class, Checkin::class, StudySession::class],
    version = 3,
    exportSchema = true,
)
abstract class AppDb : RoomDatabase() {
    abstract fun videos(): VideoDao
    abstract fun cards(): CardDao
    abstract fun reviews(): ReviewDao
    abstract fun days(): DayDao
    abstract fun events(): EventDao
    abstract fun appTime(): AppTimeDao
    abstract fun grow(): GrowDao
    abstract fun study(): StudyDao

    companion object {
        /** Build 57: habits and check-ins. Only adds tables; the SQL must match schemas/…/2.json. */
        private val ADD_GROW = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `habits` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, " +
                    "`emoji` TEXT NOT NULL, `cue` TEXT NOT NULL, `days` INTEGER NOT NULL, `createdDay` TEXT NOT NULL, `archived` INTEGER NOT NULL)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `habit_marks` (`day` TEXT NOT NULL, `habitId` INTEGER NOT NULL, `done` INTEGER NOT NULL, " +
                    "PRIMARY KEY(`day`, `habitId`))")
                db.execSQL("CREATE TABLE IF NOT EXISTS `checkins` (`day` TEXT NOT NULL, `mood` INTEGER NOT NULL, `energy` INTEGER NOT NULL, " +
                    "`sleep` INTEGER NOT NULL, `note` TEXT NOT NULL, PRIMARY KEY(`day`))")
            }
        }

        /** Build 59: study sessions. The SQL must match schemas/…/3.json. */
        private val ADD_STUDY = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `study` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `day` TEXT NOT NULL, `t` INTEGER NOT NULL, " +
                    "`subject` TEXT NOT NULL, `kind` TEXT NOT NULL, `sec` INTEGER NOT NULL, `stops` INTEGER NOT NULL, `reached` INTEGER NOT NULL)")
            }
        }

        fun build(ctx: Context): AppDb =
            Room.databaseBuilder(ctx.applicationContext, AppDb::class.java, "lockedin.db")
                .addMigrations(ADD_GROW, ADD_STUDY)
                .fallbackToDestructiveMigration(false)
                .build()
    }
}
