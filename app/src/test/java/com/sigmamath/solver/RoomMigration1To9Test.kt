package com.sigmamath.solver

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.sigmamath.solver.data.local.AppDatabase
import com.sigmamath.solver.data.local.CustomFormulaEntity
import com.sigmamath.solver.data.local.FormulaBookmarkEntity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.UUID

/**
 * End-to-end SQLite Room migration verification suite covering EVERY migration step
 * from version 1 through version 9 (step-by-step AND continuous 1 -> 9), validated against
 * Room's own runtime schema identity & table-structure verifier.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RoomMigration1To9Test {

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    private fun createRawDatabase(
        dbName: String,
        version: Int,
        onCreateSql: (SupportSQLiteDatabase) -> Unit
    ) {
        context.deleteDatabase(dbName)
        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(object : SupportSQLiteOpenHelper.Callback(version) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    onCreateSql(db)
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            })
            .build()
        val helper = FrameworkSQLiteOpenHelperFactory().create(config)
        helper.writableDatabase.use { /* triggers onCreate and flushes user_version */ }
        helper.close()
    }

    private fun createV1SchemaAndSeed(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `math_problems` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `equation` TEXT NOT NULL,
                `category` TEXT NOT NULL,
                `finalAnswer` TEXT NOT NULL,
                `approach` TEXT NOT NULL,
                `stepsRaw` TEXT NOT NULL,
                `formulaUsed` TEXT,
                `timestamp` INTEGER NOT NULL,
                `isFavorite` INTEGER NOT NULL,
                `isAiGenerated` INTEGER NOT NULL,
                `language` TEXT NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            INSERT INTO `math_problems` (
                `id`, `equation`, `category`, `finalAnswer`, `approach`, `stepsRaw`,
                `formulaUsed`, `timestamp`, `isFavorite`, `isAiGenerated`, `language`
            ) VALUES (
                1, '2x + 5 = 15', 'Algebra', 'x = 5', 'Isolate x',
                '[{"stepNumber":1,"title":"Solve","explanation":"Subtract 5","expression":"2x = 10"}]',
                'ax + b = c', 1700000000000, 1, 0, 'en'
            )
            """.trimIndent()
        )
    }

    private fun listColumns(db: SupportSQLiteDatabase, table: String): Set<String> {
        val cols = linkedSetOf<String>()
        db.query("PRAGMA table_info(`$table`)").use { cursor ->
            val nameIdx = cursor.getColumnIndex("name")
            while (cursor.moveToNext()) {
                cols.add(cursor.getString(nameIdx))
            }
        }
        return cols
    }

    private fun listTables(db: SupportSQLiteDatabase): Set<String> {
        val tables = linkedSetOf<String>()
        db.query("SELECT name FROM sqlite_master WHERE type = 'table'").use { cursor ->
            while (cursor.moveToNext()) {
                tables.add(cursor.getString(0))
            }
        }
        return tables
    }

    @Test
    fun testFullMigration1To9PreservesDataAndPassesRoomSchemaValidation() = runBlocking {
        val dbName = "migration_1_to_9_${UUID.randomUUID()}.db"
        createRawDatabase(dbName, version = 1) { db ->
            createV1SchemaAndSeed(db)
        }

        val roomDb = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(*AppDatabase.ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()

        try {
            // Opening & querying forces Room's internal validateMigration() to run against v9 schema!
            val all = roomDb.problemDao().getAllProblemsSnapshot()
            assertEquals(1, all.size)
            val item = all.first()
            assertEquals("2x + 5 = 15", item.equation)
            assertEquals("x = 5", item.finalAnswer)
            assertTrue("Favorite flag must survive 1->9 migration", item.isFavorite)
            assertEquals("MEDIUM", item.difficulty)
            assertEquals("DEG|4|FRACTION", item.engineConfig)
            assertEquals(1, item.getSteps().size)

            // Verify legacy columns were dropped in MIGRATION_7_8 and verify exact column types, NOT NULL, PK, indexes & FKs
            val sqliteDb = roomDb.openHelper.readableDatabase
            val columns = listColumns(sqliteDb, "math_problems")
            assertFalse("isAiGenerated must be dropped by v8", "isAiGenerated" in columns)
            assertFalse("syncStatus must be dropped by v8", "syncStatus" in columns)
            assertTrue("engineConfig must exist in v9", "engineConfig" in columns)

            data class ColMeta(val type: String, val notNull: Int, val dflt: String?, val pk: Int)
            fun readTableMeta(table: String): Map<String, ColMeta> {
                val map = linkedMapOf<String, ColMeta>()
                sqliteDb.query("PRAGMA table_info(`$table`)").use { c ->
                    val nameIdx = c.getColumnIndex("name")
                    val typeIdx = c.getColumnIndex("type")
                    val nnIdx = c.getColumnIndex("notnull")
                    val dfltIdx = c.getColumnIndex("dflt_value")
                    val pkIdx = c.getColumnIndex("pk")
                    while (c.moveToNext()) {
                        map[c.getString(nameIdx)] = ColMeta(
                            type = c.getString(typeIdx),
                            notNull = c.getInt(nnIdx),
                            dflt = if (c.isNull(dfltIdx)) null else c.getString(dfltIdx),
                            pk = c.getInt(pkIdx)
                        )
                    }
                }
                return map
            }

            val mathMeta = readTableMeta("math_problems")
            assertEquals(18, mathMeta.size)
            assertEquals(ColMeta("INTEGER", 1, null, 1), mathMeta["id"])
            assertEquals(ColMeta("TEXT", 1, null, 0), mathMeta["equation"])
            assertEquals(ColMeta("TEXT", 0, null, 0), mathMeta["formulaUsed"])
            assertEquals(ColMeta("INTEGER", 1, null, 0), mathMeta["timestamp"])
            assertEquals(ColMeta("INTEGER", 1, null, 0), mathMeta["isFavorite"])
            assertEquals(ColMeta("TEXT", 1, null, 0), mathMeta["difficulty"])
            assertEquals(ColMeta("TEXT", 1, "'DEG|4|FRACTION'", 0), mathMeta["engineConfig"])

            val customMeta = readTableMeta("custom_formulas")
            assertEquals(9, customMeta.size)
            assertEquals(ColMeta("TEXT", 1, null, 1), customMeta["id"])
            assertEquals(ColMeta("INTEGER", 1, null, 0), customMeta["createdAt"])

            val bookmarkMeta = readTableMeta("formula_bookmarks")
            assertEquals(2, bookmarkMeta.size)
            assertEquals(ColMeta("TEXT", 1, null, 1), bookmarkMeta["formulaId"])
            assertEquals(ColMeta("INTEGER", 1, null, 0), bookmarkMeta["bookmarkedAt"])

            // Verify no unexpected indexes or broken foreign keys exist on migrated tables
            for (table in listOf("math_problems", "custom_formulas", "formula_bookmarks")) {
                sqliteDb.query("PRAGMA foreign_key_list(`$table`)").use { fkCursor ->
                    assertEquals(0, fkCursor.count)
                }
                sqliteDb.query("PRAGMA index_list(`$table`)").use { idxCursor ->
                    // TEXT PK tables expose sqlite_autoindex_*; none should be unverified extra indexes
                    while (idxCursor.moveToNext()) {
                        val name = idxCursor.getString(idxCursor.getColumnIndex("name"))
                        assertTrue("Unexpected index '$name' on $table", name.startsWith("sqlite_autoindex_"))
                    }
                }
            }

            // Verify custom_formulas & formula_bookmarks tables created in MIGRATION_6_7 are usable
            roomDb.formulaDao().insertCustomFormula(
                CustomFormulaEntity(
                    id = "custom_1",
                    title = "Quadratic",
                    titleHi = "द्विघात",
                    category = "Algebra",
                    formula = "x = (-b ± √D) / 2a",
                    description = "Roots",
                    descriptionHi = "मूल",
                    example = "x^2 - 1 = 0"
                )
            )
            roomDb.formulaDao().addBookmark(FormulaBookmarkEntity("custom_1"))
            assertEquals(1, roomDb.formulaDao().getAllCustomFormulasSnapshot().size)
            assertEquals(1, roomDb.formulaDao().getAllBookmarksSnapshot().size)
        } finally {
            roomDb.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun testStepByStepMigrations1Through9AndLegacyTableCleanup() = runBlocking {
        val dbName = "migration_stepwise_${UUID.randomUUID()}.db"
        createRawDatabase(dbName, version = 1) { db ->
            createV1SchemaAndSeed(db)
        }

        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                override fun onCreate(db: SupportSQLiteDatabase) = Unit
                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            })
            .build()
        val helper = FrameworkSQLiteOpenHelperFactory().create(config)
        try {
            val db = helper.writableDatabase

            // 1 -> 2 adds difficulty
            AppDatabase.MIGRATION_1_2.migrate(db)
            assertTrue("difficulty" in listColumns(db, "math_problems"))

            // 2 -> 3 adds syncStatus
            AppDatabase.MIGRATION_2_3.migrate(db)
            assertTrue("syncStatus" in listColumns(db, "math_problems"))

            // 3 -> 4 historical continuity no-op
            AppDatabase.MIGRATION_3_4.migrate(db)

            // 4 -> 5 adds explanation & graph columns
            AppDatabase.MIGRATION_4_5.migrate(db)
            val colsV5 = listColumns(db, "math_problems")
            assertTrue("coreConcept" in colsV5)
            assertTrue("verification" in colsV5)
            assertTrue("commonMistakes" in colsV5)
            assertTrue("proTip" in colsV5)
            assertTrue("alternativeMethodsRaw" in colsV5)
            assertTrue("graphDataRaw" in colsV5)

            // Seed legacy AI tables present in historical v4/v5 installs before running 5 -> 6
            db.execSQL("CREATE TABLE IF NOT EXISTS `ai_conversations` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL)")
            db.execSQL("CREATE TABLE IF NOT EXISTS `ai_messages` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `body` TEXT NOT NULL)")

            // 5 -> 6 drops legacy AI tables
            AppDatabase.MIGRATION_5_6.migrate(db)
            val tablesV6 = listTables(db)
            assertFalse("ai_conversations must be dropped in 5->6", "ai_conversations" in tablesV6)
            assertFalse("ai_messages must be dropped in 5->6", "ai_messages" in tablesV6)

            // 6 -> 7 creates custom_formulas & formula_bookmarks
            AppDatabase.MIGRATION_6_7.migrate(db)
            val tablesV7 = listTables(db)
            assertTrue("custom_formulas" in tablesV7)
            assertTrue("formula_bookmarks" in tablesV7)

            // 7 -> 8 rebuilds math_problems without isAiGenerated & syncStatus
            AppDatabase.MIGRATION_7_8.migrate(db)
            val colsV8 = listColumns(db, "math_problems")
            assertFalse("isAiGenerated" in colsV8)
            assertFalse("syncStatus" in colsV8)

            // 8 -> 9 adds engineConfig
            AppDatabase.MIGRATION_8_9.migrate(db)
            val colsV9 = listColumns(db, "math_problems")
            assertTrue("engineConfig" in colsV9)

            // Stamp user_version = 9 and open with Room to prove exact schema match
            db.version = 9
        } finally {
            helper.close()
        }

        val roomDb = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(*AppDatabase.ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()
        try {
            val rows = roomDb.problemDao().getAllProblemsSnapshot()
            assertEquals(1, rows.size)
            assertEquals("2x + 5 = 15", rows.first().equation)
            assertEquals("DEG|4|FRACTION", rows.first().engineConfig)
        } finally {
            roomDb.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun testDirectMigrationFromV7AndV8ToV9PreservesCustomFormulasAndHistory() = runBlocking {
        val dbName = "migration_v7_to_v9_${UUID.randomUUID()}.db"
        createRawDatabase(dbName, version = 7) { db ->
            createV1SchemaAndSeed(db)
            AppDatabase.MIGRATION_1_2.migrate(db)
            AppDatabase.MIGRATION_2_3.migrate(db)
            AppDatabase.MIGRATION_3_4.migrate(db)
            AppDatabase.MIGRATION_4_5.migrate(db)
            AppDatabase.MIGRATION_5_6.migrate(db)
            AppDatabase.MIGRATION_6_7.migrate(db)
            db.execSQL(
                """
                INSERT INTO `custom_formulas` (`id`, `title`, `titleHi`, `category`, `formula`, `description`, `descriptionHi`, `example`, `createdAt`)
                VALUES ('f_v7', 'Pythagoras', 'पाइथागोरस', 'Geometry', 'a^2 + b^2 = c^2', 'Right triangle', 'समकोण त्रिभुज', '3^2+4^2=5^2', 1700000000000)
                """.trimIndent()
            )
            db.execSQL("INSERT INTO `formula_bookmarks` (`formulaId`, `bookmarkedAt`) VALUES ('f_v7', 1700000000000)")
        }

        val roomDb = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(*AppDatabase.ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()
        try {
            val problems = roomDb.problemDao().getAllProblemsSnapshot()
            val formulas = roomDb.formulaDao().getAllCustomFormulasSnapshot()
            val bookmarks = roomDb.formulaDao().getAllBookmarksSnapshot()

            assertEquals(1, problems.size)
            assertEquals("2x + 5 = 15", problems.first().equation)
            assertEquals("DEG|4|FRACTION", problems.first().engineConfig)
            assertEquals(1, formulas.size)
            assertEquals("f_v7", formulas.first().id)
            assertEquals(1, bookmarks.size)
            assertEquals("f_v7", bookmarks.first().formulaId)
        } finally {
            roomDb.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun testExportedRoomSchemaV9JsonExistsAndIsValid() {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        var schemaFile: File? = null
        while (dir != null) {
            val candidate = File(dir, "app/schemas/com.sigmamath.solver.data.local.AppDatabase/9.json")
            if (candidate.exists()) {
                schemaFile = candidate
                break
            }
            val directCandidate = File(dir, "schemas/com.sigmamath.solver.data.local.AppDatabase/9.json")
            if (directCandidate.exists()) {
                schemaFile = directCandidate
                break
            }
            dir = dir.parentFile
        }
        assertNotNull("Room exportSchema = true must generate schemas/.../AppDatabase/9.json", schemaFile)
        val content = schemaFile!!.readText()
        assertTrue(content.contains("\"version\": 9"))
        assertTrue(content.contains("\"tableName\": \"math_problems\""))
        assertTrue(content.contains("\"tableName\": \"custom_formulas\""))
        assertTrue(content.contains("\"tableName\": \"formula_bookmarks\""))
        assertTrue(content.contains("\"columnName\": \"engineConfig\""))
    }
}
