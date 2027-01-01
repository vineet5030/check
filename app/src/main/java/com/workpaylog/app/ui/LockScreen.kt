package com.workpaylog.app.ui

import android.app.Activity
import android.app.KeyguardManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/** Uses the phone's own fingerprint, PIN or pattern screen, so the app never sees or stores a secret. */
@Composable
fun LockScreen(onUnlocked: () -> Unit) {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (it.resultCode == Activity.RESULT_OK) onUnlocked()
    }
    val unlock = {
        // Deprecated in favour of BiometricPrompt, but it is the one call that works the same from Android 8 on.
        @Suppress("DEPRECATION")
        val intent = context.getSystemService(KeyguardManager::class.java)
            .createConfirmDeviceCredentialIntent("SevaPay", "ऐप खोलने के लिए पुष्टि करें")
        // No screen lock on this phone: there is nothing to check against, so do not shut the user out.
        if (intent == null) onUnlocked() else launcher.launch(intent)
    }
    LaunchedEffect(Unit) { unlock() }

    Column(
        Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
    ) {
        Greeting("लॉगिन / Login")
        MainButton("फिंगरप्रिंट या PIN से खोलें", unlock, Modifier.fillMaxWidth())
        Text(
            "आपका हिसाब आपके फोन में सेव होता है\nYour records are saved on your phone",
            color = Seva.muted, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium,
        )
    }
}
