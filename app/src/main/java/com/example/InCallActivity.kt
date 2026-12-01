package com.example

import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.telecom.UnifiedCallManager
import com.example.telecom.UnifiedCallState
import com.example.ui.screens.InCallScreen
import com.example.ui.theme.HaCallingTheme
import kotlinx.coroutines.delay

class InCallActivity : ComponentActivity() {

    private val callManager by lazy { UnifiedCallManager.getInstance(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        configureLockScreenFlags()

        setContent {
            val callState by callManager.callState.collectAsStateWithLifecycle()

            LaunchedEffect(callState.state) {
                if (callState.state == UnifiedCallState.DISCONNECTED) {
                    delay(900)
                    callManager.clearEndedState()
                    finish()
                } else if (callState.state == UnifiedCallState.IDLE) {
                    delay(400)
                    if (callManager.callState.value.state == UnifiedCallState.IDLE) {
                        finish()
                    }
                }
            }

            HaCallingTheme {
                InCallScreen(
                    callState = callState,
                    onAnswer = { callManager.answer() },
                    onHangupOrDecline = { callManager.declineOrHangup() },
                    onToggleMute = { callManager.toggleMute() },
                    onToggleSpeaker = { callManager.toggleSpeaker() },
                    onToggleHold = { callManager.toggleHold() },
                    onSendDtmf = { digit -> callManager.sendDtmf(digit) }
                )
            }
        }
    }

    private fun configureLockScreenFlags() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
            )
        }
    }
}
