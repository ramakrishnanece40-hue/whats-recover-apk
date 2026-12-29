package com.whatsrecover.app.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.whatsrecover.app.R
import com.whatsrecover.app.data.RecoveredMessage
import com.whatsrecover.app.databinding.ItemRecoveredMessageBinding
import com.whatsrecover.app.util.TimeFormatters

class MessageTimelineAdapter(
    private val onCopy: (RecoveredMessage) -> Unit
) : ListAdapter<RecoveredMessage, MessageTimelineAdapter.ViewHolder>(DIFF_CALLBACK) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemRecoveredMessageBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return ViewHolder(binding, onCopy)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    class ViewHolder(
        private val binding: ItemRecoveredMessageBinding,
        private val onCopy: (RecoveredMessage) -> Unit
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(item: RecoveredMessage) {
            val ctx = binding.root.context
            binding.tvSenderName.text = item.senderName
            binding.tvMessageText.text = item.messageText

            if (item.isDeleted) {
                binding.tvDeletedPill.visibility = View.VISIBLE
                binding.cardBubble.setCardBackgroundColor(ContextCompat.getColor(ctx, R.color.deleted_bg))
                binding.cardBubble.strokeColor = ContextCompat.getColor(ctx, R.color.deleted_border)
                val deletedAtText = item.deletedAt?.let { TimeFormatters.formatDetailed(it) }
                binding.tvTime.text = if (deletedAtText != null) {
                    "${TimeFormatters.formatDetailed(item.msgTimestamp)}  •  Deleted $deletedAtText"
                } else {
                    TimeFormatters.formatDetailed(item.msgTimestamp)
                }
            } else {
                binding.tvDeletedPill.visibility = View.GONE
                binding.cardBubble.setCardBackgroundColor(ContextCompat.getColor(ctx, R.color.bubble_normal_bg))
                binding.cardBubble.strokeColor = ContextCompat.getColor(ctx, R.color.bubble_border)
                binding.tvTime.text = TimeFormatters.formatDetailed(item.msgTimestamp)
            }

            binding.btnCopy.setOnClickListener { onCopy(item) }
        }
    }

    companion object {
        private val DIFF_CALLBACK = object : DiffUtil.ItemCallback<RecoveredMessage>() {
            override fun areItemsTheSame(oldItem: RecoveredMessage, newItem: RecoveredMessage): Boolean {
                return oldItem.id == newItem.id
            }

            override fun areContentsTheSame(oldItem: RecoveredMessage, newItem: RecoveredMessage): Boolean {
                return oldItem == newItem
            }
        }
    }
}
