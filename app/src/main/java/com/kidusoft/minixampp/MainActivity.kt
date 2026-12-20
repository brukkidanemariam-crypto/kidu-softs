package com.kidusoft.minixampp

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import java.io.File

class MainActivity : AppCompatActivity() {

    private lateinit var tvOverallStatus: TextView
    private lateinit var tvApacheBadge: TextView
    private lateinit var tvMysqlBadge: TextView
    private lateinit var tvWebStatus: TextView
    private lateinit var tvDbStatus: TextView
    private lateinit var tvWebMeta: TextView
    private lateinit var tvDbMeta: TextView
    private lateinit var tvLogs: TextView
    private lateinit var btnToggleWeb: Button
    private lateinit var btnToggleDb: Button

    private val handler = Handler(Looper.getMainLooper())
    private val refreshRunnable = object : Runnable {
        override fun run() {
            updateStatusUI()
            handler.postDelayed(this, 800)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvOverallStatus = findViewById(R.id.tvOverallStatus)
        tvApacheBadge = findViewById(R.id.tvApacheBadge)
        tvMysqlBadge = findViewById(R.id.tvMysqlBadge)
        tvWebStatus = findViewById(R.id.tvWebStatus)
        tvDbStatus = findViewById(R.id.tvDbStatus)
        tvWebMeta = findViewById(R.id.tvWebMeta)
        tvDbMeta = findViewById(R.id.tvDbMeta)
        tvLogs = findViewById(R.id.tvLogs)
        btnToggleWeb = findViewById(R.id.btnToggleWeb)
        btnToggleDb = findViewById(R.id.btnToggleDb)

        requestStoragePermissionIfNeeded()
        val htdocsDir = ServerService.getHtdocsDir(this)
        ensureHtdocsAssets(htdocsDir)
        findViewById<TextView>(R.id.tvHtdocsPath).text = "htdocs: ${htdocsDir.absolutePath}"

        ServerService.logCallback = { msg ->
            runOnUiThread {
                tvLogs.append("$msg\n")
                updateStatusUI()
            }
        }

        btnToggleWeb.setOnClickListener {
            val action = if (ServerService.isWebRunning) ServerService.ACTION_STOP_WEB else ServerService.ACTION_START_WEB
            sendServiceCommand(action)
        }

        btnToggleDb.setOnClickListener {
            val action = if (ServerService.isDbRunning) ServerService.ACTION_STOP_DB else ServerService.ACTION_START_DB
            sendServiceCommand(action)
        }

        findViewById<Button>(R.id.btnAdminWeb).setOnClickListener {
            if (!ServerService.isWebRunning) sendServiceCommand(ServerService.ACTION_START_WEB)
            openUrl("http://127.0.0.1:${ServerService.WEB_PORT}/")
        }

        findViewById<Button>(R.id.btnAdminDb).setOnClickListener {
            if (!ServerService.isWebRunning) sendServiceCommand(ServerService.ACTION_START_WEB)
            if (!ServerService.isDbRunning) sendServiceCommand(ServerService.ACTION_START_DB)
            openUrl("http://127.0.0.1:${ServerService.WEB_PORT}/phpmyadmin")
        }

        findViewById<Button>(R.id.btnConfigWeb).setOnClickListener {
            showConfigDialog("Apache Config", "DocumentRoot: ${htdocsDir.absolutePath}\nListen: 127.0.0.1:${ServerService.WEB_PORT}\nStatus: ${if (ServerService.isWebRunning) "Connected" else "Disconnected"}")
        }

        findViewById<Button>(R.id.btnConfigDb).setOnClickListener {
            showConfigDialog("MySQL Config", "Host: 127.0.0.1\nPort: ${ServerService.DB_PORT}\nEngine: Embedded SQLite/MariaDB Console\nStatus: ${if (ServerService.isDbRunning) "Connected" else "Disconnected"}")
        }

        findViewById<Button>(R.id.btnClearLogs).setOnClickListener {
            tvLogs.text = ""
        }

        findViewById<Button>(R.id.btnAbout).setOnClickListener {
            showAboutDialog()
        }

        updateStatusUI()
    }

    override fun onResume() {
        super.onResume()
        handler.post(refreshRunnable)
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(refreshRunnable)
    }

    private fun openUrl(url: String) {
        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }

    private fun showConfigDialog(title: String, message: String) {
        AlertDialog.Builder(this)
            .setTitle(title)
            .setMessage(message)
            .setPositiveButton("OK", null)
            .show()
    }

    private fun showAboutDialog() {
        val email = getString(R.string.about_email)
        val arch = Build.SUPPORTED_ABIS.joinToString(", ")
        val messageText = "Kidu Soft (MiniXAMPP)\nVersion: 3.0\n\n" +
            "Apache + PHP + Database Control Panel with interactive phpMyAdmin console.\n\n" +
            "Device ABI: $arch\nContact Email: $email"

        AlertDialog.Builder(this)
            .setTitle("About Us - Kidu Soft")
            .setMessage(messageText)
            .setPositiveButton("OK", null)
            .setNeutralButton("Email Us") { _, _ ->
                val emailIntent = Intent(Intent.ACTION_SENDTO).apply {
                    data = Uri.parse("mailto:$email")
                    putExtra(Intent.EXTRA_SUBJECT, "Kidu Soft Local Server Support")
                }
                startActivity(Intent.createChooser(emailIntent, "Send Email"))
            }
            .show()
    }

    private fun sendServiceCommand(action: String) {
        val intent = Intent(this, ServerService::class.java).apply { this.action = action }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(intent) else startService(intent)
    }

    private fun updateStatusUI() {
        val webOn = ServerService.isWebRunning
        val dbOn = ServerService.isDbRunning

        if (webOn) {
            tvApacheBadge.setBackgroundColor(Color.parseColor("#BBF7D0"))
            tvWebStatus.text = "Connected"
            tvWebStatus.setTextColor(Color.parseColor("#16A34A"))
            btnToggleWeb.text = "Stop"
            btnToggleWeb.setBackgroundColor(Color.parseColor("#DC2626"))
        } else {
            tvApacheBadge.setBackgroundColor(Color.parseColor("#E2E8F0"))
            tvWebStatus.text = "Disconnected"
            tvWebStatus.setTextColor(Color.parseColor("#DC2626"))
            btnToggleWeb.text = "Start"
            btnToggleWeb.setBackgroundColor(Color.parseColor("#16A34A"))
        }
        tvWebMeta.text = "Port: ${ServerService.WEB_PORT} | PID: ${ServerService.webPid}"

        if (dbOn) {
            tvMysqlBadge.setBackgroundColor(Color.parseColor("#BBF7D0"))
            tvDbStatus.text = "Connected"
            tvDbStatus.setTextColor(Color.parseColor("#16A34A"))
            btnToggleDb.text = "Stop"
            btnToggleDb.setBackgroundColor(Color.parseColor("#DC2626"))
        } else {
            tvMysqlBadge.setBackgroundColor(Color.parseColor("#E2E8F0"))
            tvDbStatus.text = "Disconnected"
            tvDbStatus.setTextColor(Color.parseColor("#DC2626"))
            btnToggleDb.text = "Start"
            btnToggleDb.setBackgroundColor(Color.parseColor("#16A34A"))
        }
        tvDbMeta.text = "Port: ${ServerService.DB_PORT} | PID: ${ServerService.dbPid}"

        if (webOn && dbOn) {
            tvOverallStatus.text = "Status: Connected (Apache + MySQL)"
            tvOverallStatus.setBackgroundColor(Color.parseColor("#DCFCE7"))
            tvOverallStatus.setTextColor(Color.parseColor("#15803D"))
        } else if (webOn || dbOn) {
            tvOverallStatus.text = "Status: Connected (${if (webOn) "Apache" else "MySQL"})"
            tvOverallStatus.setBackgroundColor(Color.parseColor("#FEF3C7"))
            tvOverallStatus.setTextColor(Color.parseColor("#B45309"))
        } else {
            tvOverallStatus.text = "Status: Disconnected"
            tvOverallStatus.setBackgroundColor(Color.parseColor("#FEE2E2"))
            tvOverallStatus.setTextColor(Color.parseColor("#B91C1C"))
        }
    }

    private fun requestStoragePermissionIfNeeded() {
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.Q) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                ActivityCompat.requestPermissions(
                    this,
                    arrayOf(
                        Manifest.permission.READ_EXTERNAL_STORAGE,
                        Manifest.permission.WRITE_EXTERNAL_STORAGE
                    ),
                    1001
                )
            }
        }
    }

    private fun ensureHtdocsAssets(htdocsDir: File) {
        if (!htdocsDir.exists()) htdocsDir.mkdirs()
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
}
