package com.onebitmonochrome.blacksbbox.view.main

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.os.Bundle
import android.util.Log
import android.view.Gravity
import android.view.Menu
import android.view.MenuItem
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.widget.Toolbar
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updateLayoutParams
import com.afollestad.materialdialogs.MaterialDialog
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.onebitmonochrome.blacksbbox.R
import com.onebitmonochrome.blacksbbox.app.App
import com.onebitmonochrome.blacksbbox.app.AppFreezeManager
import com.onebitmonochrome.blacksbbox.databinding.ActivityMainBinding
import com.onebitmonochrome.blacksbbox.databinding.ViewGroupTitleBinding
import com.onebitmonochrome.blacksbbox.util.AppLockManager
import com.onebitmonochrome.blacksbbox.util.ExpressiveMotion
import com.onebitmonochrome.blacksbbox.util.ExpressiveSheet
import com.onebitmonochrome.blacksbbox.util.OnboardingSheet
import com.onebitmonochrome.blacksbbox.util.RamBoostHelper
import com.onebitmonochrome.blacksbbox.util.Resolution
import com.onebitmonochrome.blacksbbox.util.SwiftSpaceBackup
import com.onebitmonochrome.blacksbbox.util.UpdateChecker
import com.onebitmonochrome.blacksbbox.util.inflate
import com.onebitmonochrome.blacksbbox.util.toast
import com.onebitmonochrome.blacksbbox.view.base.LoadingActivity
import com.onebitmonochrome.blacksbbox.view.fake.FakeManagerActivity
import com.onebitmonochrome.blacksbbox.view.home.HomeFragment
import com.onebitmonochrome.blacksbbox.view.list.ListActivity
import com.onebitmonochrome.blacksbbox.view.lock.LockActivity
import com.onebitmonochrome.blacksbbox.view.log.LogActivity
import com.onebitmonochrome.blacksbbox.view.setting.SelfCheckActivity
import com.onebitmonochrome.blacksbbox.view.setting.SettingActivity
import top.niunaijun.blackbox.BlackBoxCore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.concurrent.thread

class MainActivity : LoadingActivity() {

    private val viewBinding: ActivityMainBinding by inflate()

    private lateinit var homeFragment: HomeFragment

    private var groupTitleBinding: ViewGroupTitleBinding? = null

    private var pendingLockAction: (() -> Unit)? = null

