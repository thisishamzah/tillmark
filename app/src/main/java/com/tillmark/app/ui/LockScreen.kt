package com.tillmark.app.ui

import androidx.biometric.AuthenticationRequest
import androidx.biometric.AuthenticationRequest.Companion.biometricRequest
import androidx.biometric.AuthenticationResult
import androidx.biometric.compose.rememberAuthenticationLauncher
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect

/** Returns a function that asks for the phone's fingerprint, face or PIN. */
@Composable
fun rememberPhoneCheck(title: String, onProblem: (String) -> Unit = {}, onPassed: () -> Unit): () -> Unit {
    val passed by rememberUpdatedState(onPassed)
    val failed by rememberUpdatedState(onProblem)
    val launcher = rememberAuthenticationLauncher { result ->
        when (result) {
            is AuthenticationResult.Success -> passed()
            is AuthenticationResult.Error -> failed(result.errString.toString())
            else -> Unit
        }
    }
    return { launcher.launch(biometricRequest(title, AuthenticationRequest.Biometric.Fallback.DeviceCredential) {}) }
}

@Composable
fun LockScreen(onUnlock: () -> Unit) {
    var problem by remember { mutableStateOf<String?>(null) }
    var hasAsked by remember { mutableStateOf(false) }
    val ask = rememberPhoneCheck("Open Tillmark", { problem = it }, onUnlock)
    // Asks by itself once. After a cancel, the button asks again.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (!hasAsked) {
            hasAsked = true
            ask()
        }
    }
    val colors = LocalMoneyColors.current
    Column(
        Modifier.fillMaxSize().background(colors.band).padding(32.dp),
        Arrangement.spacedBy(16.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
    ) {
        Text("Tillmark is locked", color = colors.onBand, style = MaterialTheme.typography.headlineSmall)
        Text(
            problem ?: "Use your fingerprint, face or phone PIN to see your books.",
            color = colors.onBand.copy(alpha = 0.8f), textAlign = TextAlign.Center,
        )
        Button(ask, colors = ButtonDefaults.buttonColors(colors.marigold, Color(0xFF34102F))) { Text("Unlock") }
    }
}
