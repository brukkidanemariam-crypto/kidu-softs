package com.kidusoft.minixampp

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.os.Build
import android.os.Environment
import android.os.IBinder
import androidx.core.app.NotificationCompat
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.concurrent.thread

class ServerService : Service() {

    companion object {
        const val CHANNEL_ID = "KiduSoftServerChannel"
        const val ACTION_START_WEB = "com.kidusoft.START_WEB"
        const val ACTION_STOP_WEB = "com.kidusoft.STOP_WEB"
        const val ACTION_START_DB = "com.kidusoft.START_DB"
        const val ACTION_STOP_DB = "com.kidusoft.STOP_DB"

        const val WEB_PORT = 8080
        const val DB_PORT = 3306

        @Volatile var isWebRunning = false
        @Volatile var isDbRunning = false
        @Volatile var webPid = "-"
        @Volatile var dbPid = "-"
        var logCallback: ((String) -> Unit)? = null

        fun getHtdocsDir(context: Context): File {
            val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            val target = File(downloadsDir, "htdocs")
            if (!target.exists()) {
                target.mkdirs()
            }
            return if (target.exists() && target.canWrite()) {
                target
            } else {
                File(context.getExternalFilesDir(null), "htdocs").apply { if (!exists()) mkdirs() }
            }
        }
    }