    private val lockResultLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            updateQuickToolsState()
            if (result.resultCode == Activity.RESULT_OK) {
                pendingLockAction?.invoke()
            }
            pendingLockAction = null
        }

    private val backupExportLauncher =
        registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
            if (uri == null) return@registerForActivityResult
            thread {
                val ok = SwiftSpaceBackup.exportToUri(this, uri)
                runOnUiThread {
                    toast(if (ok) R.string.backup_export_success else R.string.backup_export_failed)
                }
            }
        }

    private val backupImportLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri == null) return@registerForActivityResult
            thread {
                val summary = SwiftSpaceBackup.importFromUri(this, uri)
                runOnUiThread {
                    if (summary == null) {
                        toast(R.string.backup_import_failed)
                    } else {
                        toast(
                            getString(
                                R.string.backup_import_success,
                                summary.favoritesAdded,
                                summary.badgesRestored,
                                summary.labelsRestored
                            )
                        )
                        homeFragment.refreshWorkspace()
                    }
                }
            }
        }

    companion object {
        private const val TAG = "MainActivity"
        private const val HOME_TAG = "home"

        fun start(context: Context) {
            val intent = Intent(context, MainActivity::class.java)
            context.startActivity(intent)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        try {
            super.onCreate(savedInstanceState)

            try {
                BlackBoxCore.get().onBeforeMainActivityOnCreate(this)
            } catch (e: Exception) {
                Log.e(TAG, "Error in onBeforeMainActivityOnCreate: ${e.message}")
            }

            setContentView(viewBinding.root)
            initToolbar(viewBinding.toolbarLayout.toolbar, R.string.app_name)
            applyBottomSystemBarInsets()
            groupTitle()
            initHome(savedInstanceState)
            initQuickTools()
            initFab()
            initFreezeFab()

            if (savedInstanceState == null) {
                UpdateChecker.checkQuietly(this)
                window.decorView.post { if (!isFinishing && !isDestroyed) OnboardingSheet.showIfNeeded(this) }
            }

            try {
                BlackBoxCore.get().onAfterMainActivityOnCreate(this)
            } catch (e: Exception) {
                Log.e(TAG, "Error in onAfterMainActivityOnCreate: ${e.message}")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Critical error in onCreate: ${e.message}")
            showErrorDialog("Failed to initialize app: ${e.message}")
        }
    }

    override fun onResume() {
        super.onResume()
        if (AppLockManager.shouldLock(this)) {
            startActivity(LockActivity.unlockIntent(this))
            return
        }
        try {
            updateFreezeFabState()
            updateQuickToolsState()
        } catch (e: Exception) {
            Log.e(TAG, "Error refreshing state: ${e.message}")
        }
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) {
            AppLockManager.onHostUiBackgrounded()
        }
    }

    private fun initQuickTools() {
        viewBinding.pillRamBoost.setOnClickListener { btn ->
            ExpressiveMotion.springPop(btn, downScale = 0.90f) {
                btn.isEnabled = false
                thread {
                    val result = RamBoostHelper.boostAll(this)
                    runOnUiThread {
                        btn.isEnabled = true
                        toast(
                            getString(
                                R.string.ram_boost_done,
                                result.stoppedClones,
                                result.freedCacheKb
                            )
                        )
                    }
                }
            }
        }

        viewBinding.pillFakeGps.setOnClickListener { btn ->
            ExpressiveMotion.springPop(btn, downScale = 0.90f) {
                FakeManagerActivity.start(this, -1)
            }
        }

        viewBinding.pillAppLock.setOnClickListener { btn ->
            ExpressiveMotion.springPop(btn, downScale = 0.90f) {
                showAppLockSheet()
            }
        }

        viewBinding.pillDiagnostics.setOnClickListener { btn ->
            ExpressiveMotion.springPop(btn, downScale = 0.90f) {
                showDiagnosticsSheet()
            }
        }

        viewBinding.pillBackup.setOnClickListener { btn ->
            ExpressiveMotion.springPop(btn, downScale = 0.90f) {
                showBackupSheet()
            }
        }

        updateQuickToolsState()
    }

    private fun updateQuickToolsState() {
        val hasPin = AppLockManager.hasPin(this)
        val hostLocked = AppLockManager.isEnabled(this)
        val lockedClones = AppLockManager.lockedCloneCount(this)
        viewBinding.pillAppLock.text = when {
            hostLocked -> getString(R.string.tool_app_lock_on)
            hasPin && lockedClones > 0 -> getString(R.string.tool_app_lock_clones, lockedClones)
            else -> getString(R.string.tool_app_lock)
        }
    }

    private fun showAppLockSheet() {
        val hasPin = AppLockManager.hasPin(this)
        val hostLocked = AppLockManager.isEnabled(this)
        val sheet = ExpressiveSheet(
            context = this,
            title = getString(R.string.app_lock_title),
            subtitle = getString(
                if (hasPin) R.string.app_lock_sheet_subtitle_active
                else R.string.app_lock_sheet_subtitle_off
            )
        )

        if (!hasPin) {
            sheet.action(R.string.app_lock_enable_host, R.drawable.ic_lock_shield) {
                pendingLockAction = {
                    toast(R.string.app_lock_enabled_toast)
                    updateQuickToolsState()
                }
                lockResultLauncher.launch(LockActivity.setupIntent(this, enableHostLock = true))
            }
        } else {
            sheet.action(
                label = getString(if (hostLocked) R.string.app_lock_host_disable else R.string.app_lock_host_enable),
                iconRes = if (hostLocked) R.drawable.ic_lock_open else R.drawable.ic_lock_shield,
                badge = getString(if (hostLocked) R.string.status_on else R.string.status_off),
                selected = hostLocked
            ) {
                pendingLockAction = {
                    AppLockManager.setHostLockEnabled(this, !hostLocked)
                    updateQuickToolsState()
                    toast(if (!hostLocked) R.string.app_lock_enabled_toast else R.string.app_lock_host_disabled_toast)
                }
                lockResultLauncher.launch(LockActivity.verifyIntent(this))
            }

            if (AppLockManager.isBiometricAvailable(this)) {
                val bio = AppLockManager.isBiometricEnabled(this)
                sheet.action(
                    label = getString(R.string.app_lock_biometric),
                    iconRes = R.drawable.ic_fingerprint,
                    badge = getString(if (bio) R.string.status_on else R.string.status_off),
                    selected = bio
                ) {
                    AppLockManager.setBiometricEnabled(this, !bio)
                    toast(if (!bio) R.string.app_lock_bio_enabled else R.string.app_lock_bio_disabled)
                }
            }

            sheet.action(R.string.app_lock_change_pin, R.drawable.ic_edit_round) {
                pendingLockAction = { toast(R.string.app_lock_pin_changed) }
                lockResultLauncher.launch(LockActivity.changeIntent(this))
            }

            sheet.action(R.string.app_lock_remove_all, R.drawable.ic_delete_trash, destructive = true) {
                pendingLockAction = {
                    AppLockManager.disable(this)
                    updateQuickToolsState()
                    homeFragment.refreshWorkspace()
                    toast(R.string.app_lock_disabled_toast)
                }
                lockResultLauncher.launch(LockActivity.verifyIntent(this))
            }
        }
        sheet.show()
    }

    private fun showDiagnosticsSheet() {
        ExpressiveSheet(
            context = this,
            title = getString(R.string.tool_diagnostics),
            subtitle = getString(R.string.diagnostics_sheet_subtitle)
        )
            .action(R.string.self_check_title, R.drawable.ic_health_check) {
                SelfCheckActivity.start(this)
            }
            .action(R.string.log_viewer_title, R.drawable.ic_log_bug) {
                LogActivity.start(this)
            }
            .show()
    }

    private fun showBackupSheet() {
        ExpressiveSheet(
            context = this,
            title = getString(R.string.backup_sheet_title),
            subtitle = getString(R.string.backup_sheet_subtitle)
        )
            .action(R.string.backup_export_action, R.drawable.ic_backup_cloud) {
                val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                backupExportLauncher.launch("SwiftSpace_Backup_$stamp.json")
            }
            .action(R.string.backup_import_action, R.drawable.ic_folder_move) {
                backupImportLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
            }
            .show()
    }

    private fun applyBottomSystemBarInsets() {
        val cardBaseBottom = (viewBinding.contentCard.layoutParams as ViewGroup.MarginLayoutParams).bottomMargin
        val fabBaseBottom = (viewBinding.fab.layoutParams as ViewGroup.MarginLayoutParams).bottomMargin
        val freezeBaseBottom = (viewBinding.freezeFab.layoutParams as ViewGroup.MarginLayoutParams).bottomMargin

        ViewCompat.setOnApplyWindowInsetsListener(viewBinding.root) { _, insets ->
            val nav = insets.getInsets(WindowInsetsCompat.Type.navigationBars())
            viewBinding.contentCard.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                bottomMargin = cardBaseBottom + nav.bottom
            }
            viewBinding.fab.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                bottomMargin = fabBaseBottom + nav.bottom
            }
            viewBinding.freezeFab.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                bottomMargin = freezeBaseBottom + nav.bottom
            }
            insets
        }
        ViewCompat.requestApplyInsets(viewBinding.root)
    }

    private fun showErrorDialog(message: String) {
        try {
            MaterialDialog(this).show {
                title(text = "Error")
                message(text = message)
                positiveButton(text = "OK") { finish() }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error showing error dialog: ${e.message}")
            finish()
        }
    }

    fun groupTitle(): ViewGroupTitleBinding {
        groupTitleBinding?.let { return it }
        val toolbar = viewBinding.toolbarLayout.toolbar
        supportActionBar?.setDisplayShowTitleEnabled(false)
        val binding = ViewGroupTitleBinding.inflate(layoutInflater, toolbar, false)
        toolbar.addView(
            binding.root,
            Toolbar.LayoutParams(Toolbar.LayoutParams.WRAP_CONTENT, Toolbar.LayoutParams.WRAP_CONTENT, Gravity.START or Gravity.CENTER_VERTICAL)
        )
        groupTitleBinding = binding
        return binding
    }

    fun openAppPicker() {
        try {
            val intent = Intent(this, ListActivity::class.java)
            intent.putExtra("userID", -1)
            apkPathResult.launch(intent)
        } catch (e: Exception) {
            Log.e(TAG, "Error launching ListActivity: ${e.message}")
        }
    }

    private fun initHome(savedInstanceState: Bundle?) {
        val existing = supportFragmentManager.findFragmentByTag(HOME_TAG) as? HomeFragment
        if (existing != null) {
            homeFragment = existing
            return
        }
        homeFragment = HomeFragment()
        supportFragmentManager.beginTransaction()
            .replace(R.id.home_container, homeFragment, HOME_TAG)
            .commitNow()
    }

    private fun initFab() {
        try {
            viewBinding.fab.setOnClickListener { fab ->
                ExpressiveMotion.springPop(fab, downScale = 0.90f) {
                    openAppPicker()
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error in initFab: ${e.message}")
        }
    }

    private fun initFreezeFab() {
        try {
            updateFreezeFabState()
            viewBinding.freezeFab.setOnClickListener { btn ->
                ExpressiveMotion.springPop(btn, downScale = 0.88f)
                try {
                    if (AppFreezeManager.isGlobalAutoFreezeEnabled()) {
                        AppFreezeManager.setGlobalAutoFreezeEnabled(false)
                        updateFreezeFabState()
                        toast(R.string.auto_freeze_master_disabled)
                    } else {
                        MaterialAlertDialogBuilder(this)
                            .setTitle(R.string.auto_freeze_toggle_title)
                            .setMessage(R.string.auto_freeze_toggle_message)
                            .setPositiveButton(R.string.enable) { _, _ ->
                                AppFreezeManager.setGlobalAutoFreezeEnabled(true)
                                updateFreezeFabState()
                                toast(R.string.auto_freeze_master_enabled)
                            }
                            .setNegativeButton(R.string.cancel, null)
                            .show()
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Error toggling auto-freeze: ${e.message}")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error in initFreezeFab: ${e.message}")
        }
    }

    private fun updateFreezeFabState() {
        val enabled = AppFreezeManager.isGlobalAutoFreezeEnabled()
        viewBinding.freezeFab.setImageResource(
            if (enabled) R.drawable.ic_snowflake else R.drawable.ic_snowflake_off
        )
        viewBinding.freezeFab.imageTintList = ColorStateList.valueOf(
            ContextCompat.getColor(
                this,
                if (enabled) R.color.on_tertiary_container else R.color.secondary_text
            )
        )
        viewBinding.freezeFab.backgroundTintList = ColorStateList.valueOf(
            ContextCompat.getColor(
                this,
                if (enabled) R.color.tertiary_container else R.color.surface_container_high
            )
        )
        viewBinding.freezeFab.contentDescription = getString(
            if (enabled) R.string.auto_freeze_toggle_on else R.string.auto_freeze_toggle_off
        )
    }

    fun showFloatButton(show: Boolean) {
        try {
            val tranY: Float = Resolution.convertDpToPixel(140F, App.getContext())
            ExpressiveMotion.springSlideY(viewBinding.fab, if (show) 0f else tranY, if (show) 1f else 0f)
            ExpressiveMotion.springSlideY(viewBinding.freezeFab, if (show) 0f else tranY, if (show) 1f else 0f)
        } catch (e: Exception) {
            Log.e(TAG, "Error in showFloatButton: ${e.message}")
        }
    }

    private val apkPathResult =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            try {
                if (it.resultCode == RESULT_OK) {
                    val batch = it.data?.getStringArrayListExtra(ListActivity.EXTRA_SOURCES)
                    if (!batch.isNullOrEmpty()) {
                        homeFragment.installBatch(batch)
                    } else {
                        it.data?.getStringExtra("source")?.let { source -> homeFragment.install(source) }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error handling APK path result: ${e.message}")
            }
        }

    override fun onCreateOptionsMenu(menu: Menu?): Boolean {
        try {
            menuInflater.inflate(R.menu.menu_main, menu)
            return true
        } catch (e: Exception) {
            Log.e(TAG, "Error creating options menu: ${e.message}")
            return false
        }
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        try {
            when (item.itemId) {
                R.id.main_setting -> SettingActivity.start(this)
            }
            return true
        } catch (e: Exception) {
            Log.e(TAG, "Error handling menu item selection: ${e.message}")
            return false
        }
    }
}
