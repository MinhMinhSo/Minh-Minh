package com.minhminhso.biberon.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.minhminhso.biberon.R
import com.minhminhso.biberon.data.Feed
import com.minhminhso.biberon.data.FeedType
import com.minhminhso.biberon.databinding.ItemFeedBinding
import com.minhminhso.biberon.databinding.ItemHeaderBinding
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class FeedAdapter(
    private val onDelete: (Feed) -> Unit
) : ListAdapter<HistoryRow, RecyclerView.ViewHolder>(DIFF) {

    private val entryDateFormat =
        SimpleDateFormat("EEEE d MMMM yyyy 'à' HH:mm", Locale.getDefault())
    private val dowFormat = SimpleDateFormat("EEE", Locale.getDefault())
    private val dayFormat = SimpleDateFormat("d", Locale.getDefault())
    private val monthFormat = SimpleDateFormat("MMM", Locale.getDefault())

    override fun getItemViewType(position: Int): Int =
        when (getItem(position)) {
            is HistoryRow.Header -> TYPE_HEADER
            is HistoryRow.Entry -> TYPE_ENTRY
        }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        return if (viewType == TYPE_HEADER) {
            HeaderViewHolder(
                ItemHeaderBinding.inflate(LayoutInflater.from(parent.context), parent, false)
            )
        } else {
            EntryViewHolder(
                ItemFeedBinding.inflate(LayoutInflater.from(parent.context), parent, false)
            )
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val row = getItem(position)) {
            is HistoryRow.Header -> (holder as HeaderViewHolder).bind(row)
            is HistoryRow.Entry -> (holder as EntryViewHolder).bind(row.feed)
        }
    }

    inner class HeaderViewHolder(
        private val binding: ItemHeaderBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(header: HistoryRow.Header) {
            val date = Date(header.dayStart)
            binding.textDow.text = dowFormat.format(date)
            binding.textDayNum.text = dayFormat.format(date)
            binding.textMon.text = monthFormat.format(date)
            binding.textSummary.text = header.summary
        }
    }

    inner class EntryViewHolder(
        private val binding: ItemFeedBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(feed: Feed) {
            val context = binding.root.context
            binding.textAmount.text = when (feed.type) {
                FeedType.DIAPER -> feed.amountMl.toString()
                FeedType.SLEEP, FeedType.NURSING ->
                    com.minhminhso.biberon.data.Formats.duration(feed.amountMl)
                FeedType.TEMPERATURE ->
                    com.minhminhso.biberon.data.Formats.temperature(feed.amountMl)
                FeedType.WEIGHT -> com.minhminhso.biberon.data.Formats.weight(feed.amountMl)
                FeedType.HEIGHT -> com.minhminhso.biberon.data.Formats.height(feed.amountMl)
                FeedType.MEDICATION -> if (feed.amountMl > 0) "${feed.amountMl} ml" else ""
                else -> "${feed.amountMl} ml"
            }
            binding.textType.text = context.getString(feed.type.labelRes())
            binding.textType.setTextColor(
                ContextCompat.getColor(
                    context,
                    when (feed.type) {
                        FeedType.FORMULA -> R.color.type_text_formula
                        FeedType.BREAST_MILK -> R.color.type_text_breast
                        FeedType.PUMPED -> R.color.type_text_pumped
                        FeedType.DIAPER -> R.color.type_text_diaper
                        FeedType.SLEEP -> R.color.type_text_sleep
                        FeedType.NURSING -> R.color.type_text_nursing
                        FeedType.MEDICATION -> R.color.type_text_medication
                        FeedType.TEMPERATURE -> R.color.type_text_temperature
                        FeedType.WEIGHT -> R.color.type_text_weight
                        FeedType.HEIGHT -> R.color.type_text_height
                    }
                )
            )
            binding.textTime.text = entryDateFormat.format(Date(feed.timestamp))
            if (feed.note.isBlank()) {
                binding.textNote.visibility = View.GONE
            } else {
                binding.textNote.visibility = View.VISIBLE
                binding.textNote.text = feed.note
            }
            binding.root.setOnLongClickListener {
                onDelete(feed)
                true
            }
        }
    }

    companion object {
        private const val TYPE_HEADER = 0
        private const val TYPE_ENTRY = 1

        private val DIFF = object : DiffUtil.ItemCallback<HistoryRow>() {
            override fun areItemsTheSame(oldItem: HistoryRow, newItem: HistoryRow): Boolean {
                return when {
                    oldItem is HistoryRow.Header && newItem is HistoryRow.Header ->
                        oldItem.dayStart == newItem.dayStart
                    oldItem is HistoryRow.Entry && newItem is HistoryRow.Entry ->
                        oldItem.feed.uuid == newItem.feed.uuid
                    else -> false
                }
            }

            override fun areContentsTheSame(oldItem: HistoryRow, newItem: HistoryRow): Boolean =
                oldItem == newItem
        }
    }
}
