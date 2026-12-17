package com.kidusoft.minixampp

import android.app.*
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import java.io.File

class ServerService : Service() {

    private var phpProcess: Process? = null
    private var dbProcess: Process? = null

    companion object {
        const val ACTION_START_WEB = "START_WEB"
        const val ACTION_STOP_WEB = "STOP_WEB"
        const val ACTION_START_DB = "START_DB"
        const val ACTION_STOP_DB = "STOP_DB"
        const val CHANNEL_ID = "KiduSoftServerChannel"

        var isWebRunning = false
        var isDbRunning = false
        var logCallback: ((String) -> Unit)? = null
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        startForeground(1, createNotification("Kidu Soft Server Active"))
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val nativeLibDir = applicationInfo.nativeLibraryDir
        val htdocsDir = File(getExternalFilesDir(null), "htdocs")
        val mysqlDataDir = File(filesDir, "mysql_data")

        if (!htdocsDir.exists()) {
            htdocsDir.mkdirs()
            createDefaultIndexPhp(htdocsDir)
        }
        if (!mysqlDataDir.exists()) {
            mysqlDataDir.mkdirs()
        }

        when (intent?.action) {
            ACTION_START_WEB -> startWebServer(nativeLibDir, htdocsDir.absolutePath)
            ACTION_STOP_WEB -> stopWebServer()
            ACTION_START_DB -> startMysqlServer(nativeLibDir, mysqlDataDir.absolutePath)
            ACTION_STOP_DB -> stopMysqlServer()
        }
        return START_STICKY
    }

    private fun startWebServer(nativeLibDir: String, htdocsPath: String) {
        if (isWebRunning) return
        val phpBinary = "$nativeLibDir/libphp.so"
        if (!File(phpBinary).exists()) {
            log("[Error] libphp.so not found in $nativeLibDir")
            return
        }

        Thread {
            try {
                val pb = ProcessBuilder(
                    phpBinary, "-S", "0.0.0.0:8080", "-t", htdocsPath
                )
                pb.redirectErrorStream(true)
                phpProcess = pb.start()
                isWebRunning = true
                log("[Web] Started on http://127.0.0.1:8080")

                phpProcess?.inputStream?.bufferedReader()?.useLines { lines ->
                    lines.forEach { log("[PHP] $it") }
                }
            } catch (e: Exception) {
                log("[Web Error] ${e.message}")
            } finally {
                isWebRunning = false
                log("[Web] Stopped.")
            }
        }.start()
    }

    private fun stopWebServer() {
        phpProcess?.destroy()
        phpProcess = null
        isWebRunning = false
        log("[Web] Stopping...")
    }

    private fun startMysqlServer(nativeLibDir: String, dataDir: String) {
        if (isDbRunning) return
        val mysqldBinary = "$nativeLibDir/libmariadbd.so"
        if (!File(mysqldBinary).exists()) {
            log("[Error] libmariadbd.so not found in $nativeLibDir")
            return
        }

        Thread {
            try {
                val pb = ProcessBuilder(
                    mysqldBinary,
                    "--datadir=$dataDir",
                    "--port=3306",
                    "--bind-address=127.0.0.1",
                    "--skip-grant-tables"
                )
                pb.redirectErrorStream(true)
                dbProcess = pb.start()
                isDbRunning = true
                log("[MySQL] Started on 127.0.0.1:3306")

                dbProcess?.inputStream?.bufferedReader()?.useLines { lines ->
                    lines.forEach { log("[DB] $it") }
                }
            } catch (e: Exception) {
                log("[MySQL Error] ${e.message}")
            } finally {
                isDbRunning = false
                log("[MySQL] Stopped.")
            }
        }.start()
    }

    private fun stopMysqlServer() {
        dbProcess?.destroy()
        dbProcess = null
        isDbRunning = false
        log("[MySQL] Stopping...")
    }

    private fun createDefaultIndexPhp(htdocsDir: File) {
        val indexFile = File(htdocsDir, "index.php")
        val content = """
            <?php
            echo "<!DOCTYPE html><html><head><meta charset='UTF-8'><title>Kidu Soft - Local Server</title></head><body style='font-family:sans-serif;text-align:center;padding:40px;'>";
            echo "<h1>እንኳን ወደ Kidu Soft በሰላም መጡ!</h1>";
            echo "<p>PHP Version: " . phpversion() . "</p>";
            echo "<p>HTML, CSS, JS, Bootstrap, AJAX እና MySQL ፋይሎችህን እዚህ <code>htdocs</code> ፎልደር ውስጥ ማስቀመጥ ትችላለህ።</p>";
            echo "<hr><p><small>Contact: brukkidanemariam@gmail.com</small></p>";
            echo "</body></html>";
            ?>
        """.trimIndent()
        indexFile.writeText(content)
    }

    private fun log(msg: String) {
        logCallback?.invoke(msg)
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID, "Kidu Soft Server", NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun createNotification(text: String): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Kidu Soft")
            .setContentText(text)
            .setSmallIcon(R.mipmap.ic_launcher)
            .build()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        stopWebServer()
        stopMysqlServer()
        super.onDestroy()
    }
}
