package com.originos.multitimerwidget

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.appwidget.AppWidgetManager
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    private lateinit var activeListContainer: LinearLayout
    private lateinit var tvActiveHeader: TextView
    private lateinit var cbReplaceCoC: CheckBox

    private val openJsonFileLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                val text = contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: ""
                processCoCJson(text)
            } catch (e: Exception) {
                Toast.makeText(this, "Could not read JSON file: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        requestNotificationPermissionIfNeeded()

        val etLabel = findViewById<EditText>(R.id.et_label)
        val etDays = findViewById<EditText>(R.id.et_days)
        val etHours = findViewById<EditText>(R.id.et_hours)
        val etMinutes = findViewById<EditText>(R.id.et_minutes)
        val btnStart = findViewById<Button>(R.id.btn_start_timer)
        val btnOriginOsBattery = findViewById<Button>(R.id.btn_originos_battery)
        val btnPinAllWidget = findViewById<Button>(R.id.btn_pin_all_widget)
        val btnPasteCoC = findViewById<Button>(R.id.btn_paste_coc_json)
        val btnPickCoCFile = findViewById<Button>(R.id.btn_pick_coc_file)
        val btnClearAll = findViewById<Button>(R.id.btn_clear_all)
        cbReplaceCoC = findViewById(R.id.cb_replace_coc)
        tvActiveHeader = findViewById(R.id.tv_active_header)
        activeListContainer = findViewById(R.id.active_list_container)

        btnOriginOsBattery.setOnClickListener {
            openOriginOsPermissions()
        }

        btnPinAllWidget.setOnClickListener {
            pinAllTimersWidget()
        }

        btnPasteCoC.setOnClickListener {
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            val clipText = clipboard.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString().orEmpty()
            if (clipText.isBlank()) {
                Toast.makeText(
                    this,
                    "Clipboard is empty! Open Clash of Clans -> Settings -> More Settings -> Copy JSON first.",
                    Toast.LENGTH_LONG
                ).show()
                return@setOnClickListener
            }
            processCoCJson(clipText)
        }

        btnPickCoCFile.setOnClickListener {
            openJsonFileLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
        }

        btnClearAll.setOnClickListener {
            TimerStorage.clearAllTimers(this)
            TimerWidgetProvider.refreshAllWidgets(this)
            renderInAppList()
            Toast.makeText(this, "All timers cleared.", Toast.LENGTH_SHORT).show()
        }

        btnStart.setOnClickListener {
            val label = etLabel.text.toString().trim()
            val days = etDays.text.toString().toIntOrNull() ?: 0
            val hours = etHours.text.toString().toIntOrNull() ?: 0
            val minutes = etMinutes.text.toString().toIntOrNull() ?: 0

            if (days == 0 && hours == 0 && minutes == 0) {
                Toast.makeText(this, "Enter at least 1 minute", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            TimerStorage.addTimer(this, label, days, hours, minutes)
            TimerWidgetProvider.refreshAllWidgets(this)

            etLabel.text.clear()
            etDays.text.clear()
            etHours.text.clear()
            etMinutes.text.clear()
            renderInAppList()
            Toast.makeText(this, "Timer added to widget!", Toast.LENGTH_SHORT).show()
        }
    }

    private fun processCoCJson(rawText: String) {
        try {
            val parsed = ClashOfClansParser.parseVillageJson(rawText)
            if (parsed.timers.isEmpty()) {
                val msg = if (parsed.skippedExpiredCount > 0) {
                    "All ${parsed.skippedExpiredCount} upgrades in that JSON have already finished!"
                } else {
                    "No active upgrade timers found in this Clash of Clans JSON."
                }
                Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
                return
            }

            TimerStorage.importCoCTimers(
                context = this,
                imported = parsed.timers,
                replaceExistingCoC = cbReplaceCoC.isChecked
            )
            TimerWidgetProvider.refreshAllWidgets(this)
            renderInAppList()
            Toast.makeText(
                this,
                "Imported ${parsed.timers.size} Clash of Clans timers (${parsed.playerTag})!",
                Toast.LENGTH_LONG
            ).show()
        } catch (e: Exception) {
            Toast.makeText(
                this,
                "Invalid Clash of Clans JSON: ${e.message}",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun pinAllTimersWidget() {
        val appWidgetManager = AppWidgetManager.getInstance(this)
        val provider = ComponentName(this, AllTimersWidgetProvider::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && appWidgetManager.isRequestPinAppWidgetSupported) {
            appWidgetManager.requestPinAppWidget(provider, null, null)
        } else {
            Toast.makeText(
                this,
                "Pinch inward on your Vivo X300 home screen -> Widgets -> All Timers Visible (10+ Board)",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    override fun onResume() {
        super.onResume()
        TimerStorage.checkExpiredAndSchedule(this)
        renderInAppList()
    }

    @SuppressLint("BatteryLife")
    private fun openOriginOsPermissions() {
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        if (!pm.isIgnoringBatteryOptimizations(packageName)) {
            val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                data = Uri.parse("package:$packageName")
            }
            startActivity(intent)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val am = getSystemService(Context.ALARM_SERVICE) as AlarmManager
            if (!am.canScheduleExactAlarms()) {
                startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM))
            } else {
                Toast.makeText(this, "Vivo X300 battery & exact alarm permissions are active!", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun renderInAppList() {
        activeListContainer.removeAllViews()
        val timers = TimerStorage.getTimers(this)
        tvActiveHeader.text = "Active Timers (${timers.size})"

        if (timers.isEmpty()) {
            val tv = TextView(this).apply {
                text = "No active timers yet. Add one above or paste Clash of Clans JSON."
                setPadding(0, 16, 0, 16)
            }
            activeListContainer.addView(tv)
            return
        }

        for (timer in timers) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, 14, 0, 14)
            }
            val info = TextView(this).apply {
                text = "${timer.label}
${TimerStorage.formatRemaining(timer.endTimeMillis)}"
                textSize = 15f
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            val delBtn = Button(this).apply {
                text = "Delete"
                setOnClickListener {
                    TimerStorage.deleteTimer(this@MainActivity, timer.id)
                    TimerWidgetProvider.refreshAllWidgets(this@MainActivity)
                    renderInAppList()
                }
            }
            row.addView(info)
            row.addView(delBtn)
            activeListContainer.addView(row)
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                ActivityCompat.requestPermissions(
                    this,
                    arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                    2001
                )
            }
        }
    }
}
