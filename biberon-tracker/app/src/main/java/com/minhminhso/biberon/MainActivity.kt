package com.minhminhso.biberon

import android.Manifest
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.format.DateFormat
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.DatePicker
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.minhminhso.biberon.data.AppDatabase
import com.minhminhso.biberon.data.CsvHelper
import com.minhminhso.biberon.data.Feed
import com.minhminhso.biberon.data.FeedRepository
import com.minhminhso.biberon.databinding.ActivityMainBinding
import com.minhminhso.biberon.databinding.DialogAddFeedBinding
import com.minhminhso.biberon.databinding.DialogReminderBinding
import com.minhminhso.biberon.reminder.ReminderScheduler
import com.minhminhso.biberon.ui.FeedAdapter
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var repository: FeedRepository
    private lateinit var adapter: FeedAdapter

    private val timeFormat = SimpleDateFormat("HH:mm", Locale.getDefault())

    private val importCsvLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            uri?.let { importFrom(it) }
        }

    private val exportCsvLauncher =
        registerForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
            uri?.let { exportTo(it) }
        }

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (!granted) {
                Toast.makeText(this, R.string.notif_permission_needed, Toast.LENGTH_LONG).show()
            }
        }

    private val exactAlarmLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            refreshReminderStatus(adapter.currentList.firstOrNull())
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setSupportActionBar(binding.toolbar)

        repository = FeedRepository(AppDatabase.get(this).feedDao())

        adapter = FeedAdapter(onDelete = ::confirmDelete)
        binding.recyclerFeed.layoutManager = LinearLayoutManager(this)
        binding.recyclerFeed.adapter = adapter

        binding.fabAdd.setOnClickListener { showAddDialog() }

        lifecycleScope.launch {
            repository.observeAll().collect { feeds ->
                adapter.submitList(feeds)
                binding.textEmpty.visibility = if (feeds.isEmpty()) View.VISIBLE else View.GONE
                binding.recyclerFeed.visibility = if (feeds.isEmpty()) View.GONE else View.VISIBLE
                refreshReminderStatus(feeds.firstOrNull())
            }
        }

        askForNotificationPermission()
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_main, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean = when (item.itemId) {
        R.id.action_import -> {
            importCsvLauncher.launch(arrayOf("text/*", "text/csv", "application/csv"))
            true
        }
        R.id.action_export -> {
            exportCsvLauncher.launch("biberons.csv")
            true
        }
        R.id.action_reminder -> {
            showReminderDialog()
            true
        }
        else -> super.onOptionsItemSelected(item)
    }

    private fun askForNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private fun showAddDialog() {
        val dialogBinding = DialogAddFeedBinding.inflate(layoutInflater)
        val calendar = Calendar.getInstance()
        updateAddDialogTime(dialogBinding, calendar)

        dialogBinding.textTime.setOnClickListener {
            DatePickerDialog(
                this,
                { _: DatePicker, year: Int, month: Int, day: Int ->
                    calendar.set(Calendar.YEAR, year)
                    calendar.set(Calendar.MONTH, month)
                    calendar.set(Calendar.DAY_OF_MONTH, day)
                    TimePickerDialog(
                        this,
                        { _, hour: Int, minute: Int ->
                            calendar.set(Calendar.HOUR_OF_DAY, hour)
                            calendar.set(Calendar.MINUTE, minute)
                            updateAddDialogTime(dialogBinding, calendar)
                        },
                        calendar.get(Calendar.HOUR_OF_DAY),
                        calendar.get(Calendar.MINUTE),
                        DateFormat.is24HourFormat(this)
                    ).show()
                },
                calendar.get(Calendar.YEAR),
                calendar.get(Calendar.MONTH),
                calendar.get(Calendar.DAY_OF_MONTH)
            ).show()
        }

        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.add_feed_title)
            .setView(dialogBinding.root)
            .setPositiveButton(R.string.save) { _, _ ->
                val amount = dialogBinding.editAmount.text?.toString()?.trim()?.toIntOrNull() ?: 0
                if (amount > 0) {
                    saveFeed(Feed(timestamp = calendar.timeInMillis, amountMl = amount))
                } else {
                    Toast.makeText(this, R.string.amount_invalid, Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun updateAddDialogTime(dialogBinding: DialogAddFeedBinding, calendar: Calendar) {
        dialogBinding.textTime.text =
            getString(R.string.time_label) + " : " + timeFormat.format(calendar.time)
    }

    private fun saveFeed(feed: Feed) {
        lifecycleScope.launch {
            repository.add(feed)
            val latest = repository.latest()
            if (latest != null) {
                ReminderScheduler.scheduleFrom(this@MainActivity, latest.timestamp)
            }
            refreshReminderStatus(latest)
        }
    }

    private fun confirmDelete(feed: Feed) {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.delete_title)
            .setPositiveButton(R.string.delete) { _, _ ->
                lifecycleScope.launch {
                    repository.delete(feed)
                    val latest = repository.latest()
                    if (latest != null) {
                        ReminderScheduler.scheduleFrom(this@MainActivity, latest.timestamp)
                    } else {
                        ReminderScheduler.cancel(this@MainActivity)
                    }
                    refreshReminderStatus(latest)
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun showReminderDialog() {
        val dialogBinding = DialogReminderBinding.inflate(layoutInflater)
        val interval = ReminderScheduler.intervalMinutes(this)
        dialogBinding.editHours.setText((interval / 60).toString())
        dialogBinding.editMinutes.setText((interval % 60).toString())

        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.reminder_title)
            .setView(dialogBinding.root)
            .setPositiveButton(R.string.save) { _, _ ->
                val hours = dialogBinding.editHours.text?.toString()?.trim()?.toIntOrNull() ?: 0
                val minutes = dialogBinding.editMinutes.text?.toString()?.trim()?.toIntOrNull() ?: 0
                ReminderScheduler.setIntervalMinutes(this, hours * 60 + minutes)
                lifecycleScope.launch {
                    val latest = repository.latest()
                    if (latest != null) {
                        ReminderScheduler.scheduleFrom(this@MainActivity, latest.timestamp)
                    } else {
                        ReminderScheduler.cancel(this@MainActivity)
                    }
                    refreshReminderStatus(latest)
                }
                if (!ReminderScheduler.canScheduleExact(this)) {
                    Toast.makeText(this, R.string.reminder_saved_no_exact, Toast.LENGTH_LONG).show()
                    requestExactAlarmPermission()
                } else {
                    Toast.makeText(this, R.string.reminder_saved, Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun requestExactAlarmPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        try {
            exactAlarmLauncher.launch(
                Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
                    .setData(Uri.parse("package:$packageName"))
            )
        } catch (_: Exception) {
        }
    }

    private fun importFrom(uri: Uri) {
        lifecycleScope.launch {
            val text = try {
                contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            } catch (_: Exception) {
                null
            }
            if (text == null) {
                Toast.makeText(this@MainActivity, R.string.import_error, Toast.LENGTH_LONG).show()
                return@launch
            }
            val parsed = CsvHelper.parse(text)
            if (parsed.isEmpty()) {
                Toast.makeText(this@MainActivity, R.string.import_empty, Toast.LENGTH_LONG).show()
                return@launch
            }
            val added = repository.importAll(parsed)
            val latest = repository.latest()
            if (latest != null) {
                ReminderScheduler.scheduleFrom(this@MainActivity, latest.timestamp)
            }
            refreshReminderStatus(latest)
            Toast.makeText(this@MainActivity, getString(R.string.import_done, added), Toast.LENGTH_LONG).show()
        }
    }

    private fun exportTo(uri: Uri) {
        lifecycleScope.launch {
            val csv = CsvHelper.toCsv(adapter.currentList)
            val ok = try {
                contentResolver.openOutputStream(uri)?.use { stream ->
                    stream.write(csv.toByteArray(Charsets.UTF_8))
                } != null
            } catch (_: Exception) {
                false
            }
            Toast.makeText(
                this@MainActivity,
                if (ok) R.string.export_done else R.string.export_error,
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun refreshReminderStatus(latest: Feed?) {
        if (latest != null) {
            binding.textLastFeed.text = getString(R.string.last_feed_at, timeFormat.format(Date(latest.timestamp)))
        } else {
            binding.textLastFeed.setText(R.string.no_feed_yet)
        }
        val next = ReminderScheduler.nextAlarmAt(this)
        binding.textNextReminder.text = when {
            ReminderScheduler.intervalMinutes(this) <= 0 || next == 0L -> getString(R.string.reminder_off)
            next <= System.currentTimeMillis() -> getString(R.string.reminder_imminent)
            else -> getString(R.string.next_reminder_at, timeFormat.format(Date(next)))
        }
    }
}
