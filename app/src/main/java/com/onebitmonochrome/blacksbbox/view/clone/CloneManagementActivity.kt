package com.onebitmonochrome.blacksbbox.view.clone

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.ViewGroup
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updateLayoutParams
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.onebitmonochrome.blacksbbox.R
import com.onebitmonochrome.blacksbbox.data.CloneStore
import com.onebitmonochrome.blacksbbox.databinding.ActivityCloneManagementBinding
import com.onebitmonochrome.blacksbbox.util.CloneCustomization
import com.onebitmonochrome.blacksbbox.util.ExpressiveMotion
import com.onebitmonochrome.blacksbbox.util.inflate
import com.onebitmonochrome.blacksbbox.util.toast
import com.onebitmonochrome.blacksbbox.view.base.LoadingActivity
import com.onebitmonochrome.blacksbbox.view.fake.FollowMyLocationOverlay
import com.onebitmonochrome.blacksbbox.view.log.LogActivity
import com.onebitmonochrome.blacksbbox.view.spoof.DeviceSpoofingActivity
import top.niunaijun.blackbox.BlackBoxCore
import kotlin.concurrent.thread

/**
 * Exact Clone App Pro "Management" screen for a single cloned app:
 * Stop, Restart, Fix (crash repair without wiping login data), Device Privacy,
 * Location Privacy, per-clone GMS toggle, Clear Data, and per-app Logs.
 */
class CloneManagementActivity : LoadingActivity() {

    private val binding: ActivityCloneManagementBinding by inflate()
    private var userId: Int = 0
    private var pkg: String = ""
    private var cloneName: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(binding.root)

        userId = intent.getIntExtra(EXTRA_USER_ID, 0)
        pkg = intent.getStringExtra(EXTRA_PACKAGE_NAME).orEmpty()
        cloneName = intent.getStringExtra(EXTRA_CLONE_NAME).orEmpty().ifBlank { pkg }
        if (pkg.isBlank()) {
            finish()
            return
        }

        val baseTop = binding.mgmtHeader.paddingTop
        ViewCompat.setOnApplyWindowInsetsListener(binding.mgmtRoot) { _, insets ->
            val status = insets.getInsets(WindowInsetsCompat.Type.statusBars())
            val nav = insets.getInsets(WindowInsetsCompat.Type.navigationBars())
            binding.mgmtHeader.setPadding(
                binding.mgmtHeader.paddingLeft,
                baseTop + status.top,
                binding.mgmtHeader.paddingRight,
                binding.mgmtHeader.paddingBottom
            )
            binding.mgmtScroll.setPadding(
                binding.mgmtScroll.paddingLeft,
                binding.mgmtScroll.paddingTop,
                binding.mgmtScroll.paddingRight,
                nav.bottom + 20
            )
            insets
        }
        ViewCompat.requestApplyInsets(binding.mgmtRoot)

