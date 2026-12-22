package com.minhminhso.biberon.ui

import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.minhminhso.biberon.R
import com.minhminhso.biberon.data.AppDatabase
import com.minhminhso.biberon.data.CsvHelper
import com.minhminhso.biberon.data.FeedRepository
import com.minhminhso.biberon.data.FeedType
import com.minhminhso.biberon.data.Formats
import com.minhminhso.biberon.sync.SyncManager
import com.minhminhso.biberon.databinding.ActivityImportPreviewBinding
import com.minhminhso.biberon.databinding.ItemImportRowBinding
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class PreviewRow(val feed: CsvHelper.ParsedFeed) {
    var type: FeedType? = feed.type
    var excluded: Boolean = false
}

object ImportPreviewHolder {
    var rows: List<PreviewRow> = emptyList()
}

class ImportPreviewActivity : AppCompatActivity() {

    private lateinit var binding: ActivityImportPreviewBinding
    private lateinit var repository: FeedRepository
    private val dateFormat = SimpleDateFormat("EEE d MMM HH:mm", Locale.getDefault())

    private val rows get() = ImportPreviewHolder.rows

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityImportPreviewBinding.inflate(layoutInflater)
        setContentView(binding.root)
        repository = FeedRepository(AppDatabase.get(this).feedDao())

        binding.toolbar.setNavigationOnClickListener { finish() }
        binding.recycler.layoutManager = LinearLayoutManager(this)
        binding.recycler.adapter = RowsAdapter()

        binding.allFormula.setOnClickListener { applyAll(FeedType.FORMULA) }
        binding.allBreast.setOnClickListener { applyAll(FeedType.BREAST_MILK) }
        binding.allPumped.setOnClickListener { applyAll(FeedType.PUMPED) }
        binding.allNursing.setOnClickListener { applyAll(FeedType.NURSING) }
        binding.allDiaper.setOnClickListener { applyAll(FeedType.DIAPER) }
        binding.allSleep.setOnClickListener { applyAll(FeedType.SLEEP) }
        binding.allMedication.setOnClickListener { applyAll(FeedType.MEDICATION) }
        binding.allInclude.setOnClickListener {
            rows.forEach { it.excluded = false }
            refresh()
        }

        binding.btnImport.setOnClickListener { importSelected() }
        refresh()
    }

    private fun applyAll(type: FeedType) {
        rows.forEach { it.type = type; it.excluded = false }
        refresh()
    }

    private fun selectedCount() = rows.count { !it.excluded }

    private fun refresh() {
        binding.recycler.adapter?.notifyDataSetChanged()
        binding.btnImport.text = getString(R.string.import_selected, selectedCount())
    }

    private fun showTypeDialog(position: Int) {
        val row = rows[position]
        val types = listOf(
            FeedType.FORMULA,
            FeedType.BREAST_MILK,
            FeedType.PUMPED,
            FeedType.NURSING,
            FeedType.DIAPER,
            FeedType.SLEEP,
            FeedType.MEDICATION
        )
        val labels = types.map { "${typeEmoji(it)} ${getString(it.labelRes())}" } +
            listOf(getString(R.string.import_exclude))
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.import_row_type_title)
            .setItems(labels.toTypedArray()) { _, which ->
                if (which < types.size) {
                    row.type = types[which]
                    row.excluded = false
                } else {
                    row.excluded = true
                }
                refresh()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun typeEmoji(type: FeedType): String = when (type) {
        FeedType.FORMULA -> "🍼"
        FeedType.BREAST_MILK, FeedType.NURSING -> "🤱"
        FeedType.PUMPED -> "💧"
        FeedType.DIAPER -> "🧷"
        FeedType.SLEEP -> "😴"
        FeedType.MEDICATION -> "💊"
        else -> "•"
    }

    private fun amountText(type: FeedType?, amountMl: Int): String = when (type) {
        FeedType.SLEEP, FeedType.NURSING -> Formats.duration(amountMl)
        FeedType.TEMPERATURE -> Formats.temperature(amountMl)
        FeedType.WEIGHT -> Formats.weight(amountMl)
        FeedType.HEIGHT -> Formats.height(amountMl)
        FeedType.MEDICATION -> if (amountMl > 0) "$amountMl ml" else ""
        null -> "$amountMl"
        else -> "$amountMl ml"
    }

    private fun importSelected() {
        val selected = rows.filter { !it.excluded }
        if (selected.isEmpty()) {
            Toast.makeText(this, R.string.import_empty, Toast.LENGTH_LONG).show()
            return
        }
        val parsed = selected.map {
            CsvHelper.ParsedFeed(it.feed.timestamp, it.feed.amountMl, it.feed.note, it.type)
        }
        lifecycleScope.launch {
            val added = repository.importAll(parsed, FeedType.FORMULA, SyncManager.userEmail() ?: "")
            Toast.makeText(this@ImportPreviewActivity, getString(R.string.import_done, added), Toast.LENGTH_LONG).show()
            finish()
        }
    }

    private inner class RowsAdapter : RecyclerView.Adapter<RowViewHolder>() {

        override fun onCreateViewHolder(parent: android.view.ViewGroup, viewType: Int) =
            RowViewHolder(ItemImportRowBinding.inflate(layoutInflater, parent, false))

        override fun getItemCount() = rows.size

        override fun onBindViewHolder(holder: RowViewHolder, position: Int) =
            holder.bind(rows[position])
    }

    private inner class RowViewHolder(
        private val itemBinding: ItemImportRowBinding
    ) : RecyclerView.ViewHolder(itemBinding.root) {

        fun bind(row: PreviewRow) {
            val type = row.type
            itemBinding.textDate.text = dateFormat.format(Date(row.feed.timestamp))
            itemBinding.textAmount.text = amountText(type, row.feed.amountMl)
            if (row.feed.note.isBlank()) {
                itemBinding.textDetail.visibility = View.GONE
            } else {
                itemBinding.textDetail.visibility = View.VISIBLE
                itemBinding.textDetail.text = row.feed.note
            }
            itemBinding.chipType.text = if (type != null) {
                "${typeEmoji(type)} ${getString(type.labelRes())}"
            } else {
                getString(R.string.import_type_unknown)
            }
            itemBinding.root.alpha = if (row.excluded) 0.35f else 1f
            itemBinding.chipType.setOnClickListener {
                val position = bindingAdapterPosition
                if (position != RecyclerView.NO_POSITION) showTypeDialog(position)
            }
            itemBinding.root.setOnClickListener {
                val position = bindingAdapterPosition
                if (position != RecyclerView.NO_POSITION) {
                    rows[position].excluded = !rows[position].excluded
                    refresh()
                }
            }
        }
    }
}
