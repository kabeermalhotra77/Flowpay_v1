package com.flowpay.upi.offline.services

import android.util.Log
import com.getcapacitor.JSObject
import com.getcapacitor.Plugin
import com.getcapacitor.PluginCall
import com.getcapacitor.annotation.CapacitorPlugin
import com.getcapacitor.PluginMethod
import java.util.concurrent.ConcurrentLinkedQueue

class USSDEventBridge {
    companion object {
        private const val TAG = "USSDEventBridge"
        private var eventQueue = ConcurrentLinkedQueue<USSDEvent>()
        private var plugin: USSDEventPlugin? = null
    }

    data class USSDEvent(
        val type: String,
        val data: Map<String, Any>,
        val timestamp: Long = System.currentTimeMillis()
    )

    fun sendEvent(eventType: String, data: Map<String, Any>) {
        val event = USSDEvent(eventType, data)
        eventQueue.offer(event)

        plugin?.let { p ->
            p.sendEventToJS(event)
        }

        Log.d(TAG, "Event queued: $eventType")
    }

    fun setPlugin(plugin: USSDEventPlugin) {
        USSDEventBridge.plugin = plugin

        while (eventQueue.isNotEmpty()) {
            val event = eventQueue.poll()
            if (event != null) {
                plugin.sendEventToJS(event)
            }
        }
    }
}

@CapacitorPlugin(name = "USSDEventPlugin")
class USSDEventPlugin : Plugin() {

    companion object {
        private const val TAG = "USSDEventPlugin"
    }

    private val eventBridge = USSDEventBridge()
    private var lastEncryptedPIN: String? = null

    override fun load() {
        super.load()
        eventBridge.setPlugin(this)
        Log.d(TAG, "USSD Event Plugin loaded")
    }

    @PluginMethod
    fun startListening(call: PluginCall) {
        bridge.saveCall(call)

        val result = JSObject()
        result.put("success", true)
        result.put("message", "Started listening for USSD events")
        call.resolve(result)
    }

    @PluginMethod
    fun setPaymentContext(call: PluginCall) {
        val vpa = call.getString("vpa") ?: ""
        val amount = call.getString("amount") ?: ""
        val pin = call.getString("pin") ?: ""
        val bankId = call.getString("bankId") ?: ""

        val accessibilityService = FlowpayUssdAccessibilityService.getInstance()
        accessibilityService?.setPaymentContext(vpa, amount, pin, bankId)

        val result = JSObject()
        result.put("success", true)
        call.resolve(result)
    }

    @PluginMethod
    fun resetSession(call: PluginCall) {
        val accessibilityService = FlowpayUssdAccessibilityService.getInstance()
        accessibilityService?.resetSession()

        val result = JSObject()
        result.put("success", true)
        call.resolve(result)
    }

    @PluginMethod
    fun setSecurePIN(call: PluginCall) {
        val encryptedPIN = call.getString("encryptedPIN")
        lastEncryptedPIN = encryptedPIN
        val result = JSObject()
        result.put("success", true)
        call.resolve(result)
    }

    fun sendEventToJS(event: USSDEventBridge.USSDEvent) {
        val eventData = JSObject()
        eventData.put("type", event.type)
        eventData.put("timestamp", event.timestamp)

        val dataObject = JSObject()
        event.data.forEach { (key, value) ->
            when (value) {
                is String -> dataObject.put(key, value)
                is Int -> dataObject.put(key, value)
                is Boolean -> dataObject.put(key, value)
                is Double -> dataObject.put(key, value)
                is Long -> dataObject.put(key, value)
                else -> dataObject.put(key, value.toString())
            }
        }
        eventData.put("data", dataObject)

        notifyListeners("ussdEvent", eventData)
        Log.d(TAG, "Event sent to JS: ${event.type}")
    }
}
