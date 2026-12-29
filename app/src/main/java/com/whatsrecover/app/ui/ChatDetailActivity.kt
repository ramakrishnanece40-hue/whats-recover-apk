package com.whatsrecover.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.recyclerview.widget.LinearLayoutManager
import com.whatsrecover.app.R
import com.whatsrecover.app.data.MessageDbHelper
import com.whatsrecover.app.data.RecoveredMessage
import com.whatsrecover.app.databinding.ActivityChatDetailBinding

class ChatDetailActivity : AppCompatActivity() {

    private lateinit var binding: ActivityChatDetailBinding
    private lateinit var db: MessageDbHelper
    private lateinit var adapter: MessageTimelineAdapter

    private var packageNameArg: String = RecoveredMessage.PACKAGE_WHATSAPP
    private var chatTitleArg: String = ""

    private val dataListener = MessageDbHelper.OnDataChangedListener {
        runOnUiThread { loadMessages() }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityChatDetailBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val baseBottomPad = binding.recyclerMessages.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { _, windowInsets ->
            val bars = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars())
            binding.toolbar.updatePadding(top = bars.top)
            binding.recyclerMessages.updatePadding(bottom = baseBottomPad + bars.bottom)
            windowInsets
        }

        packageNameArg = intent.getStringExtra(EXTRA_PACKAGE_NAME) ?: RecoveredMessage.PACKAGE_WHATSAPP
        chatTitleArg = intent.getStringExtra(EXTRA_CHAT_TITLE) ?: ""

        db = MessageDbHelper.getInstance(this)
        adapter = MessageTimelineAdapter { msg -> copyToClipboard(msg.messageText) }

        binding.toolbar.title = chatTitleArg
        binding.toolbar.setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material)
        binding.toolbar.setNavigationOnClickListener { finish() }
        binding.toolbar.setOnMenuItemClickListener { menuItem ->
            if (menuItem.itemId == R.id.action_delete_chat) {
                confirmDeleteChat()
                true
            } else {
                false
            }
        }

        val lm = LinearLayoutManager(this).apply {
            stackFromEnd = true
        }
        binding.recyclerMessages.layoutManager = lm
        binding.recyclerMessages.adapter = adapter

        loadMessages()
    }

    override fun onStart() {
        super.onStart()
        db.addListener(dataListener)
    }

    override fun onStop() {
        super.onStop()
        db.removeListener(dataListener)
    }

    private fun loadMessages() {
        val messages = db.getMessagesForChat(packageNameArg, chatTitleArg)
        adapter.submitList(messages) {
            if (messages.isNotEmpty()) {
                binding.recyclerMessages.scrollToPosition(messages.size - 1)
            }
        }
        val deletedCount = messages.count { it.isDeleted }
        val appLabel = if (packageNameArg == RecoveredMessage.PACKAGE_WA_BUSINESS) "WA Business" else "WhatsApp"
        binding.toolbar.subtitle = if (deletedCount > 0) {
            "$appLabel • ${messages.size} messages ($deletedCount deleted)"
        } else {
            "$appLabel • ${messages.size} messages"
        }
    }

    private fun copyToClipboard(text: String) {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("WhatsRecover Message", text))
        Toast.makeText(this, R.string.copied_toast, Toast.LENGTH_SHORT).show()
    }

    private fun confirmDeleteChat() {
        AlertDialog.Builder(this)
            .setTitle(R.string.confirm_delete_chat_title)
            .setMessage(getString(R.string.confirm_delete_chat_body, chatTitleArg))
            .setNegativeButton(R.string.btn_cancel, null)
            .setPositiveButton(R.string.btn_delete) { _, _ ->
                db.deleteChat(packageNameArg, chatTitleArg)
                finish()
            }
            .show()
    }

    companion object {
        const val EXTRA_PACKAGE_NAME = "extra_package_name"
        const val EXTRA_CHAT_TITLE = "extra_chat_title"
    }
}
