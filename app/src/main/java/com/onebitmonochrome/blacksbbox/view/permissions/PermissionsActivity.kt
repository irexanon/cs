package com.onebitmonochrome.blacksbbox.view.permissions

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import com.onebitmonochrome.blacksbbox.R
import com.onebitmonochrome.blacksbbox.databinding.ActivityPermissionsBinding
import com.onebitmonochrome.blacksbbox.databinding.ItemPermissionRowBinding
import com.onebitmonochrome.blacksbbox.util.ClonePermissionManager
import com.onebitmonochrome.blacksbbox.util.ClonePermissionManager.Action
import com.onebitmonochrome.blacksbbox.util.ClonePermissionManager.PermissionSummary
import com.onebitmonochrome.blacksbbox.util.ClonePermissionManager.VirtualScope
import com.onebitmonochrome.blacksbbox.util.ExpressiveMotion
import com.onebitmonochrome.blacksbbox.util.inflate
import com.onebitmonochrome.blacksbbox.view.base.BaseActivity
import kotlin.concurrent.thread

class PermissionsActivity : BaseActivity() {

    private val binding: ActivityPermissionsBinding by inflate()
    private var showAutomatic = false
    private var showUnsupported = false
    private var lastSnapshot: ClonePermissionManager.ScanSnapshot? = null

    private val runtimePermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {
            loadPermissions()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(binding.root)
        initToolbar(binding.toolbarLayout.toolbar, R.string.permissions_title, showBack = true)

        val baseBottom = binding.scrollContent.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(binding.permissionsRoot) { _, insets ->
            val nav = insets.getInsets(WindowInsetsCompat.Type.navigationBars())
            binding.scrollContent.updatePadding(bottom = baseBottom + nav.bottom)
            insets
        }
        ViewCompat.requestApplyInsets(binding.permissionsRoot)

        binding.shortcutAppDetails.setOnClickListener {
            ExpressiveMotion.springPop(it, downScale = 0.96f)
            ClonePermissionManager.openAppDetails(this)
        }
        binding.shortcutNotifications.setOnClickListener {
            ExpressiveMotion.springPop(it, downScale = 0.96f)
            ClonePermissionManager.openNotificationSettings(this)
        }
        binding.shortcutAllFiles.setOnClickListener {
            ExpressiveMotion.springPop(it, downScale = 0.96f)
            ClonePermissionManager.openPermissionSettings(this, Manifest.permission.MANAGE_EXTERNAL_STORAGE)
        }
        binding.shortcutOverlay.setOnClickListener {
            ExpressiveMotion.springPop(it, downScale = 0.96f)
            ClonePermissionManager.openPermissionSettings(this, Manifest.permission.SYSTEM_ALERT_WINDOW)
        }

        binding.automaticHeader.setOnClickListener {
            showAutomatic = !showAutomatic
            binding.automaticList.visibility = if (showAutomatic) View.VISIBLE else View.GONE
            binding.automaticChevron.animate().rotation(if (showAutomatic) 180f else 0f).setDuration(200).start()
        }
        binding.unsupportedHeader.setOnClickListener {
            showUnsupported = !showUnsupported
            binding.unsupportedList.visibility = if (showUnsupported) View.VISIBLE else View.GONE
            binding.unsupportedChevron.animate().rotation(if (showUnsupported) 180f else 0f).setDuration(200).start()
        }
    }

    override fun onResume() {
        super.onResume()
        refreshHostShortcuts()
        loadPermissions()
    }

    private fun refreshHostShortcuts() {
        val allFilesOk = ClonePermissionManager.isAllFilesGranted()
        binding.shortcutAllFilesStatus.text = getString(if (allFilesOk) R.string.perm_status_allowed else R.string.perm_status_open)
        binding.shortcutAllFilesStatus.backgroundTintList = ColorStateList.valueOf(
            ContextCompat.getColor(this, if (allFilesOk) R.color.tertiary_container else R.color.secondary_container)
        )
        binding.shortcutAllFilesStatus.setTextColor(
            ContextCompat.getColor(this, if (allFilesOk) R.color.on_tertiary_container else R.color.on_secondary_container)
        )

        val notifOk = ClonePermissionManager.areNotificationsEnabled(this)
        binding.shortcutNotifStatus.text = getString(if (notifOk) R.string.perm_status_allowed else R.string.perm_status_off)
        binding.shortcutNotifStatus.backgroundTintList = ColorStateList.valueOf(
            ContextCompat.getColor(this, if (notifOk) R.color.tertiary_container else R.color.error_container)
        )
        binding.shortcutNotifStatus.setTextColor(
            ContextCompat.getColor(this, if (notifOk) R.color.on_tertiary_container else R.color.on_error_container)
        )
    }

