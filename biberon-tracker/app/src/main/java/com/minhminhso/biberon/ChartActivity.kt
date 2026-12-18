package com.minhminhso.biberon

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.minhminhso.biberon.data.AppDatabase
import com.minhminhso.biberon.data.FeedRepository
import com.minhminhso.biberon.data.VolumeAggregator
import com.minhminhso.biberon.databinding.ActivityChartBinding
import kotlinx.coroutines.launch

class ChartActivity : AppCompatActivity() {

    private lateinit var binding: ActivityChartBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityChartBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.toolbar.setNavigationOnClickListener { finish() }

        val repository = FeedRepository(AppDatabase.get(this).feedDao())
        lifecycleScope.launch {
            repository.observeAll().collect { feeds ->
                val data = VolumeAggregator.dailyVolumes(feeds, 14)
                binding.chart.setData(data)
                val today = data.lastOrNull()
                if (today != null) {
                    binding.textToday.text = getString(
                        R.string.chart_today,
                        today.formula,
                        today.breastMilk,
                        today.pumped
                    )
                }
            }
        }
    }
}
