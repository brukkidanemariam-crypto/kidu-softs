package com.kidusoft.minixampp

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import java.io.File

class MainActivity : AppCompatActivity() {

    private lateinit var tvWebStatus: TextView
    private lateinit var tvDbStatus: TextView
    private lateinit var tvLogs: TextView
    private lateinit var btnToggleWeb: Button
    private lateinit var btnToggleDb: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvWebStatus = findViewById(R.id.tvWebStatus)
        tvDbStatus = findViewById(R.id.tvDbStatus)
        tvLogs = findViewById(R.id.tvLogs)
        btnToggleWeb = findViewById(R.id.btnToggleWeb)
        btnToggleDb = findViewById(R.id.btnToggleDb)

        val htdocsDir = File(getExternalFilesDir(null), "htdocs")
        findViewById<TextView>(R.id.tvHtdocsPath).text = "htdocs: ${htdocsDir.absolutePath}"

        ServerService.logCallback = { msg ->
            runOnUiThread {
                tvLogs.append("$msg
")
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

        findViewById<Button>(R.id.btnOpenBrowser).setOnClickListener {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("http://127.0.0.1:8080"))
            startActivity(intent)
        }

        findViewById<Button>(R.id.btnAbout).setOnClickListener {
            showAboutDialog()
        }

        updateStatusUI()
    }

    private fun showAboutDialog() {
        val email = getString(R.string.about_email)
        val arch = Build.SUPPORTED_ABIS.joinToString(", ")
        AlertDialog.Builder(this)
            .setTitle("About Us - Kidu Soft")
            .setMessage(
                "Kidu Soft (MiniXAMPP)
" +
                "Version: 2.0

" +
                "A lightweight local Web & Database server (HTML, CSS, JS, AJAX, Bootstrap, PHP & MySQL) " +
                "for 32-bit (armeabi-v7a) and 64-bit (arm64-v8a) Android devices.

" +
                "Device ABI: $arch

" +
                "Contact Email:
$email"
            )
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
        val intent = Intent(this, ServerService::class.java).apply {
            this.action = action
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent)
        } else {
            startService(intent)
        }
    }

    private fun updateStatusUI() {
        if (ServerService.isWebRunning) {
            tvWebStatus.text = "Running (Port 8080)"
            tvWebStatus.setTextColor(0xFF16A34A.toInt())
            btnToggleWeb.text = "Stop"
        } else {
            tvWebStatus.text = "Stopped (Port 8080)"
            tvWebStatus.setTextColor(0xFFDC2626.toInt())
            btnToggleWeb.text = "Start"
        }

        if (ServerService.isDbRunning) {
            tvDbStatus.text = "Running (Port 3306)"
            tvDbStatus.setTextColor(0xFF16A34A.toInt())
            btnToggleDb.text = "Stop"
        } else {
            tvDbStatus.text = "Stopped (Port 3306)"
            tvDbStatus.setTextColor(0xFFDC2626.toInt())
            btnToggleDb.text = "Start"
        }
    }
}
