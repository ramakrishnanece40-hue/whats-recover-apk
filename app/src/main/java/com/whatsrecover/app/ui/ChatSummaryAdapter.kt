package com.whatsrecover.app.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.whatsrecover.app.R
import com.whatsrecover.app.data.ChatSummary
import com.whatsrecover.app.databinding.ItemChatSummaryBinding
import com.whatsrecover.app.util.TimeFormatters

class ChatSummaryAdapter(
    private val onClick: (ChatSummary) -> Unit
) : ListAdapter<ChatSummary, ChatSummaryAdapter.ViewHolder>(DIFF_CALLBACK) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemChatSummaryBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return ViewHolder(binding, onClick)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    class ViewHolder(
        private val binding: ItemChatSummaryBinding,
        private val onClick: (ChatSummary) -> Unit
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(item: ChatSummary) {
            val ctx = binding.root.context
            binding.tvChatTitle.text = item.chatTitle
            binding.tvAvatar.text = item.chatTitle.firstOrNull()?.uppercaseChar()?.toString() ?: "?"
            binding.tvTimestamp.text = TimeFormatters.formatShort(item.lastTimestamp)
            binding.tvAppBadge.text = item.appLabel
            binding.tvTotalCount.text = ctx.getString(R.string.msg_count_label, item.totalCount)

            val previewPrefix = if (item.isGroup && item.lastSenderName != item.chatTitle) {
                "${item.lastSenderName}: "
            } else {
                ""
            }
            binding.tvLastMessage.text = previewPrefix + item.lastMessageText
            binding.tvLastMessage.setTextColor(
                ContextCompat.getColor(
                    ctx,
                    if (item.lastMessageDeleted) R.color.deleted_fg else R.color.text_secondary
                )
            )

            if (item.deletedCount > 0) {
                binding.tvDeletedBadge.visibility = View.VISIBLE
                binding.tvDeletedBadge.text = ctx.getString(R.string.badge_deleted_count, item.deletedCount)
            } else {
                binding.tvDeletedBadge.visibility = View.GONE
            }

            binding.root.setOnClickListener { onClick(item) }
        }
    }

    companion object {
        private val DIFF_CALLBACK = object : DiffUtil.ItemCallback<ChatSummary>() {
            override fun areItemsTheSame(oldItem: ChatSummary, newItem: ChatSummary): Boolean {
                return oldItem.packageName == newItem.packageName && oldItem.chatTitle == newItem.chatTitle
            }

            override fun areContentsTheSame(oldItem: ChatSummary, newItem: ChatSummary): Boolean {
                return oldItem == newItem
            }
        }
    }
}
