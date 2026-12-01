package com.example.telecom

import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService

class HaInCallService : InCallService() {

    private val callManager by lazy { UnifiedCallManager.getInstance(this) }
    private var currentCall: Call? = null

    private val callCallback = object : Call.Callback() {
        override fun onStateChanged(call: Call, state: Int) {
            callManager.onTelecomCallUpdated(call, callAudioState)
        }

        override fun onDetailsChanged(call: Call, details: Call.Details) {
            callManager.onTelecomCallUpdated(call, callAudioState)
        }
    }

    override fun onCreate() {
        super.onCreate()
        callManager.attachInCallService(this)
    }

    override fun onDestroy() {
        callManager.attachInCallService(null)
        currentCall?.unregisterCallback(callCallback)
        super.onDestroy()
    }

    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
        currentCall?.unregisterCallback(callCallback)
        currentCall = call
        call.registerCallback(callCallback)
        callManager.onTelecomCallUpdated(call, callAudioState)
        callManager.launchInCallActivity()
    }

    override fun onCallRemoved(call: Call) {
        super.onCallRemoved(call)
        call.unregisterCallback(callCallback)
        if (currentCall == call) {
            currentCall = null
            callManager.onTelecomCallUpdated(null, callAudioState)
        }
    }

    override fun onCallAudioStateChanged(audioState: CallAudioState) {
        super.onCallAudioStateChanged(audioState)
        currentCall?.let {
            callManager.onTelecomCallUpdated(it, audioState)
        }
    }
}
