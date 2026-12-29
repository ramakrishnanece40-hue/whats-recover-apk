package com.whatsrecover.app.ui

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.whatsrecover.app.data.RecoveredMessage
import com.whatsrecover.app.databinding.ItemDeletedFeedBinding
import com.whatsrecover.app.util.TimeFormatters

class DeletedFeedAdapter(
    private val onOpenChat: (RecoveredMessage) -> Unit,
    private val onCopy: (RecoveredMessage) -> Unit
) : ListAdapter<RecoveredMessage, DeletedFeedAdapter.ViewHolder>(DIFF_CALLBACK) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemDeletedFeedBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return ViewHolder(binding, onOpenChat, onCopy)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    class ViewHolder(
        private val binding: ItemDeletedFeedBinding,
        private val onOpenChat: (RecoveredMessage) -> Unit,
        private val onCopy: (RecoveredMessage) -> Unit
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(item: RecoveredMessage) {
            val header = if (item.isGroup && item.senderName != item.chatTitle) {
                "${item.chatTitle} • ${item.senderName}"
            } else {
                item.chatTitle
            }
            binding.tvChatAndSender.text = header
            binding.tvAppBadge.text = item.appLabel
            binding.tvMessageText.text = item.messageText

            val sentStr = TimeFormatters.formatShort(item.msgTimestamp)
            val deletedStr = item.deletedAt?.let { TimeFormatters.formatShort(it) }
            binding.tvTime.text = if (deletedStr != null) {
                "Sent $sentStr • Deleted $deletedStr"
            } else {
                "Sent $sentStr"
            }

            binding.btnCopy.setOnClickListener { onCopy(item) }
            binding.root.setOnClickListener { onOpenChat(item) }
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
