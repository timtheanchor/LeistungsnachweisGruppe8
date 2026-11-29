package de.hhn.umgebungsscanner.data

import android.content.Context
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * Protokolliert jede Interaktion mit einer Permission in die Datei permissions.log
 * im internen Speicher der App. Format und Ereignisse: siehe README, Abschnitt "Permission-Protokoll".
 */
class PermissionLogger(context: Context) {

    private val appContext = context.applicationContext

    fun log(permission: String, event: String) {
        val formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
        val time = LocalDateTime.now().format(formatter)
        val name = permission.replace("android.permission.", "")
        File(appContext.filesDir, "permissions.log").appendText("$time | $name | $event\n")
    }
}
