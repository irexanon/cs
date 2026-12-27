package com.onebitmonochrome.blacksbbox.view.space

import android.accounts.Account
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.onebitmonochrome.blacksbbox.R
import com.onebitmonochrome.blacksbbox.data.CloneStore
import com.onebitmonochrome.blacksbbox.databinding.ActivitySpaceDetailsBinding
import com.onebitmonochrome.blacksbbox.databinding.ItemM3eSettingRowBinding
import com.onebitmonochrome.blacksbbox.util.ExpressiveMotion
import com.onebitmonochrome.blacksbbox.util.ExpressiveSheet
import com.onebitmonochrome.blacksbbox.util.OperationJournal
import com.onebitmonochrome.blacksbbox.util.ShortcutReconciler
import com.onebitmonochrome.blacksbbox.util.SpaceArchiveManager
import com.onebitmonochrome.blacksbbox.util.SpacePermissionPolicyStore
import com.onebitmonochrome.blacksbbox.util.inflate
import com.onebitmonochrome.blacksbbox.util.toast
import com.onebitmonochrome.blacksbbox.view.base.LoadingActivity
import com.onebitmonochrome.blacksbbox.view.permissions.PermissionsActivity
import top.niunaijun.blackbox.BlackBoxCore
import top.niunaijun.blackbox.fake.frameworks.BAccountManager
import java.text.DateFormat
import java.util.Date
import kotlin.concurrent.thread

/**
 * Ported from AppTwin's SpaceDetailsScreen, styled in Pixel Material 3 Expressive.
 * Manages per-space storage usage, clear clone data, per-clone permission overrides,
 * AccountManager accounts, and SHA-256 verified ZIP backups.
 */
class SpaceDetailsActivity : LoadingActivity() {

    private val binding: ActivitySpaceDetailsBinding by inflate()

    private enum class Section { STORAGE, PERMS, ACCOUNTS, BACKUPS }
    private var currentSection = Section.STORAGE
    private var groupId: Long = -1L

    private data class CloneStorage(val clone: CloneStore.Clone, val label: String, val bytes: Long)
    private data class AccountItem(val userId: Int, val account: Account, val cloneLabel: String)

    private var storageRows: List<CloneStorage> = emptyList()
    private var accountRows: List<AccountItem> = emptyList()
    private var backupRows: List<SpaceArchiveManager.BackupRecord> = emptyList()
    private var pendingExportRecord: SpaceArchiveManager.BackupRecord? = null

    private val exportZipLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        val record = pendingExportRecord ?: return@registerForActivityResult
        pendingExportRecord = null
        if (uri == null) return@registerForActivityResult
        thread {
            val ok = SpaceArchiveManager.exportBackupToUri(this, record, uri)
            runOnUiThread {
                toast(if (ok) R.string.backup_export_success else R.string.backup_export_failed)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(binding.root)
        groupId = intent.getLongExtra(EXTRA_GROUP_ID, -1L)
        if (groupId <= 0L) {
            groupId = CloneStore.groups().firstOrNull()?.id ?: run { finish(); return }
        }
        initToolbar(binding.toolbarLayout.toolbar, R.string.space_details_title, showBack = true)

        val baseBottom = binding.scrollContent.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(binding.spaceDetailsRoot) { _, insets ->
            val nav = insets.getInsets(WindowInsetsCompat.Type.navigationBars())
            binding.scrollContent.updatePadding(bottom = baseBottom + nav.bottom)
            insets
        }
        ViewCompat.requestApplyInsets(binding.spaceDetailsRoot)

        binding.tabStorage.setOnClickListener { switchSection(Section.STORAGE) }
        binding.tabPerms.setOnClickListener { switchSection(Section.PERMS) }
        binding.tabAccounts.setOnClickListener { switchSection(Section.ACCOUNTS) }
        binding.tabBackups.setOnClickListener { switchSection(Section.BACKUPS) }

        binding.btnRenameSpace.setOnClickListener { promptRenameSpace() }
        binding.btnClearSpace.setOnClickListener { confirmClearSpaceData() }
        binding.btnDeleteSpace.setOnClickListener { confirmDeleteSpace() }

        switchSection(Section.STORAGE)
    }

    override fun onResume() {
        super.onResume()
        refreshAll()
    }

    private fun currentGroup(): CloneStore.Group? = CloneStore.groups().firstOrNull { it.id == groupId }

    private fun refreshAll() {
        val group = currentGroup() ?: run { finish(); return }
        val clones = CloneStore.groupClones(group.id).filterNot { CloneStore.isHelper(it.packageName) }
        binding.heroSpaceName.text = group.name
        val gmsText = when (group.gmsEnabled) {
            true -> "GMS ON"
            false -> "GMS OFF"
            null -> "GMS default"
        }
        binding.heroSpaceMeta.text = getString(R.string.space_hero_meta, clones.size, gmsText)

        thread {
            val pm = packageManager
            val sRows = clones.map { c ->
                val label = c.label?.takeIf { it.isNotBlank() }
                    ?: runCatching { pm.getApplicationLabel(pm.getApplicationInfo(c.packageName, 0)).toString() }
                        .getOrDefault(c.packageName)
                val bytes = SpaceArchiveManager.calculateCloneBytes(c.userId, c.packageName)
                CloneStorage(c, label, bytes)
            }.sortedByDescending { it.bytes }

            val accList = ArrayList<AccountItem>()
            val seenUsers = HashSet<Int>()
            for (row in sRows) {
                if (!seenUsers.add(row.clone.userId)) continue
                val accounts = runCatching {
                    BAccountManager.get().getAccountsForUser(null, row.clone.userId)
                }.getOrNull().orEmpty()
                for (acc in accounts) {
                    accList += AccountItem(row.clone.userId, acc, row.label)
                }
            }

            val bRows = SpaceArchiveManager.listBackups(this, group.id)
            val totalBytes = sRows.sumOf { it.bytes }

            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                storageRows = sRows
                accountRows = accList
                backupRows = bRows
                binding.statStorage.text = SpaceArchiveManager.formatBytes(this, totalBytes)
                binding.statAccounts.text = accList.size.toString()
                binding.statBackups.text = bRows.size.toString()
                renderSection()
            }
        }
    }

