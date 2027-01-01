package com.workpaylog.app

import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Run after UpgradeTest without clearing the app, on a phone whose PIN is 2580. */
@RunWith(AndroidJUnit4::class)
class LockTest {
    @get:Rule val rule = createEmptyComposeRule()

    @Test fun theLockIsOfferedAndTurnedOnByThePhonesPin() {
        val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        fun waitForTag(tag: String) = rule.waitUntil("Shows $tag", 20_000) {
            runCatching { rule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }.getOrDefault(false)
        }
        ActivityScenario.launch(MainActivity::class.java).use {
            waitForTag("lock-yes")
            Thread.sleep(900)
            device.executeShellCommand("screencap -p /data/local/tmp/shots/lock-offer.png")
            rule.onNodeWithTag("lock-yes").performClick()
            Thread.sleep(4_000)
            device.executeShellCommand("input text 2580")
            device.executeShellCommand("input keyevent 66")
            waitForTag("edit-today")
        }
    }
}
