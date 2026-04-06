package com.example.autosender

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import android.text.Editable
import android.text.TextWatcher
import android.util.Base64
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.example.autosender.databinding.ActivityMainBinding
import com.google.zxing.BarcodeFormat
import com.journeyapps.barcodescanner.BarcodeEncoder
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import android.app.AlertDialog
import android.widget.EditText
import java.util.concurrent.TimeUnit
import android.provider.Settings
import android.text.TextUtils
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import android.content.BroadcastReceiver
import android.content.Context
import android.content.IntentFilter
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import android.content.ComponentName
import android.content.pm.PackageManager
import androidx.recyclerview.widget.LinearLayoutManager
import java.io.IOException
import android.widget.Button
import android.widget.TextView
import android.widget.RadioGroup
import android.widget.RadioButton

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private var selectedFileUri: Uri? = null
    private val client = OkHttpClient()
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var qrCheckRunnable: Runnable

    private var ruleDialogSelectedFileText: TextView? = null
    private var ruleDialogFileUri: Uri? = null

    private val ruleFilePickerLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        uri?.let {
            ruleDialogFileUri = it
            ruleDialogSelectedFileText?.text = getFileName(it)
        }
    }

    private val filePickerLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        uri?.let {
            selectedFileUri = it
            binding.textViewSelectedFile.text = getFileName(it)
            updateSendButtonState()
        }
    }

    private val logReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val logMessage = intent.getStringExtra(NotificationListener.EXTRA_LOG)
            if (logMessage != null) {
                logToBackendStatus("[NotifListener] $logMessage")
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupListeners()
        updateSendButtonState()
        setupQrCodeChecker()
        copyAssetsToLocalStorage()
        logToBackendStatus("Listo para iniciar.")
        loadAndDisplayRules()

        LocalBroadcastManager.getInstance(this).registerReceiver(logReceiver, IntentFilter(NotificationListener.ACTION_LOG))
    }

    override fun onDestroy() {
        super.onDestroy()
        LocalBroadcastManager.getInstance(this).unregisterReceiver(logReceiver)
    }

    override fun onResume() {
        super.onResume()
        handler.post(qrCheckRunnable)
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(qrCheckRunnable)
    }

    private fun copyAssetsToLocalStorage() {
        val assetManager = assets
        val files = arrayOf("index.js", "package.json")
        val outputDir = File(filesDir, "backend")
        if (!outputDir.exists()) {
            outputDir.mkdirs()
        }

        files.forEach { fileName ->
            try {
                assetManager.open(fileName).use { input ->
                    val outputFile = File(outputDir, fileName)
                    outputFile.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }
            } catch (e: IOException) {
                e.printStackTrace()
                Toast.makeText(this, "Error al copiar assets", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun setupListeners() {
        binding.buttonStartBackend.setOnClickListener {
            startBackend()
        }

        binding.buttonSelectFile.setOnClickListener {
            openFilePicker()
        }

        binding.buttonConfigureAutomation.setOnClickListener {
            showAutomationCenterDialog()
        }

        binding.buttonRestartListener.setOnClickListener {
            toggleNotificationListenerService()
            Toast.makeText(this, "Intentando reiniciar el servicio de notificaciones...", Toast.LENGTH_SHORT).show()
        }

        binding.buttonAddNotificationRule.setOnClickListener {
            showAddNotificationRuleDialog()
        }

        binding.buttonSend.setOnClickListener {
            if (binding.radioBackground.isChecked) {
                sendViaBackend()
            } else {
                sendFileInForeground()
            }
        }

        binding.editTextPhoneNumber.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                updateSendButtonState()
            }
            override fun afterTextChanged(s: Editable?) {}
        })
    }

    private fun sendFileInForeground() {
        if (!isAccessibilityServiceEnabled()) {
            Toast.makeText(this, "El servicio de accesibilidad no está activado. Por favor, actívalo primero.", Toast.LENGTH_LONG).show()
            return
        }

        val phoneNumber = binding.editTextPhoneNumber.text.toString()
        val fileUri = selectedFileUri

        if (phoneNumber.isBlank() || fileUri == null) {
            Toast.makeText(this, "Número y archivo son requeridos", Toast.LENGTH_SHORT).show()
            return
        }

        // Armar el servicio para que actúe
        WhatsappAccessibilityService.isServiceArmed = true

        val whatsappPackage = if (binding.radioWhatsappNormal.isChecked) "com.whatsapp" else "com.whatsapp.w4b"

        val sendIntent = Intent().apply {
            action = Intent.ACTION_VIEW
            data = Uri.parse("https://wa.me/$phoneNumber")
            putExtra(Intent.EXTRA_STREAM, fileUri)
            type = contentResolver.getType(fileUri)
            setPackage(whatsappPackage)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

        try {
            startActivity(sendIntent)
        } catch (e: Exception) {
            WhatsappAccessibilityService.isServiceArmed = false // Desarmar si falla
            Toast.makeText(this, "WhatsApp no está instalado o ocurrió un error", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showAddNotificationRuleDialog(ruleToEdit: NotificationRule? = null) {
        val dialogView = layoutInflater.inflate(R.layout.dialog_add_notification_rule, null)
        val editTextKeyword = dialogView.findViewById<EditText>(R.id.edit_text_rule_keyword)
        val buttonSelectFile = dialogView.findViewById<Button>(R.id.button_rule_select_file)
        ruleDialogSelectedFileText = dialogView.findViewById<TextView>(R.id.text_view_rule_selected_file)
        val radioForeground = dialogView.findViewById<RadioButton>(R.id.radio_rule_foreground)
        val radioBackground = dialogView.findViewById<RadioButton>(R.id.radio_rule_background)

        // Si estamos editando, rellenar los campos
        ruleToEdit?.let {
            editTextKeyword.setText(it.keyword)
            ruleDialogFileUri = Uri.parse(it.fileUriString)
            ruleDialogSelectedFileText?.text = getFileName(ruleDialogFileUri!!)
            if (it.sendMethod == "foreground") {
                radioForeground.isChecked = true
            } else {
                radioBackground.isChecked = true
            }
        }

        buttonSelectFile.setOnClickListener {
            ruleFilePickerLauncher.launch("*/*")
        }

        AlertDialog.Builder(this)
            .setTitle(if (ruleToEdit == null) "Añadir Regla" else "Editar Regla")
            .setView(dialogView)
            .setPositiveButton("Guardar") { _, _ ->
                val keyword = editTextKeyword.text.toString()
                val sendMethod = if (radioForeground.isChecked) "foreground" else "background"
                val whatsappPackage = if (dialogView.findViewById<RadioButton>(R.id.radio_rule_whatsapp_normal).isChecked) "com.whatsapp" else "com.whatsapp.w4b"

                if (keyword.isNotBlank() && ruleDialogFileUri != null) {
                    val newRule = NotificationRule(keyword, ruleDialogFileUri.toString(), sendMethod, whatsappPackage)
                    if (ruleToEdit != null) {
                        deleteRule(ruleToEdit) // Borrar la antigua
                    }
                    saveRule(newRule) // Guardar la nueva/actualizada
                    loadAndDisplayRules()
                } else {
                    Toast.makeText(this, "Palabra clave y archivo son requeridos", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun saveRule(rule: NotificationRule) {
        val rules = loadRules().toMutableList()
        rules.add(rule)
        val prefs = getSharedPreferences("NotificationRules", MODE_PRIVATE)
        val gson = Gson()
        prefs.edit().putString("rules", gson.toJson(rules)).apply()
    }

    private fun deleteRule(ruleToDelete: NotificationRule) {
        val rules = loadRules().toMutableList()
        rules.remove(ruleToDelete)
        val prefs = getSharedPreferences("NotificationRules", MODE_PRIVATE)
        val gson = Gson()
        prefs.edit().putString("rules", gson.toJson(rules)).apply()
        loadAndDisplayRules()
    }

    private fun loadRules(): List<NotificationRule> {
        val prefs = getSharedPreferences("NotificationRules", MODE_PRIVATE)
        val gson = Gson()
        val rulesJson = prefs.getString("rules", "[]")
        val type = object : TypeToken<List<NotificationRule>>() {}.type
        return gson.fromJson(rulesJson, type)
    }

    private fun loadAndDisplayRules() {
        val rules = loadRules()
        binding.recyclerViewNotificationRules.layoutManager = LinearLayoutManager(this)
        binding.recyclerViewNotificationRules.adapter = RuleAdapter(rules.toMutableList(),
            onEdit = { rule -> showAddNotificationRuleDialog(rule) },
            onDelete = { rule -> deleteRule(rule) }
        )
    }

    private fun showAutomationCenterDialog() {
        val dialogView = layoutInflater.inflate(R.layout.dialog_automation_center, null)
        val dialog = AlertDialog.Builder(this)
            .setView(dialogView)
            .create()

        dialogView.findViewById<Button>(R.id.button_dialog_autoresponder).setOnClickListener {
            val intent = packageManager.getLaunchIntentForPackage("tkstudio.autoresponderforwa")
            if (intent != null) {
                startActivity(intent)
            } else {
                Toast.makeText(this, "AutoResponder WA no está instalado", Toast.LENGTH_SHORT).show()
            }
            dialog.dismiss()
        }

        dialogView.findViewById<Button>(R.id.button_dialog_tasker).setOnClickListener {
            val intent = packageManager.getLaunchIntentForPackage("net.dinglisch.android.taskerm")
            if (intent != null) {
                startActivity(intent)
            } else {
                Toast.makeText(this, "Tasker no está instalado", Toast.LENGTH_SHORT).show()
            }
            dialog.dismiss()
        }

        dialogView.findViewById<Button>(R.id.button_dialog_accessibility).setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            Toast.makeText(this, "Busca y activa el servicio 'Servicio de Auto Envío (AutoSender)'", Toast.LENGTH_LONG).show()
            dialog.dismiss()
        }

        dialogView.findViewById<Button>(R.id.button_dialog_notifications).setOnClickListener {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            Toast.makeText(this, "Busca y activa el permiso para 'AutoSender'", Toast.LENGTH_LONG).show()
            dialog.dismiss()
        }

        dialog.show()
    }

    private fun toggleNotificationListenerService() {
        val pm = packageManager
        pm.setComponentEnabledSetting(
            ComponentName(this, NotificationListener::class.java),
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP
        )
        pm.setComponentEnabledSetting(
            ComponentName(this, NotificationListener::class.java),
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP
        )
    }

    private fun isAccessibilityServiceEnabled(): Boolean {
        val service = "${packageName}/${WhatsappAccessibilityService::class.java.canonicalName}"
        val enabledServices = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
        return enabledServices?.contains(service) == true
    }

    private fun openFilePicker() {
        filePickerLauncher.launch("*/*")
    }

    private fun getFileName(uri: Uri): String {
        var fileName: String? = null
        contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (nameIndex != -1) {
                    fileName = cursor.getString(nameIndex)
                }
            }
        }
        return fileName ?: uri.lastPathSegment ?: "Archivo desconocido"
    }

    private fun startBackend() {
        binding.textViewBackendLog.text = ""
        logToBackendStatus("Iniciando instalación del backend...")

        val internalBackendPath = File(filesDir, "backend").absolutePath
        val termuxBackendPath = "/data/data/com.termux/files/home/autosender_backend"

        logToBackendStatus("- Instalando dependencias (nodejs)...")
        logToBackendStatus("- Creando directorios...")
        logToBackendStatus("- Copiando archivos del backend...")
        logToBackendStatus("- Instalando dependencias de npm...")
        logToBackendStatus("- Iniciando servidor backend...")

        val command = ""
            .plus("echo '[AutoSender] Instalando Git y Node.js...' && ")
            .plus("pkg install git nodejs-lts -y && ")
            .plus("echo '[AutoSender] Clonando repositorio del backend...' && ")
            .plus("git clone https://github.com/programadorxz1crm-byte/botwhatsappmoisesromero.git $termuxBackendPath && ")
            .plus("cd $termuxBackendPath && ")
            .plus("echo '[AutoSender] Instalando dependencias de npm...' && ")
            .plus("npm install && ")
            .plus("echo '[AutoSender] ¡Instalación completa! Iniciando backend...' && ")
            .plus("node index.js")

        runTermuxCommand(command)
        logToBackendStatus("Comando de inicio enviado a Termux.")
    }

    private fun runTermuxCommand(command: String) {
        val intent = Intent().apply {
            setClassName("com.termux.api", "com.termux.api.apis.RunCommandAPI\$RunCommandService")
            action = "com.termux.api.apis.RunCommandAPI.ACTION_RUN_COMMAND"
            putExtra("com.termux.api.apis.RunCommandAPI.EXTRA_COMMAND_PATH", "/data/data/com.termux/files/usr/bin/bash")
            putExtra("com.termux.api.apis.RunCommandAPI.EXTRA_COMMAND_ARGS", arrayOf("-c", command))
            putExtra("com.termux.api.apis.RunCommandAPI.EXTRA_EXECUTION_COMMAND_ID", "my-command-id")
        }
        startService(intent)
    }

    private fun setupQrCodeChecker() {
        qrCheckRunnable = Runnable {
            checkForQrCode()
            handler.postDelayed(qrCheckRunnable, 5000)
        }
    }

    private fun logToBackendStatus(message: String) {
        binding.textViewBackendLog.append("$message\n")
    }

    private fun checkForQrCode() {
        val request = Request.Builder().url("http://127.0.0.1:8080/qr").build()
        client.newCall(request).enqueue(object : okhttp3.Callback {
            override fun onFailure(call: okhttp3.Call, e: IOException) {
                // No hacer nada si falla, el checkBackendStatus se encargará
            }

            override fun onResponse(call: okhttp3.Call, response: okhttp3.Response) {
                if (response.isSuccessful) {
                    val responseBody = response.body?.string()
                    val qr = responseBody?.let { JSONObject(it).optString("qr", null) }
                    runOnUiThread {
                        if (qr != null) {
                            try {
                                val barcodeEncoder = BarcodeEncoder()
                                val bitmap = barcodeEncoder.encodeBitmap(qr, BarcodeFormat.QR_CODE, 400, 400)
                                binding.imageViewQr.setImageBitmap(bitmap)
                                binding.imageViewQr.visibility = View.VISIBLE
                                logToBackendStatus("Escanea el código QR para conectar.")
                            } catch (e: Exception) {
                                e.printStackTrace()
                            }
                        } else {
                            binding.imageViewQr.visibility = View.GONE
                            checkBackendStatus()
                        }
                    }
                } else {
                    logToBackendStatus("Esperando conexión del backend...")
                }
            }
        })
    }

    private fun checkBackendStatus() {
        val request = Request.Builder().url("http://127.0.0.1:8080/status").build()
        client.newCall(request).enqueue(object : okhttp3.Callback {
            override fun onFailure(call: okhttp3.Call, e: IOException) {
                runOnUiThread {
                    logToBackendStatus("Esperando conexión del backend (desconectado)...")
                }
            }

            override fun onResponse(call: okhttp3.Call, response: okhttp3.Response) {
                runOnUiThread {
                    if (response.isSuccessful) {
                        logToBackendStatus("¡Éxito! Backend desplegado y en línea.")
                    } else {
                        logToBackendStatus("Backend respondió con un error.")
                    }
                }
            }
        })
    }

    private fun updateSendButtonState() {
        val phoneNumber = binding.editTextPhoneNumber.text.toString()
        binding.buttonSend.isEnabled = phoneNumber.isNotBlank() && selectedFileUri != null
    }

    private fun sendViaBackend() {
        val phoneNumber = binding.editTextPhoneNumber.text.toString()
        val fileUri = selectedFileUri ?: return

        val inputStream = contentResolver.openInputStream(fileUri)
        val fileBytes = inputStream?.readBytes()
        inputStream?.close()

        if (fileBytes == null) {
            Toast.makeText(this, "No se pudo leer el archivo", Toast.LENGTH_SHORT).show()
            return
        }

        val fileBase64 = Base64.encodeToString(fileBytes, Base64.NO_WRAP)

        val json = JSONObject()
        json.put("phoneNumber", phoneNumber)
        json.put("fileBase64", fileBase64)
        json.put("fileName", getFileName(fileUri))

        val body = json.toString().toRequestBody("application/json; charset=utf-8".toMediaType())

        val request = Request.Builder()
            .url("http://127.0.0.1:8080/send")
            .post(body)
            .build()

        client.newCall(request).enqueue(object : okhttp3.Callback {
            override fun onFailure(call: okhttp3.Call, e: IOException) {
                runOnUiThread {
                    Toast.makeText(applicationContext, "Error al enviar comando al backend", Toast.LENGTH_SHORT).show()
                }
            }

            override fun onResponse(call: okhttp3.Call, response: okhttp3.Response) {
                runOnUiThread {
                    if (response.isSuccessful) {
                        Toast.makeText(applicationContext, "Comando de envío aceptado por el backend", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(applicationContext, "El backend respondió con un error", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        })
    }
}
