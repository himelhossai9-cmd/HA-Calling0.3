package com.example

import android.app.Application
import android.content.IntentFilter
import android.os.Build
import com.example.data.local.HaCallingDatabase
import com.example.sip.SipEngine
import com.example.telecom.CallActionReceiver
import com.example.telecom.UnifiedCallManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class HaCallingApplication : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        UnifiedCallManager.getInstance(this)

        val filter = IntentFilter().apply {
            addAction(UnifiedCallManager.ACTION_ANSWER_CALL)
            addAction(UnifiedCallManager.ACTION_DECLINE_CALL)
            addAction(UnifiedCallManager.ACTION_HANGUP_CALL)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(CallActionReceiver(), filter, RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            registerReceiver(CallActionReceiver(), filter)
        }

        // Auto-register active SIP account on launch if configured
        appScope.launch {
            val active = HaCallingDatabase.getInstance(this@HaCallingApplication)
                .haCallingDao()
                .getActiveSipAccount()
            if (active != null && active.autoRegister) {
                SipEngine.getInstance(this@HaCallingApplication).registerAccount(active)
            }
        }
    }
}
