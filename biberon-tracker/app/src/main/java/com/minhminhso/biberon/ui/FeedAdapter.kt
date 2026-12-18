package com.minhminhso.biberon.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.minhminhso.biberon.data.Feed
import com.minhminhso.biberon.databinding.ItemFeedBinding
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class FeedAdapter(
    private val onDelete: (Feed) -> Unit
) : ListAdapter<Feed, FeedAdapter.FeedViewHolder>(DIFF) {

    private val dateFormat = SimpleDateFormat("EEEE d MMMM yyyy 'à' HH:mm", Locale.getDefault())

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): FeedViewHolder {
        val binding = ItemFeedBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return FeedViewHolder(binding)
    }

    override fun onBindViewHolder(holder: FeedViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class FeedViewHolder(
        private val binding: ItemFeedBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(feed: Feed) {
            binding.textAmount.text = "${feed.amountMl} ml"
            binding.textTime.text = dateFormat.format(Date(feed.timestamp))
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
        private val DIFF = object : DiffUtil.ItemCallback<Feed>() {
            override fun areItemsTheSame(oldItem: Feed, newItem: Feed): Boolean =
                oldItem.id == newItem.id

            override fun areContentsTheSame(oldItem: Feed, newItem: Feed): Boolean =
                oldItem == newItem
        }
    }
}
