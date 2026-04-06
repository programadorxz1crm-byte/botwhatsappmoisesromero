package com.example.autosender

data class NotificationRule(
    val keyword: String,
    val fileUriString: String,
    val sendMethod: String, // "foreground" or "background"
    val whatsappPackage: String // "com.whatsapp" or "com.whatsapp.w4b"
)
