package com.workpaylog.app

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.documentfile.provider.DocumentFile
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import com.workpaylog.app.data.Settings.Companion.DEFAULT_FOLDER
import com.workpaylog.app.domain.Dates
import com.workpaylog.app.domain.MonthlyNote
import java.time.LocalDate
import java.time.YearMonth
import java.util.regex.Pattern
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Uses the real app, the real folder picker and real files. Needs a fresh install. */
@RunWith(AndroidJUnit4::class)
class FullFlowTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val today = LocalDate.now()

    private fun waitFor(text: String) = rule.waitUntil(20_000) {
        rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
    }
    private fun tap(text: String) { waitFor(text); rule.onAllNodesWithText(text).onFirst().performClick() }
    private fun shot(name: String) {
        rule.waitForIdle()
        Thread.sleep(700)
        device.executeShellCommand("screencap -p /data/local/tmp/shots/$name.png")
    }
    private fun button(words: String): Pattern = Pattern.compile(words, Pattern.CASE_INSENSITIVE)
    private fun folder(name: String): DocumentFile? {
        val location = context.contentResolver.persistedUriPermissions.single().uri
        return DocumentFile.fromTreeUri(context, location)!!.findFile(name)
    }
    private fun note(folder: String): String =
        folder(folder)?.findFile(MonthlyNote.fileName(YearMonth.from(today)))?.let { file ->
            context.contentResolver.openInputStream(file.uri)!!.use { it.readBytes().decodeToString() }
        } ?: "(no note)"

    private fun waitForNote(folder: String, text: String) {
        val end = System.currentTimeMillis() + 15_000
        while (System.currentTimeMillis() < end && !note(folder).contains(text)) Thread.sleep(300)
        assertTrue("Expected '$text' in:\n${note(folder)}", note(folder).contains(text))
    }

    @Test fun setUpConnectLogEditAndDelete() {
        if (Build.VERSION.SDK_INT >= 33) {
            InstrumentationRegistry.getInstrumentation().uiAutomation
                .grantRuntimePermission(context.packageName, Manifest.permission.POST_NOTIFICATIONS)
        }

        // 1. Profile
        waitFor("Set up your job")
        rule.onNode(hasText("Job or client name")).performTextInput("Acme Studio")
        rule.onNode(hasText("Payment per full day")).performTextInput("1500")
        shot("1-setup")
        tap("Start logging")
        waitFor("Log full day")
        shot("2-today-empty")

        // 2. Notes folder through Android's own picker
        rule.onNodeWithText("Choose location").performScrollTo().performClick()
        // The button's words differ between Android versions, and older ones ask nothing after it.
        val use = device.wait(Until.findObject(By.text(button("use this folder|select|allow access to .*"))), 20_000)
        device.executeShellCommand("screencap -p /data/local/tmp/shots/3-picker.png")
        assertNotNull("The folder picker has no select button", use)
        use.click()
        device.wait(Until.findObject(By.text(button("allow"))), 6_000)?.click()
        waitFor("Open note")

        // 3. One-tap log updates the database, the note and the notification
        tap("Log full day")
        waitFor("Full day logged")
        waitForNote(DEFAULT_FOLDER, "| Full day | 8h | ₹1,500 | ₹1,500 |")
        shot("4-today-logged")
        val shown = context.getSystemService(NotificationManager::class.java).activeNotifications.single().notification
        assertEquals("Work log saved", shown.extras.getString("android.title"))
        assertTrue(shown.extras.getString("android.text")!!.contains("Note updated: Work & Payment Log"))

        // 4. An edit replaces the old row in the same note
        rule.onNodeWithText("Edit").performClick()
        waitFor("Edit day")
        rule.onNodeWithText("Overtime").performClick()
        rule.onNodeWithText("Save 10h, ₹1,875").assertIsDisplayed()
        rule.onNode(hasText("Payment for this day")).performTextReplacement("2000")
        rule.onNode(hasText("Note (optional)")).performTextInput("Release night")
        shot("5-editor")
        rule.waitUntil("The note box is fully above the Save button while typing", 5_000) {
            rule.onNode(hasText("Note (optional)")).getUnclippedBoundsInRoot().bottom <=
                rule.onNodeWithText("Save 10h, ₹2,000").getUnclippedBoundsInRoot().top
        }
        rule.onNodeWithText("Save 10h, ₹2,000").performClick()
        waitFor("Overtime logged")
        waitForNote(DEFAULT_FOLDER, "| Overtime | 10h | ₹2,000 | ₹2,000 | Release night |")
        assertTrue("old row is gone", !note(DEFAULT_FOLDER).contains("Full day"))
        assertEquals("one file only", 1, folder(DEFAULT_FOLDER)!!.listFiles().size)

        // 5. Calendar and list
        rule.onNodeWithText("Records").performClick()
        waitFor("Earned")
        shot("6-calendar")
        rule.onNodeWithContentDescription(
            "${today.format(Dates.FULL)}, Overtime, 10h, ₹2,000",
        ).assertExists()
        rule.onNodeWithText("List").performClick()
        waitFor("Release night")
        rule.onNodeWithText("Week").performClick()
        waitFor("Release night")
        shot("7-list")

        // 6. Renaming the folder moves the note with it
        rule.onNodeWithText("Settings").performClick()
        shot("8-settings")
        rule.onNodeWithText("Rename").performScrollTo().performClick()
        rule.onNode(hasText("Folder name")).performTextReplacement("Payday")
        rule.onAllNodesWithText("Rename")[1].performClick()
        waitForNote("Payday", "Release night")
        assertEquals("old folder is gone", null, folder(DEFAULT_FOLDER))

        // 7. Delete
        rule.onNodeWithText("Today").performClick()
        waitFor("Overtime logged")
        rule.onNodeWithText("Edit").performClick()
        waitFor("Edit day")
        rule.onNodeWithContentDescription("Delete").performClick()
        rule.onNodeWithText("Delete").performClick()
        waitFor("Log full day")
        waitForNote("Payday", "No entries this month.")
    }
}
