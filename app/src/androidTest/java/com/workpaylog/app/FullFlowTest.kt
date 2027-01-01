package com.workpaylog.app

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.documentfile.provider.DocumentFile
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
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

    private fun waitFor(text: String) = rule.waitUntil("Shows '$text'", 20_000) {
        rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
    }
    private fun waitForTag(tag: String) = rule.waitUntil("Shows $tag", 20_000) {
        rule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
    }
    private fun tap(tag: String) { waitForTag(tag); rule.onNodeWithTag(tag).performClick() }
    private fun tapScrolled(tag: String) { waitForTag(tag); rule.onNodeWithTag(tag).performScrollTo().performClick() }
    private fun type(tag: String, text: String) { waitForTag(tag); rule.onNodeWithTag(tag).performScrollTo().performTextReplacement(text) }
    private fun shot(name: String) {
        rule.waitForIdle()
        Thread.sleep(900)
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
    /** Reads the code off the screen the way another phone would. */
    private fun waitForQr(expected: String) {
        Espresso.closeSoftKeyboard()
        var last = "nothing"
        val end = System.currentTimeMillis() + 15_000
        while (last != expected && System.currentTimeMillis() < end) {
            rule.onNodeWithTag("qr").performScrollTo()
            rule.waitForIdle()
            last = runCatching { scanQr() }.getOrElse { it.toString() }
            if (last != expected) Thread.sleep(300)
        }
        if (last != expected) shot("failed-qr")
        assertEquals("The QR code on screen", expected, last)
    }
    private fun scanQr(): String {
        val screen = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
            .copy(Bitmap.Config.ARGB_8888, false)
        val pixels = IntArray(screen.width * screen.height)
        screen.getPixels(pixels, 0, screen.width, 0, 0, screen.width, screen.height)
        val source = RGBLuminanceSource(screen.width, screen.height, pixels)
        return QRCodeReader().decode(BinaryBitmap(HybridBinarizer(source)), mapOf(DecodeHintType.TRY_HARDER to true)).text
    }

    @Test fun everythingWorksTogether() {
        if (Build.VERSION.SDK_INT >= 33) {
            InstrumentationRegistry.getInstrumentation().uiAutomation
                .grantRuntimePermission(context.packageName, Manifest.permission.POST_NOTIFICATIONS)
        }

        // 1. First launch
        waitFor("नमस्ते")
        shot("1-setup")
        type("setup-person", "Ramesh")
        type("setup-job", "Mandir Seva")
        type("setup-rate", "1500")
        tap("save-job")
        waitForTag("log-full")
        shot("2-home-empty")

        // 2. Notes folder through Android's own picker
        rule.onNodeWithText("जगह चुनें / Choose location").performScrollTo().performClick()
        // The button's words differ between Android versions, and older ones ask nothing after it.
        val use = device.wait(Until.findObject(By.text(button("use this folder|select|allow access to .*"))), 20_000)
        if (use == null) shot("failed-picker")
        assertNotNull("The folder picker has no select button", use)
        use.click()
        device.wait(Until.findObject(By.text(button("allow"))), 6_000)?.click()
        rule.waitUntil("The notes card goes away", 20_000) {
            rule.onAllNodesWithText("जगह चुनें / Choose location").fetchSemanticsNodes().isEmpty()
        }

        // 3. One tap logs the day, writes the note and confirms
        tapScrolled("log-full")
        waitForTag("edit-today")
        waitForNote(DEFAULT_FOLDER, "| Full day | 8h | ₹1,500 | ₹1,500 |")
        val manager = context.getSystemService(NotificationManager::class.java)
        rule.waitUntil("A confirmation is shown", 10_000) { manager.activeNotifications.isNotEmpty() }
        val shown = manager.activeNotifications.single().notification
        assertTrue(shown.extras.getString("android.text")!!.contains("Note updated: Work & Payment Log"))

        // 4. Edit: overtime, own pay, note above the keyboard
        tapScrolled("edit-today")
        waitFor("दिन बदलें")
        rule.onNodeWithText("ओवरटाइम").performClick()
        waitFor("10h, ₹1,875")
        type("day-pay", "2000")
        rule.onNodeWithTag("day-note").performTextInput("Mela")
        rule.waitUntil("The note box is fully above the Save button while typing", 5_000) {
            rule.onNodeWithTag("day-note").getUnclippedBoundsInRoot().bottom <=
                rule.onNodeWithTag("save-day").getUnclippedBoundsInRoot().top
        }
        shot("3-day")
        tap("save-day")
        waitForNote(DEFAULT_FOLDER, "| Overtime | 10h | ₹2,000 | ₹2,000 | Mela |")
        assertTrue("old row is gone", !note(DEFAULT_FOLDER).contains("Full day"))
        waitForTag("today-hours")
        rule.onNodeWithContentDescription("${today.format(Dates.FULL)}, Overtime, 10h, ₹2,000").assertExists()

        // 5. Payment QR: a wrong ID is refused, the right one makes a code that scans
        tap("tab-pay")
        tapScrolled("add-upi")
        type2("dialog-field", "not an id")
        rule.onNodeWithTag("dialog-save").assertIsNotEnabled()
        type2("dialog-field", "ramesh.test@okbank")
        tap("dialog-save")
        waitForTag("qr")
        waitForQr("upi://pay?pa=ramesh.test@okbank&pn=Ramesh&cu=INR")
        type("qr-amount", "1250")
        waitForQr("upi://pay?pa=ramesh.test@okbank&pn=Ramesh&am=1250.00&cu=INR")
        shot("4-pay")

        // The message about the saved day covers the button for a few seconds.
        rule.waitUntil("The message goes away", 15_000) {
            rule.onAllNodesWithText("सेव हुआ", substring = true).fetchSemanticsNodes().isEmpty()
        }

        // 6. Record that payment, then a devotee whose payment is still due
        tapScrolled("received")
        type("visit-name", "Rahul")
        type("visit-seva", "Phool")
        tap("save-visit")
        waitForTag("received-today")
        rule.waitUntil("Received today is ₹1,250", 10_000) {
            rule.onAllNodesWithText("₹1,250").fetchSemanticsNodes().isNotEmpty()
        }
        tap("tab-visits")
        tap("add-visit")
        type("visit-name", "Manju")
        type("visit-amount", "251")
        tap("save-visit")
        waitFor("₹251 बाकी")
        shot("5-devotees")
        waitForNote(DEFAULT_FOLDER, "**Devotees: 2, received ₹1,250, due ₹251**")
        rule.onNodeWithTag("search").performTextInput("phool")
        rule.waitUntil("Search hides Manju", 5_000) { rule.onAllNodesWithText("Manju").fetchSemanticsNodes().isEmpty() }
        rule.onNodeWithText("Rahul").assertExists()

        // 7. Hours, home, profile
        tap("tab-hours")
        waitFor("1 दिन, ₹2,000")
        shot("6-hours")
        tap("tab-home")
        waitFor("2 भक्त मिले")
        shot("7-home")
        tap("tab-me")
        shot("8-me")

        // 8. Renaming the folder moves the note with it
        tapScrolled("rename-folder")
        type2("dialog-field", "Seva")
        tap("dialog-save")
        waitForNote("Seva", "Mela")
        assertEquals("old folder is gone", null, folder(DEFAULT_FOLDER))

        // 9. Delete the day
        tap("tab-home")
        tapScrolled("edit-today")
        waitFor("दिन बदलें")
        rule.onNodeWithContentDescription("Delete").performClick()
        rule.onAllNodesWithText("हटाएं / Delete").onFirst().performClick()
        waitForTag("log-full")
        waitForNote("Seva", "Devotees: 2")
        assertTrue("the day is gone", !note("Seva").contains("Overtime"))
    }

    /** Dialog fields do not scroll. */
    private fun type2(tag: String, text: String) { waitForTag(tag); rule.onNodeWithTag(tag).performTextReplacement(text) }
}
