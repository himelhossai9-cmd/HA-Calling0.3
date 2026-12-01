package com.example.data.system

import android.Manifest
import android.annotation.SuppressLint
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.CallLog
import android.provider.ContactsContract
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.telephony.SubscriptionInfo
import android.telephony.SubscriptionManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class SystemTelecomRepository(private val context: Context) {

    fun hasPermission(permission: String): Boolean {
        return ContextCompat.checkSelfPermission(context, permission) ==
            PackageManager.PERMISSION_GRANTED
    }

    fun isDefaultDialer(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = context.getSystemService(RoleManager::class.java)
            roleManager?.isRoleAvailable(RoleManager.ROLE_DIALER) == true &&
                roleManager.isRoleHeld(RoleManager.ROLE_DIALER)
        } else {
            val tm = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
            tm?.defaultDialerPackage == context.packageName
        }
    }

    fun createSetDefaultDialerIntent(): Intent? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = context.getSystemService(RoleManager::class.java)
            if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_DIALER)) {
                roleManager.createRequestRoleIntent(RoleManager.ROLE_DIALER)
            } else {
                null
            }
        } else {
            Intent(TelecomManager.ACTION_CHANGE_DEFAULT_DIALER).apply {
                putExtra(TelecomManager.EXTRA_CHANGE_DEFAULT_DIALER_PACKAGE_NAME, context.packageName)
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun loadDualSimSlots(): List<SimSlotInfo> {
        val tm = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
        val sm = context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as? SubscriptionManager

        val phoneGranted = hasPermission(Manifest.permission.READ_PHONE_STATE)
        val accounts: List<PhoneAccountHandle> = if (phoneGranted && tm != null) {
            runCatching { tm.callCapablePhoneAccounts }.getOrDefault(emptyList())
        } else {
            emptyList()
        }

        val subs: List<SubscriptionInfo> = if (phoneGranted && sm != null) {
            runCatching { sm.activeSubscriptionInfoList.orEmpty() }.getOrDefault(emptyList())
        } else {
            emptyList()
        }

        val slot0Sub = subs.firstOrNull { it.simSlotIndex == 0 } ?: subs.getOrNull(0)
        val slot1Sub = subs.firstOrNull { it.simSlotIndex == 1 } ?: subs.getOrNull(1)

        val sim1Handle = findHandleForSubscription(accounts, slot0Sub, fallbackIndex = 0)
        val sim2Handle = findHandleForSubscription(accounts, slot1Sub, fallbackIndex = 1)
            ?.takeIf { it != sim1Handle }

        val sim1Available = slot0Sub != null || sim1Handle != null
        val sim2Available = slot1Sub != null || sim2Handle != null

        val sim1Carrier = when {
            !phoneGranted -> "Phone permission needed"
            slot0Sub != null -> slot0Sub.carrierName?.toString()?.ifBlank { "SIM 1 Active" } ?: "SIM 1 Active"
            sim1Handle != null -> "SIM 1 Ready"
            else -> "No SIM detected"
        }

        val sim2Carrier = when {
            !phoneGranted -> "Phone permission needed"
            slot1Sub != null -> slot1Sub.carrierName?.toString()?.ifBlank { "SIM 2 Active" } ?: "SIM 2 Active"
            sim2Handle != null -> "SIM 2 Ready"
            else -> "No SIM detected"
        }

        return listOf(
            SimSlotInfo(
                slotNumber = 1,
                label = "SIM 1",
                carrierName = sim1Carrier,
                phoneNumber = extractNumber(slot0Sub, sm),
                phoneAccountHandle = sim1Handle,
                isAvailable = sim1Available
            ),
            SimSlotInfo(
                slotNumber = 2,
                label = "SIM 2",
                carrierName = sim2Carrier,
                phoneNumber = extractNumber(slot1Sub, sm),
                phoneAccountHandle = sim2Handle,
                isAvailable = sim2Available
            )
        )
    }

    fun resolveSimLabelForHandle(handle: PhoneAccountHandle?): CallLineType {
        if (handle == null) return CallLineType.SIM_1
        val slots = loadDualSimSlots()
        return if (slots.getOrNull(1)?.phoneAccountHandle == handle) {
            CallLineType.SIM_2
        } else {
            CallLineType.SIM_1
        }
    }

    @SuppressLint("MissingPermission")
    fun placeCellularCall(rawNumber: String, simSlot: SimSlotInfo): Result<Unit> {
        val cleaned = rawNumber.trim()
        if (cleaned.isEmpty()) {
            return Result.failure(IllegalArgumentException("Enter a phone number first"))
        }
        val tm = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
            ?: return Result.failure(IllegalStateException("Telecom service unavailable"))

        val uri = Uri.fromParts("tel", cleaned, null)
        val extras = Bundle().apply {
            simSlot.phoneAccountHandle?.let { handle ->
                putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, handle)
            }
        }

        return if (hasPermission(Manifest.permission.CALL_PHONE)) {
            runCatching {
                tm.placeCall(uri, extras)
            }.recoverCatching {
                val intent = Intent(Intent.ACTION_CALL, uri).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    simSlot.phoneAccountHandle?.let {
                        putExtra(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, it)
                    }
                }
                context.startActivity(intent)
            }
        } else {
            Result.failure(SecurityException("CALL_PHONE permission is required to place SIM calls"))
        }
    }

    suspend fun loadContacts(): List<DeviceContact> = withContext(Dispatchers.IO) {
        if (!hasPermission(Manifest.permission.READ_CONTACTS)) return@withContext emptyList()
        val contacts = mutableListOf<DeviceContact>()
        val seen = hashSetOf<String>()

        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
            ContactsContract.CommonDataKinds.Phone.STARRED
        )

        runCatching {
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                null,
                null,
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY} ASC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
                val nameCol = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY)
                val numCol = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.NUMBER)
                val starCol = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.STARRED)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val name = cursor.getString(nameCol)?.trim().orEmpty()
                    val num = cursor.getString(numCol)?.trim().orEmpty()
                    if (num.isBlank()) continue
                    val norm = num.replace(Regex("[^0-9+*#]"), "")
                    val key = "${name.lowercase()}_$norm"
                    if (!seen.add(key)) continue
                    contacts.add(
                        DeviceContact(
                            id = id,
                            name = name.ifBlank { num },
                            phoneNumber = num,
                            normalizedNumber = norm,
                            isStarred = cursor.getInt(starCol) == 1
                        )
                    )
                }
            }
        }
        contacts
    }

    @SuppressLint("MissingPermission")
    suspend fun loadSystemCallLogs(): List<CallHistoryItem> = withContext(Dispatchers.IO) {
        if (!hasPermission(Manifest.permission.READ_CALL_LOG)) return@withContext emptyList()
        val results = mutableListOf<CallHistoryItem>()
        val simSlots = loadDualSimSlots()

        val projection = arrayOf(
            CallLog.Calls._ID,
            CallLog.Calls.NUMBER,
            CallLog.Calls.CACHED_NAME,
            CallLog.Calls.TYPE,
            CallLog.Calls.DATE,
            CallLog.Calls.DURATION,
            CallLog.Calls.PHONE_ACCOUNT_ID
        )

        runCatching {
            context.contentResolver.query(
                CallLog.Calls.CONTENT_URI,
                projection,
                null,
                null,
                "${CallLog.Calls.DATE} DESC LIMIT 150"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(CallLog.Calls._ID)
                val numCol = cursor.getColumnIndexOrThrow(CallLog.Calls.NUMBER)
                val nameCol = cursor.getColumnIndexOrThrow(CallLog.Calls.CACHED_NAME)
                val typeCol = cursor.getColumnIndexOrThrow(CallLog.Calls.TYPE)
                val dateCol = cursor.getColumnIndexOrThrow(CallLog.Calls.DATE)
                val durCol = cursor.getColumnIndexOrThrow(CallLog.Calls.DURATION)
                val accCol = cursor.getColumnIndex(CallLog.Calls.PHONE_ACCOUNT_ID)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val number = cursor.getString(numCol)?.trim().orEmpty().ifBlank { "Private Number" }
                    val cachedName = cursor.getString(nameCol)?.trim().orEmpty()
                    val callType = cursor.getInt(typeCol)
                    val date = cursor.getLong(dateCol)
                    val duration = cursor.getLong(durCol)
                    val accountId = if (accCol >= 0) cursor.getString(accCol).orEmpty() else ""

                    val direction = when (callType) {
                        CallLog.Calls.INCOMING_TYPE -> CallDirection.INCOMING
                        CallLog.Calls.OUTGOING_TYPE -> CallDirection.OUTGOING
                        else -> CallDirection.MISSED
                    }

                    val isSim2 = accountId.isNotEmpty() &&
                        simSlots.getOrNull(1)?.phoneAccountHandle?.id == accountId

                    val lineType = if (isSim2) CallLineType.SIM_2 else CallLineType.SIM_1
                    val slot = if (isSim2) simSlots.getOrNull(1) else simSlots.getOrNull(0)
                    val label = if (slot != null && slot.isAvailable) {
                        "${slot.label} • ${slot.carrierName}"
                    } else {
                        if (isSim2) "SIM 2" else "SIM 1"
                    }

                    results.add(
                        CallHistoryItem(
                            id = "sys_$id",
                            displayName = cachedName.ifBlank { number },
                            numberOrUri = number,
                            direction = direction,
                            lineType = lineType,
                            lineLabel = label,
                            timestampMillis = date,
                            durationSeconds = duration
                        )
                    )
                }
            }
        }
        results
    }

    private fun findHandleForSubscription(
        accounts: List<PhoneAccountHandle>,
        sub: SubscriptionInfo?,
        fallbackIndex: Int
    ): PhoneAccountHandle? {
        if (sub != null) {
            val subIdStr = sub.subscriptionId.toString()
            val icc = sub.iccId.orEmpty()
            val matched = accounts.firstOrNull { handle ->
                handle.id == subIdStr ||
                    (icc.isNotEmpty() && handle.id.contains(icc, ignoreCase = true)) ||
                    handle.id.contains(subIdStr)
            }
            if (matched != null) return matched
        }
        return accounts.getOrNull(fallbackIndex)
    }

    @SuppressLint("MissingPermission")
    private fun extractNumber(sub: SubscriptionInfo?, sm: SubscriptionManager?): String {
        if (sub == null) return ""
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && sm != null) {
                sm.getPhoneNumber(sub.subscriptionId)
            } else {
                @Suppress("DEPRECATION")
                sub.number.orEmpty()
            }
        }.getOrDefault("")
    }
}