        bindHero()
        bindActions()
        refreshGmsSwitch()
    }

    private fun bindHero() {
        binding.mgmtName.text = cloneName
        val ver = runCatching { packageManager.getPackageInfo(pkg, 0).versionName }.getOrNull().orEmpty()
        binding.mgmtVersion.text = if (ver.isNotBlank()) "ver $ver" else pkg
        val baseIcon = runCatching { packageManager.getApplicationIcon(pkg) }.getOrNull()
        val resolved = CloneCustomization.resolveIcon(this, userId, pkg, baseIcon)
        if (resolved != null) binding.mgmtIcon.setImageDrawable(resolved)

        binding.btnBack.setOnClickListener { finish() }
        binding.btnLogs.setOnClickListener {
            LogActivity.startForApp(this, pkg, cloneName)
        }
    }

    private fun bindActions() {
        binding.btnStop.setOnClickListener { v ->
            ExpressiveMotion.springPop(v, downScale = 0.95f) {
                thread {
                    runCatching { BlackBoxCore.get().stopPackage(pkg, userId) }
                    runOnUiThread {
                        if (!isFinishing && !isDestroyed) {
                            toast(getString(R.string.app_is_stop, cloneName))
                        }
                    }
                }
            }
        }

        binding.btnRestart.setOnClickListener { v ->
            ExpressiveMotion.springPop(v, downScale = 0.95f) {
                showLoading()
                thread {
                    runCatching { BlackBoxCore.get().stopPackage(pkg, userId) }
                    Thread.sleep(350)
                    val ok = runCatching { BlackBoxCore.get().launchApk(pkg, userId) }.getOrDefault(false)
                    runOnUiThread {
                        hideLoading()
                        if (!isFinishing && !isDestroyed && !ok) {
                            toast(R.string.launch_failed)
                        }
                    }
                }
            }
        }

        binding.cardFix.setOnClickListener { v ->
            ExpressiveMotion.springPop(v, downScale = 0.98f) {
                runFixWithoutDataLoss()
            }
        }

        binding.rowMgmtDevice.setOnClickListener {
            DeviceSpoofingActivity.start(this, userId)
        }

        binding.rowMgmtLocation.setOnClickListener {
            FollowMyLocationOverlay.startForClone(this, userId, pkg, cloneName)
        }

        binding.rowMgmtClear.setOnClickListener {
            MaterialAlertDialogBuilder(this)
                .setTitle(R.string.app_clear)
                .setMessage(getString(R.string.clear_app, cloneName))
                .setPositiveButton(R.string.done) { _, _ ->
                    showLoading()
                    thread {
                        runCatching { BlackBoxCore.get().clearPackage(pkg, userId) }
                        runOnUiThread {
                            hideLoading()
                            if (!isFinishing && !isDestroyed) {
                                toast(getString(R.string.clear_success, cloneName))
                            }
                        }
                    }
                }
                .setNegativeButton(R.string.cancel, null)
                .show()
        }
    }

    private fun refreshGmsSwitch() {
        thread {
            val core = BlackBoxCore.get()
            val supported = runCatching { core.isSupportGms }.getOrDefault(false)
            val installed = if (supported) runCatching { core.isInstallGms(userId) }.getOrDefault(false) else false
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                binding.switchMgmtGms.isEnabled = supported
                binding.switchMgmtGms.setOnCheckedChangeListener(null)
                binding.switchMgmtGms.isChecked = installed
                binding.mgmtGmsSubtitle.text = when {
                    !supported -> getString(R.string.no_gms)
                    installed -> getString(R.string.status_on)
                    else -> getString(R.string.status_off)
                }
                binding.switchMgmtGms.setOnCheckedChangeListener { _, isChecked ->
                    toggleCloneGms(isChecked)
                }
                binding.rowMgmtGms.setOnClickListener {
                    if (supported) binding.switchMgmtGms.performClick()
                }
            }
        }
    }

    private fun toggleCloneGms(enable: Boolean) {
        showLoading()
        thread {
            val core = BlackBoxCore.get()
            val ok = runCatching {
                if (enable) {
                    val res = core.installGms(userId)
                    res != null && res.success && core.isInstallGms(userId)
                } else {
                    core.uninstallGms(userId)
                }
            }.getOrDefault(false)
            runOnUiThread {
                hideLoading()
                if (isFinishing || isDestroyed) return@runOnUiThread
                if (!ok) toast(R.string.gms_apply_failed)
                refreshGmsSwitch()
            }
        }
    }

    private fun runFixWithoutDataLoss() {
        showLoading()
        thread {
            val core = BlackBoxCore.get()
            runCatching { core.stopPackage(pkg, userId) }
            val wantGms = CloneStore.currentGroup().gmsEnabled == true
            if (wantGms && runCatching { core.isSupportGms && !core.isInstallGms(userId) }.getOrDefault(false)) {
                runCatching { core.installGms(userId) }
            }
            Thread.sleep(300)
            runOnUiThread {
                hideLoading()
                if (!isFinishing && !isDestroyed) {
                    toast(R.string.mgmt_fix_done)
                    refreshGmsSwitch()
                }
            }
        }
    }

    companion object {
        private const val EXTRA_USER_ID = "user_id"
        private const val EXTRA_PACKAGE_NAME = "package_name"
        private const val EXTRA_CLONE_NAME = "clone_name"

        fun start(context: Context, userId: Int, packageName: String, cloneName: String) {
            val intent = Intent(context, CloneManagementActivity::class.java).apply {
                putExtra(EXTRA_USER_ID, userId)
                putExtra(EXTRA_PACKAGE_NAME, packageName)
                putExtra(EXTRA_CLONE_NAME, cloneName)
            }
            context.startActivity(intent)
        }
    }
}
