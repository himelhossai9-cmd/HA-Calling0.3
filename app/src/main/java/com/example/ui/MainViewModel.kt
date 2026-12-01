package com.example.ui

import android.Manifest
import android.app.Application
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.HaCallingDatabase
import com.example.data.local.SipAccountEntity
import com.example.data.prefs.DialerPreferences
import com.example.data.prefs.DialerSettings
import com.example.data.prefs.PreferredCallLine
import com.example.data.security.PasswordCrypto
import com.example.data.system.CallDirection
import com.example.data.system.CallHistoryItem
import com.example.data.system.CallLineType
import com.example.data.system.DeviceContact
import com.example.data.system.SimSlotInfo
import com.example.data.system.SystemTelecomRepository
import com.example.sip.SipEngine
import com.example.sip.SipRegistrationStatus
import com.example.telecom.UnifiedCallManager
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class RecentsFilter {
    ALL,
    MISSED,
    SIM,
    SIP
}

data class PendingCallRequest(
    val target: String,
    val displayName: String? = null
)

data class MainUiState(
    val isDefaultDialer: Boolean = false,
    val hasCallPhonePermission: Boolean = false,
    val hasPhoneStatePermission: Boolean = false,
    val hasContactsPermission: Boolean = false,
    val hasCallLogPermission: Boolean = false,
    val hasMicPermission: Boolean = false,
    val simSlots: List<SimSlotInfo> = emptyList(),
    val sipAccounts: List<SipAccountEntity> = emptyList(),
    val sipStatus: SipRegistrationStatus = SipRegistrationStatus(),
    val settings: DialerSettings = DialerSettings(),
    val dialInput: String = "",
    val t9Matches: List<DeviceContact> = emptyList(),
    val contacts: List<DeviceContact> = emptyList(),
    val contactQuery: String = "",
    val callHistory: List<CallHistoryItem> = emptyList(),
    val recentsFilter: RecentsFilter = RecentsFilter.ALL,
    val pendingCallRequest: PendingCallRequest? = null,
    val editingSipAccount: SipAccountEntity? = null,
    val showSipAccountDialog: Boolean = false,
    val bannerMessage: String? = null
) {
    val activeSipAccount: SipAccountEntity?
        get() = sipAccounts.firstOrNull { it.isActive } ?: sipAccounts.firstOrNull()

    val filteredContacts: List<DeviceContact>
        get() {
            val q = contactQuery.trim()
            if (q.isEmpty()) return contacts
            return contacts.filter {
                it.name.contains(q, ignoreCase = true) ||
                    it.phoneNumber.contains(q, ignoreCase = true)
            }
        }

    val filteredCallHistory: List<CallHistoryItem>
        get() = when (recentsFilter) {
            RecentsFilter.ALL -> callHistory
            RecentsFilter.MISSED -> callHistory.filter { it.direction == CallDirection.MISSED }
            RecentsFilter.SIM -> callHistory.filter {
                it.lineType == CallLineType.SIM_1 || it.lineType == CallLineType.SIM_2
            }
            RecentsFilter.SIP -> callHistory.filter { it.lineType == CallLineType.SIP }
        }
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val dao = HaCallingDatabase.getInstance(application).haCallingDao()
    private val telecomRepo = SystemTelecomRepository(application)
    private val preferences = DialerPreferences(application)
    private val sipEngine = SipEngine.getInstance(application)
    private val callManager = UnifiedCallManager.getInstance(application)

    private val _localState = MutableStateFlow(LocalMutableState())

    private data class LocalMutableState(
        val isDefaultDialer: Boolean = false,
        val hasCallPhone: Boolean = false,
        val hasPhoneState: Boolean = false,
        val hasContacts: Boolean = false,
        val hasCallLog: Boolean = false,
        val hasMic: Boolean = false,
        val simSlots: List<SimSlotInfo> = emptyList(),
        val dialInput: String = "",
        val contacts: List<DeviceContact> = emptyList(),
        val contactQuery: String = "",
        val systemLogs: List<CallHistoryItem> = emptyList(),
        val recentsFilter: RecentsFilter = RecentsFilter.ALL,
        val pendingCallRequest: PendingCallRequest? = null,
        val editingSipAccount: SipAccountEntity? = null,
        val showSipAccountDialog: Boolean = false,
        val bannerMessage: String? = null
    )

    val uiState: StateFlow<MainUiState> = combine(
        _localState,
        dao.observeSipAccounts(),
        dao.observeSipCallHistory(),
        sipEngine.registrationStatus,
        preferences.settingsFlow
    ) { local, sipAccounts, sipLogs, sipStatus, settings ->
        val sipHistoryItems = sipLogs.map { entity ->
            CallHistoryItem(
                id = "sip_${entity.id}",
                displayName = entity.remoteDisplayName.ifBlank { entity.remoteUri },
                numberOrUri = entity.remoteUri,
                direction = runCatching { CallDirection.valueOf(entity.direction) }
                    .getOrDefault(CallDirection.OUTGOING),
                lineType = CallLineType.SIP,
                lineLabel = if (entity.accountLabel.isNotBlank()) {
                    "SIP • ${entity.accountLabel}"
                } else {
                    "SIP Calling"
                },
                timestampMillis = entity.timestamp,
                durationSeconds = entity.durationSeconds
            )
        }
        val mergedLogs = (local.systemLogs + sipHistoryItems)
            .sortedByDescending { it.timestampMillis }

        MainUiState(
            isDefaultDialer = local.isDefaultDialer,
            hasCallPhonePermission = local.hasCallPhone,
            hasPhoneStatePermission = local.hasPhoneState,
            hasContactsPermission = local.hasContacts,
            hasCallLogPermission = local.hasCallLog,
            hasMicPermission = local.hasMic,
            simSlots = local.simSlots,
            sipAccounts = sipAccounts,
            sipStatus = sipStatus,
            settings = settings,
            dialInput = local.dialInput,
            t9Matches = computeT9Matches(local.dialInput, local.contacts),
            contacts = local.contacts,
            contactQuery = local.contactQuery,
            callHistory = mergedLogs,
            recentsFilter = local.recentsFilter,
            pendingCallRequest = local.pendingCallRequest,
            editingSipAccount = local.editingSipAccount,
            showSipAccountDialog = local.showSipAccountDialog,
            bannerMessage = local.bannerMessage
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = MainUiState()
    )

    init {
        refreshSystemState()
    }

    fun refreshSystemState() {
        val isDefault = telecomRepo.isDefaultDialer()
        val hasCallPhone = telecomRepo.hasPermission(Manifest.permission.CALL_PHONE)
        val hasPhoneState = telecomRepo.hasPermission(Manifest.permission.READ_PHONE_STATE)
        val hasContacts = telecomRepo.hasPermission(Manifest.permission.READ_CONTACTS)
        val hasCallLog = telecomRepo.hasPermission(Manifest.permission.READ_CALL_LOG)
        val hasMic = telecomRepo.hasPermission(Manifest.permission.RECORD_AUDIO)
        val slots = telecomRepo.loadDualSimSlots()

        _localState.value = _localState.value.copy(
            isDefaultDialer = isDefault,
            hasCallPhone = hasCallPhone,
            hasPhoneState = hasPhoneState,
            hasContacts = hasContacts,
            hasCallLog = hasCallLog,
            hasMic = hasMic,
            simSlots = slots
        )

        viewModelScope.launch {
            val loadedContacts = telecomRepo.loadContacts()
            val loadedLogs = telecomRepo.loadSystemCallLogs()
            _localState.value = _localState.value.copy(
                contacts = loadedContacts,
                systemLogs = loadedLogs
            )
        }
    }

    fun createDefaultDialerIntent(): Intent? = telecomRepo.createSetDefaultDialerIntent()

    fun appendDialChar(ch: String) {
        _localState.value = _localState.value.copy(
            dialInput = _localState.value.dialInput + ch
        )
    }

    fun setDialInput(value: String) {
        _localState.value = _localState.value.copy(dialInput = value)
    }

    fun backspaceDialInput() {
        val cur = _localState.value.dialInput
        if (cur.isNotEmpty()) {
            _localState.value = _localState.value.copy(dialInput = cur.dropLast(1))
        }
    }

    fun clearDialInput() {
        _localState.value = _localState.value.copy(dialInput = "")
    }

    fun updateContactQuery(query: String) {
        _localState.value = _localState.value.copy(contactQuery = query)
    }

    fun setRecentsFilter(filter: RecentsFilter) {
        _localState.value = _localState.value.copy(recentsFilter = filter)
    }

    fun requestCallWithLinePicker(target: String, displayName: String? = null) {
        val cleaned = target.trim()
        if (cleaned.isEmpty()) {
            showBanner("Enter a phone number or SIP address first")
            return
        }
        val preferred = uiState.value.settings.preferredLine
        when (preferred) {
            PreferredCallLine.ASK_ALWAYS -> {
                _localState.value = _localState.value.copy(
                    pendingCallRequest = PendingCallRequest(cleaned, displayName)
                )
            }
            PreferredCallLine.SIM_1 -> placeCallViaLine(
                PendingCallRequest(cleaned, displayName),
                CallLineType.SIM_1
            )
            PreferredCallLine.SIM_2 -> placeCallViaLine(
                PendingCallRequest(cleaned, displayName),
                CallLineType.SIM_2
            )
            PreferredCallLine.SIP -> placeCallViaLine(
                PendingCallRequest(cleaned, displayName),
                CallLineType.SIP
            )
        }
    }

    fun openLinePickerExplicit(target: String, displayName: String? = null) {
        val cleaned = target.trim()
        if (cleaned.isEmpty()) {
            showBanner("Enter a phone number or SIP address first")
            return
        }
        _localState.value = _localState.value.copy(
            pendingCallRequest = PendingCallRequest(cleaned, displayName)
        )
    }

    fun dismissLinePicker() {
        _localState.value = _localState.value.copy(pendingCallRequest = null)
    }

    fun placeCallViaLine(request: PendingCallRequest, lineType: CallLineType) {
        _localState.value = _localState.value.copy(pendingCallRequest = null)
        when (lineType) {
            CallLineType.SIM_1, CallLineType.SIM_2 -> {
                val slotIdx = if (lineType == CallLineType.SIM_1) 0 else 1
                val slot = uiState.value.simSlots.getOrNull(slotIdx)
                if (slot == null) {
                    showBanner("SIM ${slotIdx + 1} is unavailable")
                    return
                }
                if (!uiState.value.hasCallPhonePermission) {
                    showBanner("Please grant Phone permission to place SIM calls")
                    return
                }
                val result = telecomRepo.placeCellularCall(request.target, slot)
                result.onFailure { err ->
                    showBanner(err.localizedMessage ?: "Unable to place call")
                }
            }
            CallLineType.SIP -> {
                val activeAccount = uiState.value.activeSipAccount
                if (activeAccount == null) {
                    openAddSipAccountDialog()
                    showBanner("Sign in to a SIP account to use SIP Calling")
                    return
                }
                if (!uiState.value.hasMicPermission) {
                    showBanner("Microphone permission is needed for SIP voice calls")
                    return
                }
                callManager.startOutgoingSipCall(request.target, request.displayName)
            }
        }
    }

    fun openAddSipAccountDialog(existing: SipAccountEntity? = null) {
        _localState.value = _localState.value.copy(
            editingSipAccount = existing,
            showSipAccountDialog = true
        )
    }

    fun dismissSipAccountDialog() {
        _localState.value = _localState.value.copy(
            editingSipAccount = null,
            showSipAccountDialog = false
        )
    }

    fun saveAndRegisterSipAccount(
        id: Long,
        displayName: String,
        username: String,
        authId: String,
        password: String,
        domain: String,
        port: Int,
        transport: String,
        autoRegister: Boolean
    ) {
        viewModelScope.launch {
            val existing = if (id > 0) dao.getSipAccountById(id) else null
            val finalEncryptedPw = if (password.isNotEmpty()) {
                PasswordCrypto.encrypt(password)
            } else {
                existing?.encryptedPassword ?: ""
            }
            val entity = SipAccountEntity(
                id = id,
                displayName = displayName.trim().ifBlank { username.trim() },
                username = username.trim(),
                authId = authId.trim(),
                encryptedPassword = finalEncryptedPw,
                domain = domain.trim(),
                port = port.coerceIn(1, 65535),
                transport = transport,
                isActive = true,
                autoRegister = autoRegister
            )
            dao.deactivateAllAccounts()
            val savedId = dao.insertSipAccount(entity)
            val savedEntity = entity.copy(id = if (id > 0) id else savedId)
            dismissSipAccountDialog()
            sipEngine.registerAccount(savedEntity)
            showBanner("Connecting SIP account ${savedEntity.username}@${savedEntity.domain}...")
        }
    }

    fun activateAndRegisterAccount(account: SipAccountEntity) {
        viewModelScope.launch {
            dao.setOnlyActiveAccount(account.id)
            sipEngine.registerAccount(account.copy(isActive = true))
        }
    }

    fun reconnectActiveSip() {
        val active = uiState.value.activeSipAccount ?: return
        sipEngine.registerAccount(active)
    }

    fun disconnectSip() {
        sipEngine.unregister()
    }

    fun deleteSipAccount(account: SipAccountEntity) {
        viewModelScope.launch {
            if (uiState.value.sipStatus.accountId == account.id) {
                sipEngine.unregister()
            }
            dao.deleteSipAccount(account.id)
            showBanner("Removed ${account.username}@${account.domain}")
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { preferences.setThemeMode(mode) }
    }

    fun setDialpadTones(enabled: Boolean) {
        viewModelScope.launch { preferences.setDialpadTones(enabled) }
    }

    fun setDialpadHaptics(enabled: Boolean) {
        viewModelScope.launch { preferences.setDialpadHaptics(enabled) }
    }

    fun setPreferredLine(line: PreferredCallLine) {
        viewModelScope.launch { preferences.setPreferredLine(line) }
    }

    fun showBanner(message: String) {
        _localState.value = _localState.value.copy(bannerMessage = message)
    }

    fun clearBanner() {
        _localState.value = _localState.value.copy(bannerMessage = null)
    }

    private fun computeT9Matches(input: String, contacts: List<DeviceContact>): List<DeviceContact> {
        val cleaned = input.trim()
        if (cleaned.isEmpty()) return emptyList()
        val digitsOnly = cleaned.filter { it.isDigit() }
        return contacts.filter { contact ->
            contact.normalizedNumber.contains(cleaned) ||
                contact.name.contains(cleaned, ignoreCase = true) ||
                (digitsOnly.isNotEmpty() && nameToT9Digits(contact.name).contains(digitsOnly))
        }.take(4)
    }

    private fun nameToT9Digits(name: String): String {
        val sb = StringBuilder(name.length)
        for (ch in name.uppercase()) {
            val d = when (ch) {
                in 'A'..'C' -> '2'
                in 'D'..'F' -> '3'
                in 'G'..'I' -> '4'
                in 'J'..'L' -> '5'
                in 'M'..'O' -> '6'
                in 'P'..'S' -> '7'
                in 'T'..'V' -> '8'
                in 'W'..'Z' -> '9'
                in '0'..'9' -> ch
                else -> continue
            }
            sb.append(d)
        }
        return sb.toString()
    }
}
