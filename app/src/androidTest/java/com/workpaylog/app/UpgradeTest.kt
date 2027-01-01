package com.workpaylog.app

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import com.workpaylog.app.data.WorkDatabase
import com.workpaylog.app.domain.Dates
import java.time.LocalDate
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Starts from the exact database that version 1.0.3 left on the phone. Needs a fresh install. */
@RunWith(AndroidJUnit4::class)
class UpgradeTest {
    @get:Rule val rule = createEmptyComposeRule()

    @Test fun recordsFromTheOldVersionAreKept() {
        val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
        val today = LocalDate.now()
        val file = context.getDatabasePath(WorkDatabase.NAME).also { it.parentFile!!.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            VERSION_1.forEach(db::execSQL)
            db.execSQL("INSERT INTO profiles VALUES (1, 'Old job', 'INR', 150000, 480, 100)")
            db.execSQL(
                "INSERT INTO entries (id, profileId, date, status, breakMinutes, workedMinutes, payMinor, payOverridden, note) " +
                    "VALUES (1, 1, ${today.toEpochDay()}, 'OVERTIME', 0, 600, 187500, 0, 'Kept')",
            )
            db.execSQL("INSERT INTO month_sync VALUES ('${today.toString().take(7)}', 1, 1)")
            db.version = 1
        }
        ActivityScenario.launch(MainActivity::class.java).use {
            rule.waitUntil("The old day is on the home screen", 20_000) {
                rule.onAllNodesWithText("10h मेहनत").fetchSemanticsNodes().isNotEmpty()
            }
            rule.onNodeWithContentDescription("${today.format(Dates.FULL)}, Overtime, 10h, ₹1,875").assertExists()
            Thread.sleep(900)
            UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
                .executeShellCommand("screencap -p /data/local/tmp/shots/9-upgraded.png")
        }
    }

    private companion object {
        /** Copied from the released 1.0.3 APK. */
        val VERSION_1 = listOf(
            "CREATE TABLE IF NOT EXISTS `profiles` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `currency` TEXT NOT NULL, `dayRateMinor` INTEGER NOT NULL, `standardMinutes` INTEGER NOT NULL, `overtimePercent` INTEGER NOT NULL)",
            "CREATE TABLE IF NOT EXISTS `entries` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `profileId` INTEGER NOT NULL, `date` INTEGER NOT NULL, `status` TEXT NOT NULL, `startMinute` INTEGER, `endMinute` INTEGER, `breakMinutes` INTEGER NOT NULL, `workedMinutes` INTEGER NOT NULL, `payMinor` INTEGER NOT NULL, `payOverridden` INTEGER NOT NULL, `note` TEXT NOT NULL, FOREIGN KEY(`profileId`) REFERENCES `profiles`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_entries_profileId_date` ON `entries` (`profileId`, `date`)",
            "CREATE INDEX IF NOT EXISTS `index_entries_date` ON `entries` (`date`)",
            "CREATE TABLE IF NOT EXISTS `month_sync` (`month` TEXT NOT NULL, `dirty` INTEGER NOT NULL, `revision` INTEGER NOT NULL, PRIMARY KEY(`month`))",
            "CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)",
            "INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, '4f955456dd28cbedc0224206c6ee9a4f')",
        )
    }
}
