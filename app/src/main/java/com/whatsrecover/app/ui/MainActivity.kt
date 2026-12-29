package com.whatsrecover.app.ui

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.recyclerview.widget.LinearLayoutManager
import com.whatsrecover.app.R
import com.whatsrecover.app.data.MessageDbHelper
import com.whatsrecover.app.data.RecoveredMessage
import com.whatsrecover.app.databinding.ActivityMainBinding
import com.whatsrecover.app.service.WhatsAppNotificationParser
import com.whatsrecover.app.util.AppPrefs
import com.whatsrecover.app.util.NotificationHelper

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var db: MessageDbHelper
    private lateinit var chatAdapter: ChatSummaryAdapter
    private lateinit var deletedAdapter: DeletedFeedAdapter

    private var currentTab: Tab = Tab.CHATS
    private var packageFilter: String? = null
    private var searchQuery: String = ""

    private enum class Tab {
        CHATS, DELETED, GUIDE
    }

    private val requestPostNotificationLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {
            updateStatusBanner()
        }

    private val dataListener = MessageDbHelper.OnDataChangedListener {
        runOnUiThread { refreshCurrentView() }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applySystemBarInsets()

        db = MessageDbHelper.getInstance(this)

        setupToolbar()
        setupStatusCard()
        setupFiltersAndSearch()
        setupRecyclerViews()
        setupGuideControls()
        setupBottomNavigation()

        refreshCurrentView()
    }

    override fun onStart() {
        super.onStart()
        db.addListener(dataListener)
    }

    override fun onStop() {
        super.onStop()
        db.removeListener(dataListener)
    }

    override fun onResume() {
        super.onResume()
        updateStatusBanner()
        refreshCurrentView()
    }

    private fun applySystemBarInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { _, windowInsets ->
            val bars = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars())
            binding.toolbar.updatePadding(top = bars.top)
            binding.bottomNav.updatePadding(bottom = bars.bottom)
            windowInsets
        }
    }

    private fun setupToolbar() {
        binding.toolbar.setOnMenuItemClickListener { item ->
            if (item.itemId == R.id.action_clear_all) {
                confirmClearAll()
                true
            } else {
                false
            }
        }
    }

    private fun setupStatusCard() {
        binding.btnEnableAccess.setOnClickListener {
            NotificationHelper.openNotificationListenerSettings(this)
        }
        binding.btnEnableAlerts.setOnClickListener {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                requestPostNotificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    private fun setupFiltersAndSearch() {
        binding.etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                searchQuery = s?.toString()?.trim().orEmpty()
                refreshListOnly()
            }

            override fun afterTextChanged(s: Editable?) = Unit
        })

        binding.chipGroupFilter.setOnCheckedStateChangeListener { _, checkedIds ->
            val checkedId = checkedIds.firstOrNull() ?: R.id.chipAll
            packageFilter = when (checkedId) {
                R.id.chipWa -> RecoveredMessage.PACKAGE_WHATSAPP
                R.id.chipWaBusiness -> RecoveredMessage.PACKAGE_WA_BUSINESS
                else -> null
            }
            refreshListOnly()
        }
    }

    private fun setupRecyclerViews() {
        chatAdapter = ChatSummaryAdapter { chat ->
            openChatDetail(chat.packageName, chat.chatTitle)
        }
        deletedAdapter = DeletedFeedAdapter(
            onOpenChat = { msg -> openChatDetail(msg.packageName, msg.chatTitle) },
            onCopy = { msg -> copyToClipboard(msg.messageText) }
        )
        binding.recyclerView.layoutManager = LinearLayoutManager(this)
        binding.recyclerView.adapter = chatAdapter
    }

    private fun setupGuideControls() {
        binding.switchAlertOnDelete.isChecked = AppPrefs.isAlertOnDeleteEnabled(this)
        binding.switchAlertOnDelete.setOnCheckedChangeListener { _, isChecked ->
            AppPrefs.setAlertOnDeleteEnabled(this, isChecked)
            if (isChecked && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                !NotificationHelper.hasPostNotificationPermission(this)
            ) {
                requestPostNotificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        binding.switchCaptureBusiness.isChecked = AppPrefs.isCaptureBusinessEnabled(this)
        binding.switchCaptureBusiness.setOnCheckedChangeListener { _, isChecked ->
            AppPrefs.setCaptureBusinessEnabled(this, isChecked)
        }

        binding.btnOpenAppInfo.setOnClickListener {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", packageName, null)
            }
            startActivity(intent)
        }

        binding.btnRunDemo.setOnClickListener {
            runDemoRecoveryTest()
        }
    }

    private fun setupBottomNavigation() {
        binding.bottomNav.setOnItemSelectedListener { item ->
            currentTab = when (item.itemId) {
                R.id.nav_deleted -> Tab.DELETED
                R.id.nav_guide -> Tab.GUIDE
                else -> Tab.CHATS
            }
            refreshCurrentView()
            true
        }
    }

    private fun updateStatusBanner() {
        val listenerEnabled = NotificationHelper.isNotificationListenerEnabled(this)
        val alertPermNeeded = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            AppPrefs.isAlertOnDeleteEnabled(this) &&
            !NotificationHelper.hasPostNotificationPermission(this)

        if (listenerEnabled) {
            binding.cardStatus.setCardBackgroundColor(ContextCompat.getColor(this, R.color.status_ok_bg))
            binding.cardStatus.strokeColor = ContextCompat.getColor(this, R.color.brand_primary)
            binding.ivStatusIcon.setImageResource(R.drawable.ic_check_circle)
            binding.tvStatusTitle.text = getString(R.string.status_active_title)
            binding.tvStatusSubtitle.text = getString(R.string.status_active_subtitle)
            binding.btnEnableAccess.visibility = View.GONE
        } else {
            binding.cardStatus.setCardBackgroundColor(ContextCompat.getColor(this, R.color.status_warn_bg))
            binding.cardStatus.strokeColor = ContextCompat.getColor(this, R.color.status_warn_fg)
            binding.ivStatusIcon.setImageResource(R.drawable.ic_warning)
            binding.tvStatusTitle.text = getString(R.string.status_inactive_title)
            binding.tvStatusSubtitle.text = getString(R.string.status_inactive_subtitle)
            binding.btnEnableAccess.visibility = View.VISIBLE
        }

        binding.btnEnableAlerts.visibility = if (alertPermNeeded) View.VISIBLE else View.GONE
    }

    private fun refreshCurrentView() {
        when (currentTab) {
            Tab.CHATS, Tab.DELETED -> {
                binding.listSection.visibility = View.VISIBLE
                binding.guideSection.visibility = View.GONE
                refreshListOnly()
            }

            Tab.GUIDE -> {
                binding.listSection.visibility = View.GONE
                binding.guideSection.visibility = View.VISIBLE
            }
        }
        updateToolbarSubtitle()
    }

    private fun refreshListOnly() {
        when (currentTab) {
            Tab.CHATS -> {
                if (binding.recyclerView.adapter !== chatAdapter) {
                    binding.recyclerView.adapter = chatAdapter
                }
                val chats = db.getChatSummaries(packageFilter, searchQuery)
                chatAdapter.submitList(chats)
                toggleEmptyState(
                    isEmpty = chats.isEmpty(),
                    titleRes = R.string.empty_chats_title,
                    subtitleRes = R.string.empty_chats_subtitle
                )
            }

            Tab.DELETED -> {
                if (binding.recyclerView.adapter !== deletedAdapter) {
                    binding.recyclerView.adapter = deletedAdapter
                }
                val deleted = db.getDeletedMessages(packageFilter, searchQuery)
                deletedAdapter.submitList(deleted)
                toggleEmptyState(
                    isEmpty = deleted.isEmpty(),
                    titleRes = R.string.empty_deleted_title,
                    subtitleRes = R.string.empty_deleted_subtitle
                )
            }

            Tab.GUIDE -> Unit
        }
        updateToolbarSubtitle()
    }

    private fun updateToolbarSubtitle() {
        val (total, deleted) = db.getCounts()
        binding.toolbar.subtitle = "$total saved • $deleted deleted caught"
    }

    private fun toggleEmptyState(isEmpty: Boolean, titleRes: Int, subtitleRes: Int) {
        if (isEmpty) {
            binding.emptyState.visibility = View.VISIBLE
            binding.recyclerView.visibility = View.GONE
            binding.tvEmptyTitle.setText(titleRes)
            binding.tvEmptySubtitle.setText(subtitleRes)
        } else {
            binding.emptyState.visibility = View.GONE
            binding.recyclerView.visibility = View.VISIBLE
        }
    }

    private fun openChatDetail(packageName: String, chatTitle: String) {
        val intent = Intent(this, ChatDetailActivity::class.java).apply {
            putExtra(ChatDetailActivity.EXTRA_PACKAGE_NAME, packageName)
            putExtra(ChatDetailActivity.EXTRA_CHAT_TITLE, chatTitle)
        }
        startActivity(intent)
    }

    private fun copyToClipboard(text: String) {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("WhatsRecover Message", text))
        Toast.makeText(this, R.string.copied_toast, Toast.LENGTH_SHORT).show()
    }

    private fun confirmClearAll() {
        AlertDialog.Builder(this)
            .setTitle(R.string.confirm_clear_title)
            .setMessage(R.string.confirm_clear_body)
            .setNegativeButton(R.string.btn_cancel, null)
            .setPositiveButton(R.string.btn_delete) { _, _ ->
                db.clearAll()
                refreshCurrentView()
            }
            .show()
    }

    private fun runDemoRecoveryTest() {
        val now = System.currentTimeMillis()
        val demoSender = "Demo Contact"
        val demoText = "Hey! Meet me at 6 PM near the main gate (demo deleted message)."
        db.insertMessage(
            RecoveredMessage(
                packageName = RecoveredMessage.PACKAGE_WHATSAPP,
                chatTitle = demoSender,
                senderName = demoSender,
                messageText = demoText,
                isGroup = false,
                isDeleted = false,
                msgTimestamp = now - 5_000L,
                capturedAt = now - 5_000L,
                deletedAt = null,
                dedupKey = WhatsAppNotificationParser.buildDedupKey(
                    RecoveredMessage.PACKAGE_WHATSAPP,
                    demoSender,
                    demoSender,
                    demoText,
                    now - 5_000L
                )
            )
        )
        val recovered = db.markLatestAsDeleted(
            packageName = RecoveredMessage.PACKAGE_WHATSAPP,
            chatTitle = demoSender,
            senderHint = demoSender,
            deletedAt = now
        )
        if (recovered != null) {
            NotificationHelper.showDeletedAlert(this, recovered)
        }
        Toast.makeText(this, R.string.demo_toast, Toast.LENGTH_LONG).show()
        binding.bottomNav.selectedItemId = R.id.nav_deleted
    }
}
