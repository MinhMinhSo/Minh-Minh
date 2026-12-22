package com.minhminhso.biberon

import android.graphics.Color
import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.minhminhso.biberon.data.AppDatabase
import com.minhminhso.biberon.data.Feed
import com.minhminhso.biberon.data.FeedRepository
import com.minhminhso.biberon.data.FeedType
import com.minhminhso.biberon.data.Formats
import com.minhminhso.biberon.data.VolumeAggregator
import com.minhminhso.biberon.databinding.ActivityChartBinding
import com.minhminhso.biberon.ui.ChartDay
import com.minhminhso.biberon.ui.ChartSegment
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ChartActivity : AppCompatActivity() {

    private lateinit var binding: ActivityChartBinding
    private var latestFeeds: List<Feed> = emptyList()
    private var filter: FeedType? = null
    private var periodDays = 7

    private val rangeFormat = SimpleDateFormat("d MMM", Locale.getDefault())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityChartBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.toolbar.setNavigationOnClickListener { finish() }

        binding.chipAll.setOnClickListener { setFilter(null) }
        binding.chipFormula.setOnClickListener { setFilter(FeedType.FORMULA) }
        binding.chipBreast.setOnClickListener { setFilter(FeedType.BREAST_MILK) }
        binding.chipPumped.setOnClickListener { setFilter(FeedType.PUMPED) }
        binding.chipDiaper.setOnClickListener { setFilter(FeedType.DIAPER) }
        binding.chipSleep.setOnClickListener { setFilter(FeedType.SLEEP) }
        binding.chipNursing.setOnClickListener { setFilter(FeedType.NURSING) }

        binding.btnWeek.setOnClickListener { setPeriod(7) }
        binding.btnMonth.setOnClickListener { setPeriod(30) }

        val repository = FeedRepository(AppDatabase.get(this).feedDao())
        lifecycleScope.launch {
            repository.observeAll().collect { feeds ->
                latestFeeds = feeds
                render()
            }
        }
        lifecycleScope.launch {
            val dao = AppDatabase.get(this@ChartActivity).feedDao()
            val weight = dao.latestOfType(FeedType.WEIGHT)
            val height = dao.latestOfType(FeedType.HEIGHT)
            val temperature = dao.latestOfType(FeedType.TEMPERATURE)
            val parts = mutableListOf<String>()
            weight?.let { parts.add("⚖️ " + Formats.weight(it.amountMl)) }
            height?.let { parts.add("📏 " + Formats.height(it.amountMl)) }
            temperature?.let { parts.add("🌡️ " + Formats.temperature(it.amountMl)) }
            if (parts.isEmpty()) {
                binding.textMeasurements.visibility = View.GONE
            } else {
                binding.textMeasurements.visibility = View.VISIBLE
                binding.textMeasurements.text = parts.joinToString("   ·   ")
            }
        }
    }

    private fun setFilter(type: FeedType?) {
        filter = type
        styleChips()
        render()
    }

    private fun setPeriod(days: Int) {
        periodDays = days
        stylePeriods()
        render()
    }

    private fun styleChips() {
        stylePill(binding.chipAll, filter == null)
        stylePill(binding.chipFormula, filter == FeedType.FORMULA)
        stylePill(binding.chipBreast, filter == FeedType.BREAST_MILK)
        stylePill(binding.chipPumped, filter == FeedType.PUMPED)
        stylePill(binding.chipDiaper, filter == FeedType.DIAPER)
        stylePill(binding.chipSleep, filter == FeedType.SLEEP)
        stylePill(binding.chipNursing, filter == FeedType.NURSING)
    }

    private fun stylePeriods() {
        stylePill(binding.btnWeek, periodDays == 7)
        stylePill(binding.btnMonth, periodDays == 30)
    }

    private fun stylePill(view: View, selected: Boolean) {
        view.setBackgroundResource(if (selected) R.drawable.pill_selected else R.drawable.pill_normal)
        (view as? android.widget.TextView)?.setTextColor(
            if (selected) Color.WHITE else ContextCompat.getColor(this, R.color.primary)
        )
    }

    private fun render() {
        val days = VolumeAggregator.dailyVolumes(latestFeeds, periodDays)
        val colorFormula = ContextCompat.getColor(this, R.color.chart_formula)
        val colorBreast = ContextCompat.getColor(this, R.color.chart_breast)
        val colorPumped = ContextCompat.getColor(this, R.color.chart_pumped)
        val colorDiaper = ContextCompat.getColor(this, R.color.chart_diaper)
        val colorSleep = ContextCompat.getColor(this, R.color.chart_sleep)
        val colorNursing = ContextCompat.getColor(this, R.color.chart_nursing)

        val chartDays = days.map { day ->
            val segments = when (filter) {
                null -> listOf(
                    ChartSegment(day.formula, colorFormula),
                    ChartSegment(day.breastMilk, colorBreast),
                    ChartSegment(day.pumped, colorPumped)
                )
                FeedType.FORMULA -> listOf(ChartSegment(day.formula, colorFormula))
                FeedType.BREAST_MILK -> listOf(ChartSegment(day.breastMilk, colorBreast))
                FeedType.PUMPED -> listOf(ChartSegment(day.pumped, colorPumped))
                FeedType.DIAPER -> listOf(ChartSegment(day.diaperCount, colorDiaper))
                FeedType.SLEEP -> listOf(ChartSegment(day.sleepMinutes, colorSleep))
                FeedType.NURSING -> listOf(ChartSegment(day.nursingMinutes, colorNursing))
                FeedType.MEDICATION, FeedType.TEMPERATURE, FeedType.WEIGHT, FeedType.HEIGHT ->
                    listOf(ChartSegment(0, colorFormula))
            }
            ChartDay(day.dayStart, segments)
        }
        binding.chart.setData(chartDays)

        val values = days.map { day ->
            when (filter) {
                null -> day.totalMilk
                FeedType.FORMULA -> day.formula
                FeedType.BREAST_MILK -> day.breastMilk
                FeedType.PUMPED -> day.pumped
                FeedType.DIAPER -> day.diaperCount
                FeedType.SLEEP -> day.sleepMinutes
                FeedType.NURSING -> day.nursingMinutes
                FeedType.MEDICATION, FeedType.TEMPERATURE, FeedType.WEIGHT, FeedType.HEIGHT -> 0
            }
        }
        val stats = VolumeAggregator.stats(values)
        binding.textStats.text = getString(R.string.chart_stats, stats.average, stats.min, stats.max)

        val unitRes = when (filter) {
            FeedType.DIAPER -> R.string.unit_times
            FeedType.SLEEP, FeedType.NURSING -> R.string.unit_min
            else -> R.string.unit_ml
        }
        binding.textChartUnit.setText(unitRes)

        binding.textChartTitle.text = when (filter) {
            null -> getString(R.string.chart_title_all)
            FeedType.FORMULA -> getString(R.string.type_formula)
            FeedType.BREAST_MILK -> getString(R.string.type_breast)
            FeedType.PUMPED -> getString(R.string.type_pumped)
            FeedType.DIAPER -> getString(R.string.type_diaper)
            FeedType.SLEEP -> getString(R.string.type_sleep)
            FeedType.NURSING -> getString(R.string.type_nursing)
            FeedType.MEDICATION -> getString(R.string.type_medication)
            FeedType.TEMPERATURE -> getString(R.string.type_temperature)
            FeedType.WEIGHT -> getString(R.string.type_weight)
            FeedType.HEIGHT -> getString(R.string.type_height)
        }

        if (days.isNotEmpty()) {
            val first = rangeFormat.format(Date(days.first().dayStart))
            val last = rangeFormat.format(Date(days.last().dayStart))
            binding.textRange.text = getString(R.string.chart_range, first, last)
        }

        binding.legendRow.visibility = if (filter == null) View.VISIBLE else View.GONE
        styleChips()
        stylePeriods()
    }
}
