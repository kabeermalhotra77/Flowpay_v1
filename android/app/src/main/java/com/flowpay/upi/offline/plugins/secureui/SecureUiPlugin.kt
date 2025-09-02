package com.flowpay.upi.offline.plugins.secureui

import android.view.WindowManager
import com.getcapacitor.CapacitorPlugin
import com.getcapacitor.Plugin
import com.getcapacitor.PluginMethod
import com.getcapacitor.annotation.PluginMethod
import com.getcapacitor.JSObject

@CapacitorPlugin(name = "SecureUi")
class SecureUiPlugin : Plugin() {

    @PluginMethod
    fun enableSecureMode(call: com.getcapacitor.PluginCall) {
        activity.runOnUiThread {
            activity.window.setFlags(
                WindowManager.LayoutParams.FLAG_SECURE,
                WindowManager.LayoutParams.FLAG_SECURE
            )
        }
        call.resolve()
    }

    @PluginMethod
    fun disableSecureMode(call: com.getcapacitor.PluginCall) {
        activity.runOnUiThread {
            activity.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        call.resolve()
    }

    @PluginMethod
    fun setSecureForPin(call: com.getcapacitor.PluginCall) {
        val enabled = call.getBoolean("enabled", true)
        activity.runOnUiThread {
            if (enabled) {
                activity.window.setFlags(
                    WindowManager.LayoutParams.FLAG_SECURE,
                    WindowManager.LayoutParams.FLAG_SECURE
                )
            } else {
                activity.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
        }
        val ret = JSObject()
        ret.put("enabled", enabled)
        call.resolve(ret)
    }
}

