package com.flowpay.upi.offline.plugins.ussd

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.telephony.SubscriptionInfo
import android.telephony.SubscriptionManager
import androidx.annotation.RequiresPermission
import com.getcapacitor.*
import com.getcapacitor.annotation.CapacitorPlugin
import com.getcapacitor.annotation.Permission
import com.getcapacitor.annotation.PermissionCallback
import org.json.JSONArray

@CapacitorPlugin(
    name = "USSDPlugin",
    permissions = [
        Permission(strings = [Manifest.permission.CALL_PHONE], alias = "call"),
        Permission(strings = [Manifest.permission.READ_PHONE_STATE], alias = "phoneState")
    ]
)
class USSDPlugin : Plugin() {

    @PluginMethod
    fun isUSSDSupported(call: PluginCall) {
        val supported = true // Basic assumption; dialing supported on Android devices
        val ret = JSObject()
        ret.put("supported", supported)
        call.resolve(ret)
    }

    @PluginMethod
    fun getDualSimInfo(call: PluginCall) {
        val sm = activity.getSystemService(SubscriptionManager::class.java)
        val list: List<SubscriptionInfo> = try {
            sm.activeSubscriptionInfoList ?: emptyList()
        } catch (e: SecurityException) {
            emptyList()
        } catch (e: Exception) {
            emptyList()
        }
        val ret = JSObject()
        ret.put("isDualSim", list.size >= 2)
        ret.put("simCount", list.size)
        val sims = JSONArray()
        list.forEach { info ->
            val item = JSObject()
            item.put("displayName", info.displayName?.toString() ?: "")
            item.put("carrierName", info.carrierName?.toString() ?: "")
            item.put("subscriptionId", info.subscriptionId)
            sims.put(item)
        }
        ret.put("simInfo", sims)
        call.resolve(ret)
    }

    @PluginMethod
    fun checkPermissions(call: PluginCall) {
        val ret = JSObject()
        ret.put("call", hasPermission("call"))
        ret.put("phoneState", hasPermission("phoneState"))
        call.resolve(ret)
    }

    @PluginMethod
    fun requestPermissions(call: PluginCall) {
        pluginRequestPermissions(arrayOf("call", "phoneState"), call, "onPermissionsResult")
    }

    @PermissionCallback
    fun onPermissionsResult(call: PluginCall) {
        val ret = JSObject()
        ret.put("call", hasPermission("call"))
        ret.put("phoneState", hasPermission("phoneState"))
        call.resolve(ret)
    }

    private var selectedSimSlot: Int = 0

    @PluginMethod
    fun selectSIM(call: PluginCall) {
        selectedSimSlot = call.getInt("simSlot", 0)
        call.resolve()
    }

    @PluginMethod
    @RequiresPermission(Manifest.permission.CALL_PHONE)
    fun dialUSSD(call: PluginCall) {
        if (!hasPermission("call")) {
            call.reject("CALL_PHONE permission not granted")
            return
        }
        val raw = call.getString("ussdCode") ?: run {
            call.reject("ussdCode is required")
            return
        }
        val encoded = Uri.encode(raw)
        val uri = Uri.parse("tel:$encoded")

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val telecom = activity.getSystemService(TelecomManager::class.java)
                val bundle = android.os.Bundle()
                // Attempt to select SIM by account handle when possible
                try {
                    val sm = activity.getSystemService(SubscriptionManager::class.java)
                    val subs = sm.activeSubscriptionInfoList ?: emptyList()
                    val index = if (selectedSimSlot in subs.indices) selectedSimSlot else 0
                    if (subs.isNotEmpty()) {
                        val sub = subs[index]
                        val handles: List<PhoneAccountHandle> = telecom.callCapablePhoneAccounts
                        val match = handles.firstOrNull { it.id?.contains(sub.subscriptionId.toString()) == true }
                        if (match != null) {
                            bundle.putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, match)
                        }
                    }
                } catch (_: Exception) { }

                try {
                    telecom.placeCall(uri, bundle)
                } catch (e: Exception) {
                    // Fallback to ACTION_CALL intent if direct placeCall fails on some devices
                    val intent = Intent(Intent.ACTION_CALL, uri)
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    activity.startActivity(intent)
                }
            } else {
                val intent = Intent(Intent.ACTION_CALL, uri)
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                activity.startActivity(intent)
            }

            call.resolve()
        } catch (e: SecurityException) {
            call.reject("CALL_PHONE permission not granted")
        } catch (e: Exception) {
            call.reject("Failed to dial USSD: ${e.message}")
        }
    }
}
