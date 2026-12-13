package com.rptk.schedulewidget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private lateinit var rgCampus: RadioGroup
    private lateinit var rbShabulina: RadioButton
    private lateinit var rbSolnechnaya: RadioButton
    private lateinit var spinnerGroup: Spinner
    private lateinit var btnSave: Button
    private lateinit var tvStatus: TextView

    private var currentGroups: List<String> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        rgCampus = findViewById(R.id.rgCampus)
        rbShabulina = findViewById(R.id.rbShabulina)
        rbSolnechnaya = findViewById(R.id.rbSolnechnaya)
        spinnerGroup = findViewById(R.id.spinnerGroup)
        btnSave = findViewById(R.id.btnSave)
        tvStatus = findViewById(R.id.tvStatus)

        val prefs = getSharedPreferences("rptk_prefs", Context.MODE_PRIVATE)
        val savedCampus = prefs.getString("campus", "2") ?: "2"
        val savedGroup = prefs.getString("group", "420в") ?: "420в"

        if (savedCampus == "1") {
            rbSolnechnaya.isChecked = true
        } else {
            rbShabulina.isChecked = true
        }

        fetchGroupsForCampus(savedCampus, savedGroup)

        rgCampus.setOnCheckedChangeListener { _, checkedId ->
            val newCampus = if (checkedId == R.id.rbSolnechnaya) "1" else "2"
            fetchGroupsForCampus(newCampus, null)
        }

        btnSave.setOnClickListener {
            val selectedCampus = if (rbSolnechnaya.isChecked) "1" else "2"
            val selectedGroup = spinnerGroup.selectedItem
                ?.toString()
                ?.trim()
                ?.lowercase()
                .orEmpty()

            if (selectedGroup.isBlank()) {
                Toast.makeText(this, "Выберите группу", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            prefs.edit()
                .putString("campus", selectedCampus)
                .putString("group", selectedGroup)
                .apply()

            triggerWidgetUpdate()
            Toast.makeText(this, "Сохранено: ${selectedGroup.uppercase()}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun fetchGroupsForCampus(campus: String, preferredGroup: String?) {
        tvStatus.text = "Загрузка списка групп..."
        btnSave.isEnabled = false

        lifecycleScope.launch {
            try {
                val res = ScheduleApiClient.loadSchedule(campus, preferredGroup, "auto")
                currentGroups = res.availableGroups

                val adapter = ArrayAdapter(
                    this@MainActivity,
                    android.R.layout.simple_spinner_item,
                    currentGroups
                ).also {
                    it.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
                }
                spinnerGroup.adapter = adapter

                val targetGroup = preferredGroup ?: res.group
                val idx = currentGroups.indexOfFirst { it.trim().equals(targetGroup.trim(), ignoreCase = true) }
                if (idx >= 0) {
                    spinnerGroup.setSelection(idx)
                }

                tvStatus.text = "Найдено групп: ${currentGroups.size} • Дата: ${res.date}"
                btnSave.isEnabled = currentGroups.isNotEmpty()
            } catch (e: Exception) {
                tvStatus.text = "Ошибка загрузки: ${e.message}"
                btnSave.isEnabled = false
            }
        }
    }

    private fun triggerWidgetUpdate() {
        val manager = AppWidgetManager.getInstance(this)
        val component = ComponentName(this, ScheduleWidgetProvider::class.java)
        val ids = manager.getAppWidgetIds(component)
        if (ids.isNotEmpty()) {
            val intent = Intent(this, ScheduleWidgetProvider::class.java).apply {
                action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
            }
            sendBroadcast(intent)
        }
    }
}
