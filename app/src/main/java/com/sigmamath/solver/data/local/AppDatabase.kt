package com.sigmamath.solver.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ProblemEntity::class,
        CustomFormulaEntity::class,
        FormulaBookmarkEntity::class
    ],
    version = 9,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun problemDao(): ProblemDao
    abstract fun formulaDao(): FormulaDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE math_problems ADD COLUMN difficulty TEXT NOT NULL DEFAULT 'MEDIUM'")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE math_problems ADD COLUMN syncStatus TEXT NOT NULL DEFAULT 'SYNCED'")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Legacy AI chat tables removed; kept as a safe no-op step for historical schema continuity.
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE math_problems ADD COLUMN coreConcept TEXT")
                db.execSQL("ALTER TABLE math_problems ADD COLUMN verification TEXT")
                db.execSQL("ALTER TABLE math_problems ADD COLUMN commonMistakes TEXT")
                db.execSQL("ALTER TABLE math_problems ADD COLUMN proTip TEXT")
                db.execSQL("ALTER TABLE math_problems ADD COLUMN alternativeMethodsRaw TEXT")
                db.execSQL("ALTER TABLE math_problems ADD COLUMN graphDataRaw TEXT")
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DROP TABLE IF EXISTS `ai_messages`")
                db.execSQL("DROP TABLE IF EXISTS `ai_conversations`")
            }
        }

        /**
         * Non-destructive migration adding persistent user custom formulas and formula bookmarks.
         * Preserves all existing math_problems history & favorites safely.
         */
        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS `custom_formulas` (
                        `id` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `titleHi` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `formula` TEXT NOT NULL,
                        `description` TEXT NOT NULL,
                        `descriptionHi` TEXT NOT NULL,
                        `example` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                """.trimIndent())
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS `formula_bookmarks` (
                        `formulaId` TEXT NOT NULL,
                        `bookmarkedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`formulaId`)
                    )
                """.trimIndent())
            }
        }

        /**
         * Non-destructive migration dropping legacy cloud/AI columns (`isAiGenerated`, `syncStatus`)
         * from `math_problems` while preserving 100% of existing solved history and favorites.
         */
        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS `math_problems_v8` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `equation` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `finalAnswer` TEXT NOT NULL,
                        `approach` TEXT NOT NULL,
                        `stepsRaw` TEXT NOT NULL,
                        `formulaUsed` TEXT,
                        `coreConcept` TEXT,
                        `verification` TEXT,
                        `commonMistakes` TEXT,
                        `proTip` TEXT,
                        `alternativeMethodsRaw` TEXT,
                        `graphDataRaw` TEXT,
                        `timestamp` INTEGER NOT NULL,
                        `isFavorite` INTEGER NOT NULL,
                        `language` TEXT NOT NULL,
                        `difficulty` TEXT NOT NULL
                    )
                """.trimIndent())
                db.execSQL("""
                    INSERT INTO `math_problems_v8` (
                        `id`, `equation`, `category`, `finalAnswer`, `approach`, `stepsRaw`,
                        `formulaUsed`, `coreConcept`, `verification`, `commonMistakes`, `proTip`,
                        `alternativeMethodsRaw`, `graphDataRaw`, `timestamp`, `isFavorite`, `language`, `difficulty`
                    )
                    SELECT
                        `id`, `equation`, `category`, `finalAnswer`, `approach`, `stepsRaw`,
                        `formulaUsed`, `coreConcept`, `verification`, `commonMistakes`, `proTip`,
                        `alternativeMethodsRaw`, `graphDataRaw`, `timestamp`, `isFavorite`, `language`, `difficulty`
                    FROM `math_problems`
                """.trimIndent())
                db.execSQL("DROP TABLE `math_problems`")
                db.execSQL("ALTER TABLE `math_problems_v8` RENAME TO `math_problems`")
            }
        }

        /**
         * Non-destructive migration adding `engineConfig` (angleUnit|decimalPrecision|answerFormat)
         * so Room cache lookups never return a RAD/DECIMAL result when switched back to DEG/FRACTION.
         */
        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `math_problems` ADD COLUMN `engineConfig` TEXT NOT NULL DEFAULT 'DEG|4|FRACTION'")
            }
        }

        val ALL_MIGRATIONS: Array<Migration> = arrayOf(
            MIGRATION_1_2,
            MIGRATION_2_3,
            MIGRATION_3_4,
            MIGRATION_4_5,
            MIGRATION_5_6,
            MIGRATION_6_7,
            MIGRATION_7_8,
            MIGRATION_8_9
        )

        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "sigmamath_database"
                )
                    .addMigrations(*ALL_MIGRATIONS)
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
