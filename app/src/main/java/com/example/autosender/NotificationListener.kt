package com.example.autosender

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Base64
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException

class NotificationListener : NotificationListenerService() {

    companion object {
        const val ACTION_LOG = "com.example.autosender.LOG_NOTIFICATION"
        const val EXTRA_LOG = "extra_log"
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName != "com.whatsapp" && sbn.packageName != "com.whatsapp.w4b") return

        val notification = sbn.notification
        val extras = notification.extras
        val title = extras.getString(Notification.EXTRA_TITLE)
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()

        if (title == null || text == null) return

        // Ignorar notificaciones de grupos o de "WhatsApp Web"
        if (extras.getString("android.subText") != null || title.contains("WhatsApp Web") || title.contains("mensajes")) return

        var senderNumber = extractSenderNumber(sbn)

        if (senderNumber == null) {
            logToApp("No se pudo determinar un número de teléfono válido para el remitente: '$title'")
            return
        }

        logToApp("Notificación recibida de '$title' ($senderNumber): '$text'")

        val rules = loadRules()
        if (rules.isEmpty()) {
            logToApp("No hay reglas configuradas.")
            return
        }

        rules.forEach { rule ->
            if (text.contains(rule.keyword, ignoreCase = true)) {
                logToApp("¡Palabra clave '${rule.keyword}' detectada! Ejecutando regla...")
                executeRule(rule, senderNumber)
                return // Salir después de encontrar la primera regla que coincida
            }
        }
    }

    private fun extractSenderNumber(sbn: StatusBarNotification): String? {
        val extras = sbn.notification.extras
        val person = extras.get("android.messaging.person") as? android.app.Person
        // El ID de usuario en WhatsApp (JID) suele ser de la forma "numero@s.whatsapp.net"
        // y se encuentra en la 'key' del objeto Person.
        val jid = person?.key
        return jid?.substringBefore('@')
    }

    private fun logToApp(message: String) {
        val intent = Intent(ACTION_LOG)
        intent.putExtra(EXTRA_LOG, message)
        LocalBroadcastManager.getInstance(this).sendBroadcast(intent)
    }

    private fun sendPairingCodeToApp(code: String) {
        val intent = Intent(ACTION_LOG)
        intent.putExtra(EXTRA_LOG, "CÓDIGO DE EMPAREJAMIENTO: $code")
        LocalBroadcastManager.getInstance(this).sendBroadcast(intent)
    }

    private fun loadRules(): List<NotificationRule> {
        val prefs = getSharedPreferences("NotificationRules", MODE_PRIVATE)
        val gson = Gson()
        val rulesJson = prefs.getString("rules", "[]")
        val type = object : TypeToken<List<NotificationRule>>() {}.type
        return gson.fromJson(rulesJson, type)
    }

    private fun executeRule(rule: NotificationRule, targetNumber: String) {
        logToApp("Ejecutando envío a '$targetNumber' via ${rule.sendMethod}")
        if (rule.sendMethod == "background") {
            sendInBackground(rule, targetNumber)
        } else {
            sendInForeground(rule, targetNumber)
        }
    }

    private fun sendInBackground(rule: NotificationRule, targetNumber: String) {
        val fileUri = Uri.parse(rule.fileUriString)
        val inputStream = contentResolver.openInputStream(fileUri)
        val fileBytes = inputStream?.readBytes()
        inputStream?.close()

        if (fileBytes == null) return

        val fileBase64 = Base64.encodeToString(fileBytes, Base64.NO_WRAP)

        val json = JSONObject()
        json.put("phoneNumber", targetNumber)
        json.put("fileBase64", fileBase64)
        json.put("fileName", "file_from_rule") // Se podría mejorar para obtener el nombre real

        val body = json.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
        val request = Request.Builder().url("http://127.0.0.1:8080/send").post(body).build()

        OkHttpClient().newCall(request).enqueue(object : okhttp3.Callback {
            override fun onFailure(call: okhttp3.Call, e: IOException) { /* Error */ }
            override fun onResponse(call: okhttp3.Call, response: okhttp3.Response) { /* Éxito */ }
        })
    }

    private fun sendInForeground(rule: NotificationRule, targetNumber: String) {
        WhatsappAccessibilityService.isServiceArmed = true
        val fileUri = Uri.parse(rule.fileUriString)

        val sendIntent = Intent().apply {
            action = Intent.ACTION_VIEW
            data = Uri.parse("https://wa.me/$targetNumber")
            putExtra(Intent.EXTRA_STREAM, fileUri)
            type = contentResolver.getType(fileUri)
            setPackage(rule.whatsappPackage)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

        try {
            startActivity(sendIntent)
        } catch (e: Exception) {
            WhatsappAccessibilityService.isServiceArmed = false
        }
    }
}