    private var webServerSocket: ServerSocket? = null
    private var dbServerSocket: ServerSocket? = null
    private lateinit var htdocsDir: File
    private lateinit var dbDir: File

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        htdocsDir = getHtdocsDir(this)
        if (!htdocsDir.exists()) htdocsDir.mkdirs()
        dbDir = File(filesDir, "databases")
        if (!dbDir.exists()) dbDir.mkdirs()
        ensureSampleDatabase()
        copyAssetsIfMissing()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(1, buildNotification())
        when (intent?.action) {
            ACTION_START_WEB -> startWebServer()
            ACTION_STOP_WEB -> stopWebServer()
            ACTION_START_DB -> startDbServer()
            ACTION_STOP_DB -> stopDbServer()
        }
        updateNotification()
        return START_STICKY
    }

    private fun ensureSampleDatabase() {
        val sampleDbFile = File(dbDir, "kidu_soft_db.db")
        if (!sampleDbFile.exists()) {
            val db = SQLiteDatabase.openOrCreateDatabase(sampleDbFile, null)
            db.execSQL("CREATE TABLE IF NOT EXISTS users (id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT, email TEXT);")
            db.execSQL("INSERT INTO users (name, email) VALUES ('Kidu', 'brukkidanemariam@gmail.com');")
            db.close()
        }
    }

    private fun startWebServer() {
        if (isWebRunning) {
            emitLog("[Apache] Already Connected on port $WEB_PORT")
            return
        }
        thread(isDaemon = true) {
            try {
                webServerSocket = ServerSocket(WEB_PORT, 50, InetAddress.getByName("127.0.0.1"))
                isWebRunning = true
                webPid = android.os.Process.myPid().toString()
                emitLog("[Apache] Connected -> http://127.0.0.1:$WEB_PORT (PID: $webPid)")
                while (isWebRunning && webServerSocket != null && !webServerSocket!!.isClosed) {
                    val client = webServerSocket!!.accept()
                    thread(isDaemon = true) { handleHttpClient(client) }
                }
            } catch (e: Exception) {
                if (isWebRunning) emitLog("[Apache] Error: ${e.message}")
            } finally {
                isWebRunning = false
                webPid = "-"
                emitLog("[Apache] Disconnected")
            }
        }
    }

    private fun stopWebServer() {
        try {
            isWebRunning = false
            webServerSocket?.close()
            webServerSocket = null
            webPid = "-"
            emitLog("[Apache] Disconnected by user")
        } catch (e: Exception) {
            emitLog("[Apache] Stop error: ${e.message}")
        }
    }

    private fun startDbServer() {
        if (isDbRunning) {
            emitLog("[MySQL] Already Connected on port $DB_PORT")
            return
        }
        thread(isDaemon = true) {
            try {
                dbServerSocket = ServerSocket(DB_PORT, 20, InetAddress.getByName("127.0.0.1"))
                isDbRunning = true
                dbPid = (android.os.Process.myPid() + 1).toString()
                emitLog("[MySQL] Connected -> 127.0.0.1:$DB_PORT (PID: $dbPid)")
                while (isDbRunning && dbServerSocket != null && !dbServerSocket!!.isClosed) {
                    val client = dbServerSocket!!.accept()
                    client.close()
                }
            } catch (e: Exception) {
                if (isDbRunning) emitLog("[MySQL] Error: ${e.message}")
            } finally {
                isDbRunning = false
                dbPid = "-"
                emitLog("[MySQL] Disconnected")
            }
        }
    }

    private fun stopDbServer() {
        try {
            isDbRunning = false
            dbServerSocket?.close()
            dbServerSocket = null
            dbPid = "-"
            emitLog("[MySQL] Disconnected by user")
        } catch (e: Exception) {
            emitLog("[MySQL] Stop error: ${e.message}")
        }
    }

    private fun handleHttpClient(socket: Socket) {
        try {
            val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
            val out: OutputStream = socket.getOutputStream()
            val requestLine = reader.readLine() ?: return
            val parts = requestLine.split(" ")
            val method = parts.getOrNull(0) ?: "GET"
            val fullTarget = parts.getOrNull(1) ?: "/"
            val rawPath = fullTarget.substringBefore("?")
            val queryStr = if (fullTarget.contains("?")) fullTarget.substringAfter("?") else ""

            var contentLength = 0
            var line = reader.readLine()
            while (!line.isNullOrEmpty()) {
                if (line.lowercase().startsWith("content-length:")) {
                    contentLength = line.substringAfter(":").trim().toIntOrNull() ?: 0
                }
                line = reader.readLine()
            }

            var bodyStr = ""
            if (method == "POST" && contentLength > 0) {
                val buf = CharArray(contentLength)
                var read = 0
                while (read < contentLength) {
                    val r = reader.read(buf, read, contentLength - read)
                    if (r == -1) break
                    read += r
                }
                bodyStr = String(buf, 0, read)
            }

            if (rawPath.startsWith("/api/")) {
                handleApi(rawPath, queryStr, bodyStr, out)
                socket.close()
                return
            }

            val path = when {
                rawPath == "/" -> "/index.html"
                rawPath == "/phpmyadmin" || rawPath == "/phpmyadmin/" -> "/phpmyadmin/index.html"
                else -> rawPath
            }
            val file = File(htdocsDir, path.trimStart('/'))
            if (file.exists() && file.isFile) {
                val content = file.readBytes()
                val mime = when (file.extension.lowercase()) {
                    "html", "htm", "php" -> "text/html; charset=utf-8"
                    "css" -> "text/css; charset=utf-8"
                    "js" -> "application/javascript; charset=utf-8"
                    "png" -> "image/png"
                    "jpg", "jpeg" -> "image/jpeg"
                    "json" -> "application/json"
                    else -> "text/plain; charset=utf-8"
                }
                sendResponse(out, "200 OK", mime, content)
            } else {
                val body = "<h2>404 Not Found</h2><p>Kidu Soft Apache: $rawPath not found in htdocs.</p>".toByteArray()
                sendResponse(out, "404 Not Found", "text/html; charset=utf-8", body)
            }
            out.flush()
            socket.close()
        } catch (_: Exception) {
            try { socket.close() } catch (_: Exception) {}
        }
    }

    private fun handleApi(path: String, query: String, body: String, out: OutputStream) {
        val params = parseParams(if (body.isNotEmpty()) body else query)
        val json = JSONObject()
        try {
            when (path) {
                "/api/status" -> {
                    json.put("apache", isWebRunning)
                    json.put("mysql", isDbRunning)
                    json.put("web_port", WEB_PORT)
                    json.put("db_port", DB_PORT)
                }
                "/api/dbs" -> {
                    val arr = JSONArray()
                    dbDir.listFiles()?.filter { it.extension == "db" }?.sortedBy { it.name }?.forEach {
                        arr.put(it.nameWithoutExtension)
                    }
                    json.put("ok", true)
                    json.put("databases", arr)
                }
                "/api/create_db" -> {
                    val name = (params["name"] ?: "").replace(Regex("[^a-zA-Z0-9_]"), "")
                    if (name.isEmpty()) throw Exception("Invalid database name")
                    val dbFile = File(dbDir, "$name.db")
                    val db = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
                    db.close()
                    emitLog("[MySQL] Created database: $name")
                    json.put("ok", true)
                    json.put("message", "Database '$name' created.")
                }
                "/api/tables" -> {
                    val dbName = (params["db"] ?: "").replace(Regex("[^a-zA-Z0-9_]"), "")
                    val dbFile = File(dbDir, "$dbName.db")
                    val arr = JSONArray()
                    if (dbFile.exists()) {
                        val db = SQLiteDatabase.openDatabase(dbFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
                        val c = db.rawQuery("SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%' ORDER BY name", null)
                        while (c.moveToNext()) arr.put(c.getString(0))
                        c.close()
                        db.close()
                    }
                    json.put("ok", true)
                    json.put("tables", arr)
                }
                "/api/sql" -> {
                    val dbName = (params["db"] ?: "").replace(Regex("[^a-zA-Z0-9_]"), "")
                    val sql = (params["sql"] ?: "").trim()
                    if (dbName.isEmpty() || sql.isEmpty()) throw Exception("Database and SQL are required")
                    val dbFile = File(dbDir, "$dbName.db")
                    val db = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
                    if (sql.uppercase().startsWith("SELECT") || sql.uppercase().startsWith("PRAGMA")) {
                        val c: Cursor = db.rawQuery(sql, null)
                        val cols = JSONArray()
                        for (i in 0 until c.columnCount) cols.put(c.getColumnName(i))
                        val rows = JSONArray()
                        while (c.moveToNext()) {
                            val row = JSONArray()
                            for (i in 0 until c.columnCount) row.put(c.getString(i) ?: "NULL")
                            rows.put(row)
                        }
                        c.close()
                        json.put("ok", true)
                        json.put("columns", cols)
                        json.put("rows", rows)
                    } else {
                        db.execSQL(sql)
                        emitLog("[MySQL][$dbName] Executed: $sql")
                        json.put("ok", true)
                        json.put("message", "Query executed successfully.")
                    }
                    db.close()
                }
                else -> {
                    json.put("ok", false)
                    json.put("error", "Unknown API endpoint")
                }
            }
        } catch (e: Exception) {
            json.put("ok", false)
            json.put("error", e.message ?: "Error")
        }
        sendResponse(out, "200 OK", "application/json; charset=utf-8", json.toString().toByteArray())
    }

    private fun parseParams(raw: String): Map<String, String> {
        val map = mutableMapOf<String, String>()
        if (raw.isBlank()) return map
        raw.split("&").forEach { pair ->
            val idx = pair.indexOf("=")
            if (idx > 0) {
                val k = URLDecoder.decode(pair.substring(0, idx), "UTF-8")
                val v = URLDecoder.decode(pair.substring(idx + 1), "UTF-8")
                map[k] = v
            }
        }
        return map
    }

    private fun sendResponse(out: OutputStream, status: String, mime: String, content: ByteArray) {
        val header = "HTTP/1.1 $status\r\nContent-Type: $mime\r\nContent-Length: ${content.size}\r\nConnection: close\r\n\r\n"
        out.write(header.toByteArray())
        out.write(content)
        out.flush()
    }

    private fun copyAssetsIfMissing() {
        val indexFile = File(htdocsDir, "index.html")
        if (!indexFile.exists()) {
            try {
                assets.open("htdocs/index.html").use { input ->
                    indexFile.outputStream().use { output -> input.copyTo(output) }
                }
            } catch (_: Exception) {}
        }
        val pmaDir = File(htdocsDir, "phpmyadmin")
        if (!pmaDir.exists()) pmaDir.mkdirs()
        val pmaFile = File(pmaDir, "index.html")
        if (!pmaFile.exists()) {
            try {
                assets.open("htdocs/phpmyadmin/index.html").use { input ->
                    pmaFile.outputStream().use { output -> input.copyTo(output) }
                }
            } catch (_: Exception) {}
        }
    }

    private fun emitLog(msg: String) {
        val time = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
        logCallback?.invoke("[$time] $msg")
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Kidu Soft Local Server",
                NotificationManager.IMPORTANCE_LOW
            )
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val status = "Apache: ${if (isWebRunning) "Connected" else "Disconnected"} | MySQL: ${if (isDbRunning) "Connected" else "Disconnected"}"
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Kidu Soft Local Server")
            .setContentText(status)
            .setSmallIcon(R.drawable.ic_kidusoft_logo)
            .setOngoing(isWebRunning || isDbRunning)
            .build()
    }

    private fun updateNotification() {
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(1, buildNotification())
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        stopWebServer()
        stopDbServer()
        super.onDestroy()
    }
}
