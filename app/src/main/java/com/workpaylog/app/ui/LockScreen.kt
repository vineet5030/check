package com.workpaylog.app.ui

import android.app.Activity
import android.app.KeyguardManager
import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

@Composable
fun phoneHasLock(): Boolean =
    LocalContext.current.getSystemService(KeyguardManager::class.java).isDeviceSecure

/**
 * Opens the phone's own fingerprint, PIN or pattern screen, so the app never sees or stores a secret.
 * [onNoLock] runs when the phone has no screen lock to check against.
 */
@Composable
fun rememberPhoneCheck(onPassed: () -> Unit, onNoLock: () -> Unit): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (it.resultCode == Activity.RESULT_OK) onPassed()
    }
    return {
        // Deprecated in favour of BiometricPrompt, but it is the one call that works the same from Android 8 on.
        @Suppress("DEPRECATION")
        val intent = context.getSystemService(KeyguardManager::class.java)
            .createConfirmDeviceCredentialIntent("SevaPay", "ऐप खोलने के लिए पुष्टि करें")
        try {
            if (intent == null) onNoLock() else launcher.launch(intent)
        } catch (_: ActivityNotFoundException) {
            onNoLock()
        }
    }
}

/** Shown when the app opens with the lock on. */
@Composable
fun LockScreen(onUnlocked: () -> Unit) {
    // If the phone's screen lock was removed there is nothing to check against, so do not shut the user out.
    val unlock = rememberPhoneCheck(onPassed = onUnlocked, onNoLock = onUnlocked)
    LaunchedEffect(Unit) { unlock() }
    LoginLayout {
        MainButton("फिंगरप्रिंट या PIN से खोलें", unlock, Modifier.fillMaxWidth().testTag("unlock"))
    }
}

/** Asked once. The lock goes on only after the phone's check has passed, so it is known to work here. */
@Composable
fun LockOffer(onChosen: (Boolean) -> Unit) {
    val check = rememberPhoneCheck(onPassed = { onChosen(true) }, onNoLock = { onChosen(false) })
    LoginLayout {
        Text(
            "ऐप को अपने फोन के फिंगरप्रिंट या PIN से सुरक्षित रखें?\nLock the app with your fingerprint or PIN?",
            textAlign = TextAlign.Center,
        )
        MainButton("हां, लॉक लगाएं / Yes", check, Modifier.fillMaxWidth().testTag("lock-yes"))
        SideButton("अभी नहीं / Not now", { onChosen(false) }, Modifier.fillMaxWidth().testTag("lock-no"))
    }
}

@Composable
private fun LoginLayout(actions: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
    ) {
        Greeting("लॉगिन / Login")
        actions()
        Text(
            "आपका हिसाब आपके फोन में सेव होता है\nYour records are saved on your phone",
            color = Seva.muted, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium,
        )
    }
}
