package com.example.autosender

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class WhatsappAccessibilityService : AccessibilityService() {

    companion object {
        var isServiceArmed = false
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (!isServiceArmed) {
            return
        }

        if (event.packageName == "com.whatsapp") {
            val rootNode = rootInActiveWindow ?: return
            // Intenta encontrar el botón de enviar por su ID de recurso, que es el método más fiable
            val sendButtonNodes = rootNode.findAccessibilityNodeInfosByViewId("com.whatsapp:id/send")
            
            if (sendButtonNodes.isNotEmpty()) {
                for (node in sendButtonNodes) {
                    if (node.isClickable) {
                        node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                        isServiceArmed = false // Desactivar el servicio después de hacer clic
                        break
                    }
                }
            }
            rootNode.recycle()
        }
    }

    override fun onInterrupt() {
        isServiceArmed = false
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        // La configuración se realiza a través de XML
    }
}
