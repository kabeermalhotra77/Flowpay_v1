package com.flowpay.upi.offline.plugins.accessibility

import android.content.ComponentName
import android.content.Intent
import android.provider.Settings
import android.text.TextUtils
import com.getcapacitor.*
import com.getcapacitor.annotation.CapacitorPlugin

@CapacitorPlugin(name = "AccessibilityPlugin")
class AccessibilityPlugin : Plugin() {

    @PluginMethod
    fun isAccessibilityServiceEnabled(call: PluginCall) {
        val enabled = isServiceEnabled()
        val ret = JSObject()
        ret.put("enabled", enabled)
        call.resolve(ret)
    }

    @PluginMethod
    fun openAccessibilitySettings(call: PluginCall) {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        activity.startActivity(intent)
        call.resolve()
    }

    @PluginMethod
    fun requestAccessibilityPermission(call: PluginCall) {
        // On Android, user must manually enable the service in settings
        val ret = JSObject()
        ret.put("message", "Please enable FlowPay USSD Accessibility Service in settings")
        call.resolve(ret)
    }

    @PluginMethod
    fun getAccessibilityServiceStatus(call: PluginCall) {
        val ret = JSObject()
        ret.put("enabled", isServiceEnabled())
        ret.put("serviceName", serviceId())
        ret.put("message", if (isServiceEnabled()) "Enabled" else "Disabled")
        call.resolve(ret)
    }

    private fun isServiceEnabled(): Boolean {
        val expected = serviceId()
        val enabled = Settings.Secure.getInt(context.contentResolver, Settings.Secure.ACCESSIBILITY_ENABLED, 0) == 1
        if (!enabled) return false
        val settingValue = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
        val splitter = TextUtils.SimpleStringSplitter(':')
        splitter.setString(settingValue)
        while (splitter.hasNext()) {
            val s = splitter.next()
            if (s.equals(expected, ignoreCase = true)) return true
        }
        return false
    }

    private fun serviceId(): String {
        val cn = ComponentName(context, com.flowpay.upi.offline.services.FlowpayUssdAccessibilityService::class.java)
        return cn.flattenToString()
    }
}