    private fun switchSection(section: Section) {
        currentSection = section
        val activeTint = ColorStateList.valueOf(ContextCompat.getColor(this, R.color.primary_container))
        val activeText = ContextCompat.getColor(this, R.color.on_primary_container)
        val idleText = ContextCompat.getColor(this, R.color.secondary_text)

        fun style(view: TextView, selected: Boolean) {
            if (selected) {
                view.setBackgroundResource(R.drawable.bg_m3e_pill_status)
                view.backgroundTintList = activeTint
                view.setTextColor(activeText)
            } else {
                view.background = null
                view.backgroundTintList = null
                view.setTextColor(idleText)
            }
        }
        style(binding.tabStorage, section == Section.STORAGE)
        style(binding.tabPerms, section == Section.PERMS)
        style(binding.tabAccounts, section == Section.ACCOUNTS)
        style(binding.tabBackups, section == Section.BACKUPS)
        renderSection()
    }

    private fun renderSection() {
        val list = binding.sectionList
        list.removeAllViews()
        binding.sectionCta.visibility = View.GONE

        when (currentSection) {
            Section.STORAGE -> renderStorage(list)
            Section.PERMS -> renderPerms(list)
            Section.ACCOUNTS -> renderAccounts(list)
            Section.BACKUPS -> renderBackups(list)
        }
    }