    private fun loadPermissions() {
        if (lastSnapshot == null) {
            binding.heroSubtitle.text = getString(R.string.permissions_scanning)
        }
        thread {
            val snapshot = ClonePermissionManager.scan(this)
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                lastSnapshot = snapshot
                render(snapshot)
            }
        }
    }

    private fun render(snapshot: ClonePermissionManager.ScanSnapshot) {
        val ready = snapshot.readyCount
        val total = snapshot.totalActionable
        binding.heroCount.text = if (total == 0) getString(R.string.perm_all_clear) else getString(R.string.perm_ready_ratio, ready, total)
        binding.heroSubtitle.text = if (snapshot.cloneCount == 0) {
            getString(R.string.perm_no_clones_hint)
        } else {
            getString(R.string.perm_summary_subtitle, snapshot.actionRequired.size, snapshot.cloneCount)
        }
        binding.heroProgress.max = total.coerceAtLeast(1)
        binding.heroProgress.progress = if (total == 0) 1 else ready

        // Actionable (runtime + special)
        val actionable = snapshot.actionable
        binding.actionableSectionTitle.visibility = if (actionable.isEmpty()) View.GONE else View.VISIBLE
        binding.actionableList.visibility = if (actionable.isEmpty()) View.GONE else View.VISIBLE
        populateGroup(binding.actionableList, actionable)

        // Automatic
        val auto = snapshot.automatic
        binding.automaticCard.visibility = if (auto.isEmpty()) View.GONE else View.VISIBLE
        binding.automaticCount.text = auto.size.toString()
        populateGroup(binding.automaticList, auto)

        // Unsupported
        val unsup = snapshot.unsupported
        binding.unsupportedCard.visibility = if (unsup.isEmpty()) View.GONE else View.VISIBLE
        binding.unsupportedCount.text = unsup.size.toString()
        populateGroup(binding.unsupportedList, unsup)

        binding.emptyClonesCard.visibility = if (snapshot.cloneCount == 0) View.VISIBLE else View.GONE
    }

    private fun populateGroup(container: LinearLayout, items: List<PermissionSummary>) {
        container.removeAllViews()
        val inflater = LayoutInflater.from(this)
        items.forEachIndexed { index, summary ->
            val row = ItemPermissionRowBinding.inflate(inflater, container, false)
            val bgRes = when {
                items.size == 1 -> R.drawable.bg_m3e_group_single
                index == 0 -> R.drawable.bg_m3e_group_top
                index == items.lastIndex -> R.drawable.bg_m3e_group_bottom
                else -> R.drawable.bg_m3e_group_middle
            }
            row.root.setBackgroundResource(bgRes)
            if (index < items.lastIndex) {
                (row.root.layoutParams as? LinearLayout.LayoutParams)?.bottomMargin = dp(2)
            }

            row.permTitle.text = summary.label
            val scopeText = when (summary.virtualScope) {
                VirtualScope.SPACE_SCOPED -> getString(R.string.perm_scope_space)
                VirtualScope.HOST_SHARED -> getString(R.string.perm_scope_shared)
                VirtualScope.NOT_SUPPORTED -> getString(R.string.perm_scope_unsupported)
            }
            row.permSubtitle.text = getString(
                R.string.perm_row_subtitle,
                scopeText,
                summary.affectedClones.size
            )

            // Status pill & badge colors
            when {
                summary.granted -> {
                    row.permIconBg.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(this, R.color.tertiary_container))
                    row.permIcon.setImageResource(R.drawable.ic_check_circle)
                    row.permIcon.imageTintList = ColorStateList.valueOf(ContextCompat.getColor(this, R.color.on_tertiary_container))
                    row.permActionBtn.visibility = View.GONE
                    row.permStatusPill.visibility = View.VISIBLE
                    row.permStatusPill.text = getString(R.string.perm_status_allowed)
                    row.permStatusPill.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(this, R.color.tertiary_container))
                    row.permStatusPill.setTextColor(ContextCompat.getColor(this, R.color.on_tertiary_container))
                }
                summary.actionRequired -> {
                    row.permIconBg.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(this, R.color.secondary_container))
                    row.permIcon.setImageResource(R.drawable.ic_warning_amber)
                    row.permIcon.imageTintList = ColorStateList.valueOf(ContextCompat.getColor(this, R.color.on_secondary_container))
                    row.permStatusPill.visibility = View.GONE
                    row.permActionBtn.visibility = View.VISIBLE
                    row.permActionBtn.text = getString(
                        if (summary.action == Action.REQUEST_RUNTIME) R.string.perm_btn_allow
                        else R.string.perm_btn_settings
                    )
                    row.permActionBtn.setOnClickListener { btn ->
                        ExpressiveMotion.springPop(btn, downScale = 0.92f)
                        if (summary.action == Action.REQUEST_RUNTIME) {
                            runtimePermissionLauncher.launch(summary.permission)
                        } else {
                            ClonePermissionManager.openPermissionSettings(this, summary.permission)
                        }
                    }
                }
                else -> {
                    row.permIconBg.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(this, R.color.surface_container_high))
                    row.permIcon.setImageResource(R.drawable.ic_info_circle)
                    row.permIcon.imageTintList = ColorStateList.valueOf(ContextCompat.getColor(this, R.color.secondary_text))
                    row.permActionBtn.visibility = View.GONE
                    row.permStatusPill.visibility = View.VISIBLE
                    row.permStatusPill.text = getString(R.string.perm_status_host_missing)
                    row.permStatusPill.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(this, R.color.surface_container_high))
                    row.permStatusPill.setTextColor(ContextCompat.getColor(this, R.color.secondary_text))
                }
            }

            // Expand affected clones on row click (AppTwin pattern!)
            var expanded = false
            row.permClonesDetail.visibility = View.GONE
            row.root.setOnClickListener {
                expanded = !expanded
                if (expanded) {
                    val cloneLines = summary.affectedClones.joinToString("\n") {
                        "• ${it.appLabel} (${it.groupName})"
                    }
                    row.permClonesDetail.text = "${summary.permission}\n$cloneLines"
                    row.permClonesDetail.visibility = View.VISIBLE
                } else {
                    row.permClonesDetail.visibility = View.GONE
                }
            }
            container.addView(row.root)
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        fun start(context: Context) {
            context.startActivity(Intent(context, PermissionsActivity::class.java))
        }
    }
}
