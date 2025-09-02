package com.flowpay.upi.offline.services

import android.accessibilityservice.AccessibilityService
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class FlowpayUssdAccessibilityService : AccessibilityService() {

    companion object {
        private const val TAG = "FlowpayUSSD"
        private var instance: FlowpayUssdAccessibilityService? = null

        fun getInstance(): FlowpayUssdAccessibilityService? = instance
    }

    private var currentState = USSDState.IDLE
    private var paymentContext: PaymentContext? = null
    private val eventBridge = USSDEventBridge()

    enum class USSDState {
        IDLE, DIALING, MAIN_MENU, VPA_INPUT, AMOUNT_INPUT,
        PIN_INPUT, CONFIRMATION, SUCCESS, FAILED
    }

    data class PaymentContext(
        val vpa: String,
        val amount: String,
        val pin: String,
        val bankId: String
    )

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        Log.d(TAG, "USSD Accessibility Service connected")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return

        val packageName = event.packageName?.toString()
        if (!isUSSDRelatedPackage(packageName)) return

        when (event.eventType) {
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED,
            AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED,
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                processUSSDScreenUpdate(event)
            }
        }
    }

    private fun processUSSDScreenUpdate(event: AccessibilityEvent) {
        val rootNode = rootInActiveWindow ?: return
        val screenText = extractScreenText(rootNode)

        if (screenText.isBlank()) return

        Log.d(TAG, "USSD Screen: $screenText")

        val newState = analyzeScreenState(screenText)
        if (newState != currentState) {
            handleStateTransition(currentState, newState, screenText)
            currentState = newState
        }

        sendScreenUpdate(screenText, currentState)
    }

    private fun analyzeScreenState(screenText: String): USSDState {
        val text = screenText.lowercase()

        return when {
            text.contains("welcome") && text.contains("ussd") -> USSDState.MAIN_MENU

            text.contains("enter vpa") ||
            text.contains("enter upi id") ||
            text.contains("payee id") -> USSDState.VPA_INPUT

            text.contains("enter amount") ||
            text.contains("enter rs") -> USSDState.AMOUNT_INPUT

            text.contains("enter pin") ||
            text.contains("upi pin") ||
            text.contains("enter your pin") -> USSDState.PIN_INPUT

            text.contains("confirm") && (text.contains("payment") || text.contains("transfer")) -> USSDState.CONFIRMATION

            text.contains("successful") ||
            text.contains("completed") ||
            text.contains("transaction id") -> USSDState.SUCCESS

            text.contains("failed") ||
            text.contains("declined") ||
            text.contains("invalid") ||
            text.contains("insufficient") -> USSDState.FAILED

            else -> currentState
        }
    }

    private fun handleStateTransition(fromState: USSDState, toState: USSDState, screenText: String) {
        Log.d(TAG, "State transition: $fromState -> $toState")

        when (toState) {
            USSDState.MAIN_MENU -> {
                navigateMainMenu()
            }
            USSDState.VPA_INPUT -> {
                eventBridge.sendEvent("VPA_INPUT_REQUIRED", mapOf("screen" to screenText))
                inputVPA()
            }
            USSDState.AMOUNT_INPUT -> {
                eventBridge.sendEvent("AMOUNT_INPUT_REQUIRED", mapOf("screen" to screenText))
                inputAmount()
            }
            USSDState.PIN_INPUT -> {
                eventBridge.sendEvent("PIN_INPUT_REQUIRED", mapOf("screen" to screenText))
                inputPIN()
            }
            USSDState.CONFIRMATION -> {
                confirmPayment()
            }
            USSDState.SUCCESS -> {
                val transactionId = extractTransactionId(screenText)
                eventBridge.sendEvent(
                    "TRANSACTION_SUCCESS",
                    mapOf("transactionId" to transactionId, "screen" to screenText)
                )
            }
            USSDState.FAILED -> {
                val errorReason = extractErrorReason(screenText)
                eventBridge.sendEvent(
                    "TRANSACTION_FAILED",
                    mapOf("error" to errorReason, "screen" to screenText)
                )
            }
            else -> {}
        }
    }

    private fun navigateMainMenu() {
        when (paymentContext?.bankId) {
            "sbi" -> {
                inputText("1")
                performGlobalAction(GLOBAL_ACTION_BACK)
            }
            "hdfc" -> {
                inputText("2")
            }
        }
    }

    private fun inputVPA() {
        paymentContext?.vpa?.let { vpa ->
            inputText(vpa)
            pressOK()
        }
    }

    private fun inputAmount() {
        paymentContext?.amount?.let { amount ->
            inputText(amount)
            pressOK()
        }
    }

    private fun inputPIN() {
        paymentContext?.pin?.let { pin ->
            inputText(pin)
            pressOK()
        }
    }

    private fun confirmPayment() {
        val rootNode = rootInActiveWindow
        val confirmButton = findButtonWithText(rootNode, listOf("confirm", "proceed", "yes", "ok"))
        confirmButton?.performAction(AccessibilityNodeInfo.ACTION_CLICK)
    }

    private fun inputText(text: String) {
        val rootNode = rootInActiveWindow ?: return
        val editText = findEditTextNode(rootNode)

        editText?.let { node ->
            val arguments = android.os.Bundle()
            arguments.putString(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
            node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, arguments)
        }
    }

    private fun pressOK() {
        val rootNode = rootInActiveWindow
        val okButton = findButtonWithText(rootNode, listOf("ok", "send", "next", "continue"))
        okButton?.performAction(AccessibilityNodeInfo.ACTION_CLICK)
    }

    private fun findEditTextNode(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (node == null) return null

        if (node.className == "android.widget.EditText") {
            return node
        }

        for (i in 0 until node.childCount) {
            val child = node.getChild(i)
            val result = findEditTextNode(child)
            if (result != null) return result
        }

        return null
    }

    private fun findButtonWithText(node: AccessibilityNodeInfo?, textOptions: List<String>): AccessibilityNodeInfo? {
        if (node == null) return null

        val nodeText = node.text?.toString()?.lowercase()
        if (nodeText != null && textOptions.any { nodeText.contains(it) }) {
            return node
        }

        for (i in 0 until node.childCount) {
            val child = node.getChild(i)
            val result = findButtonWithText(child, textOptions)
            if (result != null) return result
        }

        return null
    }

    private fun extractScreenText(node: AccessibilityNodeInfo?): String {
        if (node == null) return ""

        val text = StringBuilder()
        extractTextRecursive(node, text)
        return text.toString()
    }

    private fun extractTextRecursive(node: AccessibilityNodeInfo, text: StringBuilder) {
        node.text?.let { nodeText ->
            if (nodeText.isNotBlank()) {
                text.append(nodeText).append(" ")
            }
        }

        for (i in 0 until node.childCount) {
            val child = node.getChild(i)
            extractTextRecursive(child, text)
        }
    }

    private fun extractTransactionId(screenText: String): String {
        val patterns = listOf(
            Regex("transaction id:?\\s*([a-z0-9]+)", RegexOption.IGNORE_CASE),
            Regex("ref(?:erence)?\\s*(?:no|id)?:?\\s*([a-z0-9]+)", RegexOption.IGNORE_CASE),
            Regex("txn\\s*id:?\\s*([a-z0-9]+)", RegexOption.IGNORE_CASE)
        )

        for (pattern in patterns) {
            val match = pattern.find(screenText)
            if (match != null) {
                return match.groupValues[1]
            }
        }

        return "UNKNOWN_REF"
    }

    private fun extractErrorReason(screenText: String): String {
        val text = screenText.lowercase()
        return when {
            text.contains("insufficient") -> "INSUFFICIENT_BALANCE"
            text.contains("invalid pin") -> "INVALID_PIN"
            text.contains("declined") -> "TRANSACTION_DECLINED"
            text.contains("timeout") -> "NETWORK_TIMEOUT"
            else -> "UNKNOWN_ERROR"
        }
    }

    private fun sendScreenUpdate(screenText: String, state: USSDState) {
        eventBridge.sendEvent(
            "USSD_DIALOG_UPDATE",
            mapOf(
                "text" to screenText,
                "state" to state.name
            )
        )
    }

    private fun isUSSDRelatedPackage(packageName: String?): Boolean {
        if (packageName == null) return false

        return packageName.contains("dialer") ||
            packageName.contains("phone") ||
            packageName.contains("telecom") ||
            packageName == "com.android.phone" ||
            packageName == "com.android.server.telecom"
    }

    fun setPaymentContext(vpa: String, amount: String, pin: String, bankId: String) {
        paymentContext = PaymentContext(vpa, amount, pin, bankId)
        currentState = USSDState.IDLE
        Log.d(TAG, "Payment context set for bank: $bankId")
    }

    fun resetSession() {
        paymentContext = null
        currentState = USSDState.IDLE
        Log.d(TAG, "USSD session reset")
    }

    override fun onInterrupt() {
        Log.w(TAG, "Accessibility service interrupted")
    }

    override fun onDestroy() {
        super.onDestroy()
        instance = null
        Log.d(TAG, "USSD Accessibility Service destroyed")
    }
}