    private fun renderStorage(list: LinearLayout) {
        if (storageRows.isEmpty()) {
            addEmptyCard(list, getString(R.string.space_empty_clones))
            return
        }
        val inflater = LayoutInflater.from(this)
        storageRows.forEachIndexed { i, item ->
            val row = ItemM3eSettingRowBinding.inflate(inflater, list, false)
            applyGroupShape(row.root, i, storageRows.size)
            row.rowTitle.text = item.label
            row.rowSubtitle.text = "${item.clone.packageName} · u${item.clone.userId}"
            row.rowIcon.setImageResource(R.drawable.ic_folder_storage)
            row.rowIconBg.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(this, R.color.primary_container))
            row.rowIcon.imageTintList = ColorStateList.valueOf(ContextCompat.getColor(this, R.color.on_primary_container))
            row.rowBadge.visibility = View.VISIBLE
            row.rowBadge.text = SpaceArchiveManager.formatBytes(this, item.bytes)
            row.rowBadge.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(this, R.color.tertiary_container))
            row.rowBadge.setTextColor(ContextCompat.getColor(this, R.color.on_tertiary_container))
            row.root.setOnClickListener {
                confirmClearSingleClone(item)
            }
            list.addView(row.root)
        }
    }

    private fun renderPerms(list: LinearLayout) {
        binding.sectionCta.visibility = View.VISIBLE
        binding.sectionCta.text = getString(R.string.space_open_host_perms)
        binding.sectionCta.setOnClickListener {
            PermissionsActivity.start(this)
        }

        if (storageRows.isEmpty()) {
            addEmptyCard(list, getString(R.string.space_empty_clones))
            return
        }
        val managedPerms = listOf(
            "android.permission.CAMERA" to "Camera",
            "android.permission.RECORD_AUDIO" to "Microphone",
            "android.permission.ACCESS_FINE_LOCATION" to "Location",
            "android.permission.READ_CONTACTS" to "Contacts",
            "android.permission.READ_EXTERNAL_STORAGE" to "Photos & Files"
        )
        val entries = ArrayList<Triple<CloneStorage, String, String>>()
        for (sr in storageRows) {
            val declared = runCatching {
                BlackBoxCore.getBPackageManager().getPackageInfo(
                    sr.clone.packageName, PackageManager.GET_PERMISSIONS, sr.clone.userId
                )?.requestedPermissions?.toSet().orEmpty()
            }.getOrDefault(emptySet())
            for ((perm, label) in managedPerms) {
                if (declared.isEmpty() || perm in declared) {
                    entries += Triple(sr, perm, label)
                }
            }
        }
        if (entries.isEmpty()) {
            addEmptyCard(list, getString(R.string.perm_no_clones_hint))
            return
        }
        val inflater = LayoutInflater.from(this)
        entries.forEachIndexed { i, (sr, perm, label) ->
            val row = ItemM3eSettingRowBinding.inflate(inflater, list, false)
            applyGroupShape(row.root, i, entries.size)
            row.rowTitle.text = "${sr.label} · $label"
            val allowed = SpacePermissionPolicyStore.isAllowed(this, sr.clone.userId, sr.clone.packageName, perm)
            row.rowSubtitle.text = getString(if (allowed) R.string.space_perm_allowed else R.string.space_perm_denied)
            row.rowIcon.setImageResource(R.drawable.ic_permissions_shield)
            row.rowIconBg.backgroundTintList = ColorStateList.valueOf(
                ContextCompat.getColor(this, if (allowed) R.color.tertiary_container else R.color.secondary_container)
            )
            row.rowIcon.imageTintList = ColorStateList.valueOf(
                ContextCompat.getColor(this, if (allowed) R.color.on_tertiary_container else R.color.on_secondary_container)
            )
            row.rowChevron.visibility = View.GONE
            row.rowSwitch.visibility = View.VISIBLE
            row.rowSwitch.isChecked = allowed
            row.rowSwitch.setOnCheckedChangeListener { _, checked ->
                SpacePermissionPolicyStore.setAllowed(this, sr.clone.userId, sr.clone.packageName, perm, checked)
                row.rowSubtitle.text = getString(if (checked) R.string.space_perm_allowed else R.string.space_perm_denied)
            }
            row.root.setOnClickListener { row.rowSwitch.performClick() }
            list.addView(row.root)
        }
    }

    private fun renderAccounts(list: LinearLayout) {
        binding.sectionCta.visibility = View.VISIBLE
        binding.sectionCta.text = getString(R.string.space_account_actions_cta)
        binding.sectionCta.setOnClickListener { btn ->
            ExpressiveMotion.springPop(btn, downScale = 0.94f)
            showAccountActionsSheet()
        }
        if (accountRows.isEmpty()) {
            addEmptyCard(list, getString(R.string.space_empty_accounts))
            return
        }
        val inflater = LayoutInflater.from(this)
        accountRows.forEachIndexed { i, item ->
            val row = ItemM3eSettingRowBinding.inflate(inflater, list, false)
            applyGroupShape(row.root, i, accountRows.size)
            row.rowTitle.text = item.account.name
            row.rowSubtitle.text = "${item.account.type} · ${item.cloneLabel}"
            row.rowIcon.setImageResource(R.drawable.ic_phone_identity)
            row.rowIconBg.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(this, R.color.primary_container))
            row.rowIcon.imageTintList = ColorStateList.valueOf(ContextCompat.getColor(this, R.color.on_primary_container))
            row.root.setOnClickListener {
                confirmRemoveAccount(item)
            }
            list.addView(row.root)
        }
    }

    private fun renderBackups(list: LinearLayout) {
        binding.sectionCta.visibility = View.VISIBLE
        binding.sectionCta.text = getString(R.string.space_create_zip_backup)
        binding.sectionCta.setOnClickListener { btn ->
            ExpressiveMotion.springPop(btn, downScale = 0.94f)
            createZipBackup()
        }

        if (backupRows.isEmpty()) {
            addEmptyCard(list, getString(R.string.space_empty_backups))
            return
        }
        val inflater = LayoutInflater.from(this)
        val df = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
        backupRows.forEachIndexed { i, record ->
            val row = ItemM3eSettingRowBinding.inflate(inflater, list, false)
            applyGroupShape(row.root, i, backupRows.size)
            row.rowTitle.text = df.format(Date(record.createdAt))
            row.rowSubtitle.text = "${SpaceArchiveManager.formatBytes(this, record.bytes)} · ${record.cloneCount} app(s)" +
                if (!record.accessible) " · Missing file" else ""
            row.rowIcon.setImageResource(R.drawable.ic_backup_cloud)
            row.rowIconBg.backgroundTintList = ColorStateList.valueOf(
                ContextCompat.getColor(this, if (record.accessible) R.color.tertiary_container else R.color.error_container)
            )
            row.rowIcon.imageTintList = ColorStateList.valueOf(
                ContextCompat.getColor(this, if (record.accessible) R.color.on_tertiary_container else R.color.on_error_container)
            )
            row.root.setOnClickListener { showBackupActions(record) }
            list.addView(row.root)
        }
    }

    private fun confirmClearSingleClone(item: CloneStorage) {
        MaterialAlertDialogBuilder(this)
            .setTitle(getString(R.string.space_clear_clone_title, item.label))
            .setMessage(R.string.space_clear_clone_message)
            .setPositiveButton(R.string.space_btn_clear) { _, _ ->
                showLoading()
                thread {
                    val opId = OperationJournal.begin(this, OperationJournal.Kind.CLEAR_CLONE, item.clone.userId, item.clone.packageName, groupId)
                    runCatching {
                        BlackBoxCore.getBPackageManager().stopPackage(item.clone.packageName, item.clone.userId)
                        BlackBoxCore.getBPackageManager().clearPackage(item.clone.packageName, item.clone.userId)
                    }
                    OperationJournal.complete(this, opId)
                    runOnUiThread {
                        hideLoading()
                        toast(R.string.space_clear_done)
                        refreshAll()
                    }
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun confirmClearSpaceData() {
        val group = currentGroup() ?: return
        if (storageRows.isEmpty()) return
        MaterialAlertDialogBuilder(this)
            .setTitle(getString(R.string.space_clear_all_title, group.name))
            .setMessage(R.string.space_clear_all_message)
            .setPositiveButton(R.string.space_btn_clear) { _, _ ->
                showLoading()
                thread {
                    for (sr in storageRows) {
                        val opId = OperationJournal.begin(this, OperationJournal.Kind.CLEAR_CLONE, sr.clone.userId, sr.clone.packageName, groupId)
                        runCatching {
                            BlackBoxCore.getBPackageManager().stopPackage(sr.clone.packageName, sr.clone.userId)
                            BlackBoxCore.getBPackageManager().clearPackage(sr.clone.packageName, sr.clone.userId)
                        }
                        OperationJournal.complete(this, opId)
                    }
                    runOnUiThread {
                        hideLoading()
                        toast(R.string.space_clear_done)
                        refreshAll()
                    }
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun promptRenameSpace() {
        val group = currentGroup() ?: return
        val input = EditText(this).apply {
            setText(group.name)
            setSelectAllOnFocus(true)
            setSingleLine(true)
        }
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.group_rename)
            .setView(input)
            .setPositiveButton(R.string.done) { _, _ ->
                val next = input.text?.toString()?.trim().orEmpty()
                if (next.isNotEmpty()) {
                    CloneStore.renameGroup(group.id, next)
                    thread { ShortcutReconciler.reconcile(this) }
                    refreshAll()
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun confirmDeleteSpace() {
        val group = currentGroup() ?: return
        if (CloneStore.groups().size <= 1) {
            toast(R.string.group_delete_last)
            return
        }
        if (storageRows.isNotEmpty()) {
            toast(R.string.group_delete_not_empty)
            return
        }
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.group_delete)
            .setMessage(group.name)
            .setPositiveButton(R.string.space_btn_delete) { _, _ ->
                val opId = OperationJournal.begin(this, OperationJournal.Kind.DELETE_SPACE, groupId = group.id)
                CloneStore.deleteGroup(group.id)
                OperationJournal.complete(this, opId)
                finish()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun showAccountActionsSheet() {
        val targetUserId = storageRows.firstOrNull()?.clone?.userId ?: 0
        val sheet = ExpressiveSheet(
            context = this,
            title = getString(R.string.space_account_actions_cta),
            subtitle = getString(R.string.space_account_actions_subtitle, accountRows.size)
        )
        sheet.action(R.string.space_account_add, R.drawable.ic_add_space) {
            showAddAccountAuthenticators(targetUserId)
        }
        sheet.action(R.string.space_account_sync_now, R.drawable.ic_refresh_round) {
            refreshAll()
            toast(getString(R.string.space_account_synced, accountRows.size))
        }
        sheet.show()
    }

    private fun showAddAccountAuthenticators(userId: Int) {
        thread {
            val auths = runCatching {
                BAccountManager.get().getAuthenticatorTypesForUser(userId)
            }.getOrNull().orEmpty()
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                if (auths.isEmpty()) {
                    toast(R.string.space_no_authenticators)
                    return@runOnUiThread
                }
                val sheet = ExpressiveSheet(
                    context = this,
                    title = getString(R.string.space_account_add),
                    subtitle = getString(R.string.space_account_pick_type)
                )
                auths.forEach { auth ->
                    sheet.action(auth.type, R.drawable.ic_phone_identity) {
                        toast(getString(R.string.space_account_launch_hint, auth.type))
                        val firstClone = storageRows.firstOrNull()?.clone
                        if (firstClone != null) {
                            thread { runCatching { BlackBoxCore.get().launchApk(firstClone.packageName, firstClone.userId) } }
                        }
                    }
                }
                sheet.show()
            }
        }
    }

    private fun confirmRemoveAccount(item: AccountItem) {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.space_remove_account_title)
            .setMessage(getString(R.string.space_remove_account_msg, item.account.name))
            .setPositiveButton(R.string.space_btn_delete) { _, _ ->
                thread {
                    runCatching { BAccountManager.get().removeAccountExplicitlyForUser(item.account, item.userId) }
                    runOnUiThread {
                        toast(R.string.remove_success)
                        refreshAll()
                    }
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun createZipBackup() {
        if (storageRows.isEmpty()) {
            toast(R.string.space_empty_clones)
            return
        }
        showLoading()
        thread {
            val result = runCatching { SpaceArchiveManager.createBackup(this, groupId) }
            runOnUiThread {
                hideLoading()
                result.onSuccess {
                    toast(getString(R.string.space_backup_created, SpaceArchiveManager.formatBytes(this, it.bytes)))
                    refreshAll()
                }.onFailure {
                    toast(R.string.backup_export_failed)
                }
            }
        }
    }

    private fun showBackupActions(record: SpaceArchiveManager.BackupRecord) {
        val sheet = ExpressiveSheet(this, record.groupName, SpaceArchiveManager.formatBytes(this, record.bytes))
        if (record.accessible) {
            sheet.action(R.string.space_backup_restore, R.drawable.ic_import_file) {
                showLoading()
                thread {
                    val res = runCatching { SpaceArchiveManager.restoreBackup(this, record) }
                    runOnUiThread {
                        hideLoading()
                        res.onSuccess {
                            if (it.failedVerification > 0) {
                                toast(getString(R.string.space_backup_restored_verified_warn, it.restoredFiles, it.verifiedFiles, it.failedVerification))
                            } else {
                                toast(getString(R.string.space_backup_restored_verified, it.restoredFiles, it.verifiedFiles))
                            }
                            refreshAll()
                        }.onFailure {
                            toast(R.string.backup_import_failed)
                        }
                    }
                }
            }
            sheet.action(R.string.space_backup_export_file, R.drawable.ic_export_file) {
                pendingExportRecord = record
                exportZipLauncher.launch(record.fileName)
            }
        }
        sheet.action(R.string.space_backup_delete, R.drawable.ic_delete_trash, destructive = true) {
            SpaceArchiveManager.deleteBackup(this, record)
            refreshAll()
        }
        sheet.show()
    }

    private fun applyGroupShape(view: View, index: Int, total: Int) {
        val bgRes = when {
            total == 1 -> R.drawable.bg_m3e_group_single
            index == 0 -> R.drawable.bg_m3e_group_top
            index == total - 1 -> R.drawable.bg_m3e_group_bottom
            else -> R.drawable.bg_m3e_group_middle
        }
        view.setBackgroundResource(bgRes)
        if (index < total - 1) {
            (view.layoutParams as? LinearLayout.LayoutParams)?.bottomMargin = dp(2)
        }
    }

    private fun addEmptyCard(parent: LinearLayout, text: String) {
        val tv = TextView(this).apply {
            this.text = text
            setTextColor(ContextCompat.getColor(this@SpaceDetailsActivity, R.color.secondary_text))
            setBackgroundResource(R.drawable.bg_m3e_group_single)
            setPadding(dp(20), dp(24), dp(20), dp(24))
            gravity = Gravity.CENTER
            textSize = 14f
        }
        parent.addView(tv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        private const val EXTRA_GROUP_ID = "extra_space_group_id"

        fun start(context: Context, groupId: Long) {
            context.startActivity(
                Intent(context, SpaceDetailsActivity::class.java).putExtra(EXTRA_GROUP_ID, groupId)
            )
        }
    }
}
