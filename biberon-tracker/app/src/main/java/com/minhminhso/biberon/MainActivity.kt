package com.minhminhso.biberon

import android.Manifest
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.format.DateFormat
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.DatePicker
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.minhminhso.biberon.data.AppDatabase
import com.minhminhso.biberon.data.CsvHelper
import com.minhminhso.biberon.data.ExcelParser
import com.minhminhso.biberon.data.Feed
import com.minhminhso.biberon.data.FeedRepository
import com.minhminhso.biberon.data.FeedType
import com.minhminhso.biberon.data.Formats
import com.minhminhso.biberon.data.ScheduleAnalyzer
import com.minhminhso.biberon.data.SleepTracker
import com.minhminhso.biberon.databinding.ActivityMainBinding
import com.minhminhso.biberon.databinding.DialogAddFeedBinding
import com.minhminhso.biberon.databinding.DialogReminderBinding
import com.minhminhso.biberon.reminder.PredictionScheduler
import com.minhminhso.biberon.reminder.ReminderScheduler
import com.minhminhso.biberon.sync.SyncManager
import com.minhminhso.biberon.ui.FeedAdapter
import com.minhminhso.biberon.ui.HistoryRow
import com.minhminhso.biberon.widget.QuickAddWidget
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.ZoneId
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var repository: FeedRepository
    private lateinit var adapter: FeedAdapter

    private val timeFormat = SimpleDateFormat("HH:mm", Locale.getDefault())
    private var currentFeeds: List<Feed> = emptyList()
    private var historyFilter: FeedType? = null
    private lateinit var syncManager: SyncManager

    private val importCsvLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            uri?.let { importFrom(it, FeedType.FORMULA) }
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
            refreshReminderStatus(
                currentFeeds.firstOrNull { it.type != FeedType.SLEEP && it.type != FeedType.DIAPER }
            )
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setSupportActionBar(binding.toolbar)

        repository = FeedRepository(AppDatabase.get(this).feedDao())
        syncManager = SyncManager(AppDatabase.get(this).feedDao(), this)

        adapter = FeedAdapter(onDelete = ::confirmDelete)
        binding.recyclerFeed.layoutManager = LinearLayoutManager(this)
        binding.recyclerFeed.adapter = adapter

        binding.fabAdd.setOnClickListener { showAddDialog(FeedType.FORMULA) }
        binding.btnQuickFormula.setOnClickListener { showAddDialog(FeedType.FORMULA) }
        binding.btnQuickBreast.setOnClickListener { showAddDialog(FeedType.BREAST_MILK) }
        binding.btnQuickPumped.setOnClickListener { showAddDialog(FeedType.PUMPED) }
        binding.btnQuickDiaper.setOnClickListener { showAddDialog(FeedType.DIAPER) }
        binding.textSyncBanner.setOnClickListener {
            startActivity(Intent(this, AccountActivity::class.java))
        }
        binding.tabAll.setOnClickListener { setHistoryFilter(null) }
        binding.tabFormula.setOnClickListener { setHistoryFilter(FeedType.FORMULA) }
        binding.tabBreast.setOnClickListener { setHistoryFilter(FeedType.BREAST_MILK) }
        binding.tabPumped.setOnClickListener { setHistoryFilter(FeedType.PUMPED) }
        binding.tabDiaper.setOnClickListener { setHistoryFilter(FeedType.DIAPER) }
        binding.tabSleep.setOnClickListener { setHistoryFilter(FeedType.SLEEP) }
        binding.btnQuickSleep.setOnClickListener { toggleSleep() }
        binding.btnQuickNursing.setOnClickListener { toggleNursing() }
        binding.btnQuickMed.setOnClickListener { showAddDialog(FeedType.MEDICATION) }
        binding.btnQuickTemp.setOnClickListener { showAddDialog(FeedType.TEMPERATURE) }
        binding.btnQuickWeight.setOnClickListener { showAddDialog(FeedType.WEIGHT) }

        binding.bottomNav.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_stats -> {
                    startActivity(Intent(this, ChartActivity::class.java))
                    false
                }
                R.id.nav_settings -> {
                    startActivity(Intent(this, AccountActivity::class.java))
                    false
                }
                else -> true
            }
        }

        lifecycleScope.launch {
            repository.withEmptyUuid().forEach { feed ->
                repository.setUuid(feed.id, UUID.randomUUID().toString())
            }
            repository.observeAll().collect { feeds ->
                currentFeeds = feeds
                adapter.submitList(buildHistoryRows(feeds, historyFilter))
                binding.textEmpty.visibility = if (feeds.isEmpty()) View.VISIBLE else View.GONE
                binding.recyclerFeed.visibility = if (feeds.isEmpty()) View.GONE else View.VISIBLE
                refreshReminderStatus(feeds.firstOrNull { it.type.isFeed })
                updateAnalysis()
            }
        }

        handleIntent(intent)
        askForNotificationPermission()
        lifecycleScope.launch { trySync() }
    }

    override fun onResume() {
        super.onResume()
        updateSyncBanner()
        refreshSleepStatus()
        refreshNursingStatus()
    }

    private fun updateSyncBanner() {
        binding.textSyncBanner.visibility =
            if (SyncManager.isConfigured() && !SyncManager.isLoggedIn()) View.VISIBLE else View.GONE
    }

    private suspend fun trySync() {
        if (!SyncManager.isConfigured() || !SyncManager.isLoggedIn()) return
        try {
            syncManager.syncNow()
        } catch (_: Exception) {
        }
        updateSyncBanner()
    }

    private fun setHistoryFilter(type: FeedType?) {
        historyFilter = type
        styleHistoryTabs()
        adapter.submitList(buildHistoryRows(currentFeeds, historyFilter))
    }

    private fun styleHistoryTabs() {
        styleTab(binding.tabAll, historyFilter == null, getString(R.string.chart_filter_all))
        styleTab(binding.tabFormula, historyFilter == FeedType.FORMULA, "🍼")
        styleTab(binding.tabBreast, historyFilter == FeedType.BREAST_MILK, "🤱")
        styleTab(binding.tabPumped, historyFilter == FeedType.PUMPED, "💧")
        styleTab(binding.tabDiaper, historyFilter == FeedType.DIAPER, "🧷")
        styleTab(binding.tabSleep, historyFilter == FeedType.SLEEP, "😴")
    }

    private fun styleTab(view: TextView, selected: Boolean, text: String) {
        view.text = text
        view.setBackgroundResource(if (selected) R.drawable.tab_selected else android.R.color.transparent)
        view.setTextColor(
            if (selected) ContextCompat.getColor(this, R.color.primary) else Color.WHITE
        )
    }

    private fun buildHistoryRows(feeds: List<Feed>, filter: FeedType?): List<HistoryRow> {
        val zone = ZoneId.systemDefault()
        val rows = mutableListOf<HistoryRow>()
        val visible = if (filter == null) feeds else feeds.filter { it.type == filter }
        val byDay = visible.groupBy { feed ->
            Instant.ofEpochMilli(feed.timestamp).atZone(zone).toLocalDate()
        }
        for ((date, dayFeeds) in byDay) {
            rows.add(HistoryRow.Header(date.atStartOfDay(zone).toInstant().toEpochMilli(), buildDaySummary(dayFeeds)))
            dayFeeds.forEach { rows.add(HistoryRow.Entry(it)) }
        }
        return rows
    }

    private fun buildDaySummary(dayFeeds: List<Feed>): String {
        val parts = mutableListOf<String>()
        val formula = dayFeeds.filter { it.type == FeedType.FORMULA }
        if (formula.isNotEmpty()) {
            parts.add("🍼 ${getString(R.string.legend_formula)} ${formula.sumOf { it.amountMl }} ml/${formula.size} fois")
        }
        val breast = dayFeeds.filter { it.type == FeedType.BREAST_MILK }
        if (breast.isNotEmpty()) {
            parts.add("🤱 ${getString(R.string.legend_breast)} ${breast.sumOf { it.amountMl }} ml/${breast.size} fois")
        }
        val pumped = dayFeeds.filter { it.type == FeedType.PUMPED }
        if (pumped.isNotEmpty()) {
            parts.add("💧 ${getString(R.string.legend_pumped)} ${pumped.sumOf { it.amountMl }} ml/${pumped.size} fois")
        }
        val diapers = dayFeeds.filter { it.type == FeedType.DIAPER }
        if (diapers.isNotEmpty()) {
            val byState = diapers.groupBy { it.note }
                .entries
                .joinToString(", ") { "${it.key.lowercase()} ${it.value}" }
                .ifEmpty { "${diapers.size} couche(s)" }
            parts.add("🧷 ${diapers.size} ${getString(R.string.unit_diapers)} ($byState)")
        }
        val sleeps = dayFeeds.filter { it.type == FeedType.SLEEP }
        if (sleeps.isNotEmpty()) {
            parts.add(getString(R.string.sleep_summary, Formats.duration(sleeps.sumOf { it.amountMl }), sleeps.size))
        }
        val nursings = dayFeeds.filter { it.type == FeedType.NURSING }
        if (nursings.isNotEmpty()) {
            parts.add(
                getString(
                    R.string.nursing_summary,
                    nursings.size,
                    Formats.duration(nursings.sumOf { it.amountMl })
                )
            )
        }
        val medications = dayFeeds.filter { it.type == FeedType.MEDICATION }
        if (medications.isNotEmpty()) {
            parts.add(getString(R.string.medication_summary, medications.size))
        }
        return if (parts.isEmpty()) getString(R.string.day_no_entries) else parts.joinToString("\n")
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_main, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean = when (item.itemId) {
        R.id.action_import -> {
            importCsvLauncher.launch(
                arrayOf(
                    "text/*",
                    "text/csv",
                    "application/csv",
                    "application/vnd.ms-excel",
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                )
            )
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
        R.id.action_chart -> {
            startActivity(Intent(this, ChartActivity::class.java))
            true
        }
        R.id.action_account -> {
            startActivity(Intent(this, AccountActivity::class.java))
            true
        }
        else -> super.onOptionsItemSelected(item)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(QuickAddWidget.EXTRA_TOGGLE_SLEEP, false) == true) {
            toggleSleep()
            return
        }
        val typeName = intent?.getStringExtra(QuickAddWidget.EXTRA_FEED_TYPE) ?: return
        val type = FeedType.values().firstOrNull { it.name == typeName } ?: return
        showAddDialog(type)
    }

    private fun askForNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private fun showAddDialog(preselectedType: FeedType) {
        val dialogBinding = DialogAddFeedBinding.inflate(layoutInflater)
        val calendar = Calendar.getInstance()
        updateAddDialogTime(dialogBinding, calendar)

        when (preselectedType) {
            FeedType.FORMULA -> dialogBinding.radioFormula.isChecked = true
            FeedType.BREAST_MILK -> dialogBinding.radioBreast.isChecked = true
            FeedType.PUMPED -> dialogBinding.radioPumped.isChecked = true
            FeedType.DIAPER -> dialogBinding.radioDiaper.isChecked = true
            FeedType.SLEEP -> dialogBinding.radioSleep.isChecked = true
            FeedType.NURSING -> dialogBinding.radioNursing.isChecked = true
            FeedType.MEDICATION -> dialogBinding.radioMedication.isChecked = true
            FeedType.TEMPERATURE -> dialogBinding.radioTemperature.isChecked = true
            FeedType.WEIGHT -> dialogBinding.radioWeight.isChecked = true
            FeedType.HEIGHT -> dialogBinding.radioHeight.isChecked = true
        }
        configureTypeUi(dialogBinding)
        dialogBinding.radioGroupType.setOnCheckedChangeListener { _, checkedId ->
            if (checkedId == -1) return@setOnCheckedChangeListener
            dialogBinding.radioGroupType2.clearCheck()
            configureTypeUi(dialogBinding)
        }
        dialogBinding.radioGroupType2.setOnCheckedChangeListener { _, checkedId ->
            if (checkedId == -1) return@setOnCheckedChangeListener
            dialogBinding.radioGroupType.clearCheck()
            configureTypeUi(dialogBinding)
        }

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
                val type = when (dialogBinding.radioGroupType.checkedRadioButtonId) {
                    R.id.radio_breast -> FeedType.BREAST_MILK
                    R.id.radio_pumped -> FeedType.PUMPED
                    R.id.radio_diaper -> FeedType.DIAPER
                    R.id.radio_sleep -> FeedType.SLEEP
                    else -> when (dialogBinding.radioGroupType2.checkedRadioButtonId) {
                        R.id.radio_nursing -> FeedType.NURSING
                        R.id.radio_medication -> FeedType.MEDICATION
                        R.id.radio_temperature -> FeedType.TEMPERATURE
                        R.id.radio_weight -> FeedType.WEIGHT
                        R.id.radio_height -> FeedType.HEIGHT
                        else -> FeedType.FORMULA
                    }
                }
                val raw = dialogBinding.editAmount.text?.toString()?.trim()?.replace(',', '.') ?: ""
                val amount = when (type) {
                    FeedType.TEMPERATURE -> (raw.toDoubleOrNull()?.times(10))?.toInt() ?: 0
                    FeedType.WEIGHT -> (raw.toDoubleOrNull()?.times(1000))?.toInt() ?: 0
                    FeedType.HEIGHT -> (raw.toDoubleOrNull()?.times(10))?.toInt() ?: 0
                    else -> raw.toDoubleOrNull()?.toInt() ?: 0
                }
                if (amount > 0) {
                    val note = when (type) {
                        FeedType.DIAPER -> when (dialogBinding.radioGroupDiaperState.checkedRadioButtonId) {
                            R.id.radio_state_dirty -> getString(R.string.diaper_dirty)
                            R.id.radio_state_mixed -> getString(R.string.diaper_mixed)
                            R.id.radio_state_dry -> getString(R.string.diaper_dry)
                            else -> getString(R.string.diaper_wet)
                        }
                        FeedType.MEDICATION ->
                            dialogBinding.editNote.text?.toString()?.trim().orEmpty()
                        else -> ""
                    }
                    saveFeed(Feed(timestamp = calendar.timeInMillis, amountMl = amount, note = note, type = type))
                } else {
                    Toast.makeText(this, R.string.amount_invalid, Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun configureTypeUi(dialogBinding: DialogAddFeedBinding) {
        val checkedId = if (dialogBinding.radioGroupType.checkedRadioButtonId != -1) {
            dialogBinding.radioGroupType.checkedRadioButtonId
        } else {
            dialogBinding.radioGroupType2.checkedRadioButtonId
        }
        when (checkedId) {
            R.id.radio_diaper -> {
                dialogBinding.amountLayout.hint = getString(R.string.count_hint)
                dialogBinding.labelDiaperState.visibility = View.VISIBLE
                dialogBinding.radioGroupDiaperState.visibility = View.VISIBLE
                dialogBinding.noteLayout.visibility = View.GONE
            }
            R.id.radio_sleep -> {
                dialogBinding.amountLayout.hint = getString(R.string.sleep_duration_hint)
                dialogBinding.labelDiaperState.visibility = View.GONE
                dialogBinding.radioGroupDiaperState.visibility = View.GONE
                dialogBinding.noteLayout.visibility = View.GONE
            }
            R.id.radio_nursing -> {
                dialogBinding.amountLayout.hint = getString(R.string.sleep_duration_hint)
                dialogBinding.labelDiaperState.visibility = View.GONE
                dialogBinding.radioGroupDiaperState.visibility = View.GONE
                dialogBinding.noteLayout.visibility = View.GONE
            }
            R.id.radio_medication -> {
                dialogBinding.amountLayout.hint = getString(R.string.amount_dose_hint)
                dialogBinding.labelDiaperState.visibility = View.GONE
                dialogBinding.radioGroupDiaperState.visibility = View.GONE
                dialogBinding.noteLayout.visibility = View.VISIBLE
            }
            R.id.radio_temperature -> {
                dialogBinding.amountLayout.hint = getString(R.string.temperature_hint)
                dialogBinding.labelDiaperState.visibility = View.GONE
                dialogBinding.radioGroupDiaperState.visibility = View.GONE
                dialogBinding.noteLayout.visibility = View.GONE
            }
            R.id.radio_weight -> {
                dialogBinding.amountLayout.hint = getString(R.string.weight_hint)
                dialogBinding.labelDiaperState.visibility = View.GONE
                dialogBinding.radioGroupDiaperState.visibility = View.GONE
                dialogBinding.noteLayout.visibility = View.GONE
            }
            R.id.radio_height -> {
                dialogBinding.amountLayout.hint = getString(R.string.height_hint)
                dialogBinding.labelDiaperState.visibility = View.GONE
                dialogBinding.radioGroupDiaperState.visibility = View.GONE
                dialogBinding.noteLayout.visibility = View.GONE
            }
            else -> {
                dialogBinding.amountLayout.hint = getString(R.string.amount_hint)
                dialogBinding.labelDiaperState.visibility = View.GONE
                dialogBinding.radioGroupDiaperState.visibility = View.GONE
                dialogBinding.noteLayout.visibility = View.GONE
            }
        }
    }

    private fun updateAddDialogTime(dialogBinding: DialogAddFeedBinding, calendar: Calendar) {
        dialogBinding.textTime.text =
            getString(R.string.time_label) + " : " + timeFormat.format(calendar.time)
    }

    private fun saveFeed(feed: Feed) {
        lifecycleScope.launch {
            repository.add(feed, SyncManager.userEmail() ?: "")
            refreshAfterDataChange()
        }
    }

    private fun confirmDelete(feed: Feed) {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.delete_title)
            .setPositiveButton(R.string.delete) { _, _ ->
                lifecycleScope.launch {
                    repository.delete(feed)
                    refreshAfterDataChange()
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private suspend fun refreshAfterDataChange() {
        val latestMilk = repository.latestMilk()
        if (latestMilk != null) {
            ReminderScheduler.scheduleFrom(this, latestMilk.timestamp)
        } else {
            ReminderScheduler.cancel(this)
        }
        QuickAddWidget.updateAll(this, repository.latestMilk())
        refreshReminderStatus(latestMilk)
        refreshSleepStatus()
        refreshNursingStatus()
        updateAnalysis()
        trySync()
    }

    private fun toggleSleep() {
        val start = SleepTracker.stop(this)
        if (start != null) {
            val minutes = ((System.currentTimeMillis() - start) / 60000L).toInt().coerceAtLeast(1)
            lifecycleScope.launch {
                repository.add(
                    Feed(timestamp = start, amountMl = minutes, type = FeedType.SLEEP),
                    SyncManager.userEmail() ?: ""
                )
                Toast.makeText(this@MainActivity, R.string.sleep_stopped, Toast.LENGTH_SHORT).show()
                refreshAfterDataChange()
            }
        } else {
            SleepTracker.start(this)
            Toast.makeText(this, R.string.sleep_started, Toast.LENGTH_SHORT).show()
            refreshSleepStatus()
        }
    }

    private fun refreshSleepStatus() {
        val start = SleepTracker.runningStart(this)
        if (start > 0L) {
            val minutes = ((System.currentTimeMillis() - start) / 60000L).toInt().coerceAtLeast(1)
            binding.textSleepStatus.text = getString(R.string.sleep_running, Formats.duration(minutes))
            binding.textSleepStatus.visibility = View.VISIBLE
            binding.textQuickSleepLabel.text = getString(R.string.quick_wake)
        } else {
            binding.textSleepStatus.visibility = View.GONE
            binding.textQuickSleepLabel.text = getString(R.string.quick_sleep)
        }
    }

    private fun updateAnalysis() {
        val analysis = ScheduleAnalyzer.analyze(
            System.currentTimeMillis(),
            currentFeeds,
            sleepingSince = SleepTracker.runningStart(this)
        )
        val lines = mutableListOf<String>()
        analysis.nextFeedAt?.let {
            val interval = analysis.feedIntervalMinutes?.let { m -> Formats.duration(m) } ?: ""
            lines.add(getString(R.string.analysis_next_feed, timeFormat.format(Date(it)), interval))
        }
        analysis.wakeAt?.let {
            val line = if (analysis.sleepDurationMinutes != null) {
                getString(
                    R.string.analysis_wake_sleeping,
                    timeFormat.format(Date(it)),
                    Formats.duration(analysis.sleepDurationMinutes)
                )
            } else {
                getString(R.string.analysis_wake_morning, timeFormat.format(Date(it)))
            }
            lines.add(line)
        }
        if (analysis.feedTimesMinutesOfDay.isNotEmpty()) {
            val times = analysis.feedTimesMinutesOfDay
                .joinToString(" · ") { String.format(Locale.getDefault(), "%02d:%02d", it / 60, it % 60) }
            lines.add(getString(R.string.analysis_habits, times))
        }
        if (lines.isEmpty()) {
            binding.cardAnalysis.visibility = View.GONE
        } else {
            binding.cardAnalysis.visibility = View.VISIBLE
            binding.textAnalysis.text = lines.joinToString("\n")
        }
        PredictionScheduler.reschedule(this, analysis)
    }

    private fun toggleNursing() {
        val running = SleepTracker.runningNursing(this)
        if (running != null) {
            stopNursing()
        } else {
            val sides = arrayOf(
                getString(R.string.nursing_side_left),
                getString(R.string.nursing_side_right),
                getString(R.string.nursing_side_both)
            )
            MaterialAlertDialogBuilder(this)
                .setTitle(R.string.nursing_side_title)
                .setItems(sides) { _, which ->
                    SleepTracker.startNursing(this, sides[which])
                    Toast.makeText(this, R.string.nursing_started, Toast.LENGTH_SHORT).show()
                    refreshNursingStatus()
                }
                .setNegativeButton(R.string.cancel, null)
                .show()
        }
    }

    private fun stopNursing() {
        val stopped = SleepTracker.stopNursing(this) ?: return
        val (start, side) = stopped
        val minutes = ((System.currentTimeMillis() - start) / 60000L).toInt().coerceAtLeast(1)
        lifecycleScope.launch {
            repository.add(
                Feed(timestamp = start, amountMl = minutes, note = side, type = FeedType.NURSING),
                SyncManager.userEmail() ?: ""
            )
            Toast.makeText(this@MainActivity, R.string.nursing_stopped, Toast.LENGTH_SHORT).show()
            refreshAfterDataChange()
        }
    }

    private fun refreshNursingStatus() {        val running = SleepTracker.runningNursing(this)
        if (running != null) {
            val (start, _) = running
            val minutes = ((System.currentTimeMillis() - start) / 60000L).toInt().coerceAtLeast(1)
            binding.textNursingStatus.text = getString(R.string.nursing_running, Formats.duration(minutes))
            binding.textNursingStatus.visibility = View.VISIBLE
            binding.textQuickNursingLabel.text = getString(R.string.quick_wake)
        } else {
            binding.textNursingStatus.visibility = View.GONE
            binding.textQuickNursingLabel.text = getString(R.string.quick_nursing)
        }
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
                    refreshAfterDataChange()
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

    private fun importFrom(uri: Uri, fallbackType: FeedType) {
        lifecycleScope.launch {
            val parsed: List<CsvHelper.ParsedFeed>? = try {
                ExcelParser.parse(this@MainActivity, uri)
            } catch (e: Exception) {
                Toast.makeText(
                    this@MainActivity,
                    getString(R.string.import_error, e.message ?: "?"),
                    Toast.LENGTH_LONG
                ).show()
                null
            }
            if (parsed == null) return@launch
            if (parsed.isEmpty()) {
                Toast.makeText(this@MainActivity, R.string.import_empty, Toast.LENGTH_LONG).show()
                return@launch
            }
            showImportValidationDialog(parsed, fallbackType)
        }
    }

    private fun showImportValidationDialog(
        parsed: List<CsvHelper.ParsedFeed>,
        fallbackType: FeedType
    ) {
        val counts = parsed.groupingBy { it.type ?: fallbackType }.eachCount()
        val summary = counts.entries
            .sortedByDescending { it.value }
            .joinToString("\n") { "${typeEmoji(it.key)} ${getString(it.key.labelRes())} : ${it.value}" }

        val types = listOf<FeedType?>(
            null,
            FeedType.FORMULA,
            FeedType.BREAST_MILK,
            FeedType.PUMPED,
            FeedType.NURSING,
            FeedType.DIAPER,
            FeedType.SLEEP,
            FeedType.MEDICATION
        )
        val labels = listOf(getString(R.string.import_auto)) + types.drop(1).map {
            "${typeEmoji(it!!)} ${getString(it.labelRes())}"
        }
        var selected = 0

        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.import_type_title)
            .setMessage(getString(R.string.import_detected) + "\n" + summary)
            .setSingleChoiceItems(labels.toTypedArray(), 0) { _, which -> selected = which }
            .setPositiveButton(R.string.menu_import) { _, _ ->
                val override = types[selected]
                lifecycleScope.launch {
                    val added = repository.importAll(
                        parsed,
                        override ?: fallbackType,
                        SyncManager.userEmail() ?: ""
                    )
                    refreshAfterDataChange()
                    Toast.makeText(
                        this@MainActivity,
                        getString(R.string.import_done, added),
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun typeEmoji(type: FeedType): String = when (type) {
        FeedType.FORMULA -> "🍼"
        FeedType.BREAST_MILK -> "🤱"
        FeedType.PUMPED -> "💧"
        FeedType.NURSING -> "🤱"
        FeedType.DIAPER -> "🧷"
        FeedType.SLEEP -> "😴"
        FeedType.MEDICATION -> "💊"
        else -> "•"
    }

    private fun exportTo(uri: Uri) {
        lifecycleScope.launch {
            val csv = CsvHelper.toCsv(currentFeeds)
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

    companion object
}
