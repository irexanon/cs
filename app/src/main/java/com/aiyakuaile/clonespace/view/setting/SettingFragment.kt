package com.aiyakuaile.clonespace.view.setting

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import android.view.View
import android.widget.TextView
import androidx.preference.Preference
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceGroupAdapter
import androidx.preference.PreferenceScreen
import androidx.preference.PreferenceViewHolder
import androidx.preference.SwitchPreferenceCompat
import androidx.preference.PreferenceFragmentCompat
import androidx.recyclerview.widget.RecyclerView
import com.aiyakuaile.clonespace.engine.CloneSpaceCore
import com.aiyakuaile.clonespace.engine.core.device.DeviceProfile
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.aiyakuaile.clonespace.R
import com.aiyakuaile.clonespace.app.AppManager
import com.aiyakuaile.clonespace.util.toast
import com.afollestad.materialdialogs.MaterialDialog
import com.aiyakuaile.clonespace.util.AppLockManager
import com.aiyakuaile.clonespace.util.UpdateChecker
import com.aiyakuaile.clonespace.view.lock.LockActivity
import com.aiyakuaile.clonespace.engine.core.log.CloneLog
import com.aiyakuaile.clonespace.view.log.LogCapture
import kotlin.concurrent.thread

class SettingFragment : PreferenceFragmentCompat() {

    private var pendingLockAction: String? = null
    private var logStatsRefresh: (() -> Unit)? = null
    private var deviceProfileRefresh: (() -> Unit)? = null
    private var ramCleanerRefresh: (() -> Unit)? = null

    private val lockLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            when (pendingLockAction) {
                LockActivity.MODE_VERIFY -> AppLockManager.disable(requireContext())
                // SETUP / CHANGE already stored the new PIN in LockActivity.
            }
        }
        pendingLockAction = null
        refreshAppLock()
    }

    override fun onResume() {
        super.onResume()
        // Log sizes, device profile, and live running count may have changed while away.
        logStatsRefresh?.invoke()
        deviceProfileRefresh?.invoke()
        ramCleanerRefresh?.invoke()
    }

    override fun onViewCreated(view: android.view.View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val density = resources.displayMetrics.density
        listView.setPadding((16 * density).toInt(), 0, (16 * density).toInt(), (24 * density).toInt())
        listView.clipToPadding = false
        // Rows draw their own hairline divider inside the grouped card.
        setDivider(null)
        setDividerHeight(0)
    }

    /**
     * Grouped-card rows: each category renders as one white card. The adapter
     * gives every row the background matching its position inside its category
     * (top/middle/bottom/single corners, ripple clipped to that shape), hides
     * the hairline divider on the last row, tints the icon tile per item, and
     * dims disabled rows. Positions are recomputed on every bind from the
     * visible preferences, so toggling row visibility (app-lock rows) keeps
     * the card corners correct.
     */
    override fun onCreateAdapter(preferenceScreen: PreferenceScreen): RecyclerView.Adapter<*> {
        return object : PreferenceGroupAdapter(preferenceScreen) {
            override fun onBindViewHolder(holder: PreferenceViewHolder, position: Int) {
                super.onBindViewHolder(holder, position)
                val items = flattenVisible(preferenceScreen)
                val pref = items.getOrNull(position) ?: return
                if (pref is PreferenceCategory) return
                val siblings = items.filter {
                    it !is PreferenceCategory && it.parent === pref.parent
                }
                val index = siblings.indexOf(pref)
                val isFirst = index == 0
                val isLast = index == siblings.lastIndex
                holder.itemView.setBackgroundResource(
                    when {
                        isFirst && isLast -> R.drawable.bg_pref_row_single
                        isFirst -> R.drawable.bg_pref_row_top
                        isLast -> R.drawable.bg_pref_row_bottom
                        else -> R.drawable.bg_pref_row_middle
                    }
                )
                holder.itemView.findViewById<View>(R.id.pref_divider)?.visibility =
                    if (isLast) View.GONE else View.VISIBLE
                holder.itemView.findViewById<View>(R.id.icon_frame)
                    ?.setBackgroundResource(iconTileBackground(pref.key))
                holder.itemView.alpha = if (pref.isEnabled) 1f else 0.45f
                if (pref is SwitchPreferenceCompat) {
                    // Framework id: PreferenceGroupAdapter inflates the switch
                    // widget into android.R.id.widget_frame (see row layout).
                    holder.itemView.findViewById<View>(android.R.id.widget_frame)?.visibility =
                        View.VISIBLE
                }
                if (pref.key == "about_version") {
                    // Version shows as a right-aligned value, not a subtitle.
                    holder.itemView.findViewById<TextView>(R.id.pref_value)?.text = pref.summary
                    holder.itemView.findViewById<View>(android.R.id.summary)?.visibility =
                        View.GONE
                }
            }
        }
    }

    private fun flattenVisible(screen: PreferenceScreen): List<Preference> {
        val items = mutableListOf<Preference>()
        for (i in 0 until screen.preferenceCount) {
            val category = screen.getPreference(i)
            if (!category.isVisible) continue
            items.add(category)
            if (category is PreferenceCategory) {
                for (j in 0 until category.preferenceCount) {
                    val child = category.getPreference(j)
                    if (child.isVisible) items.add(child)
                }
            }
        }
        return items
    }

    private fun iconTileBackground(key: String?): Int = when (key) {
        "device_profile_regenerate", "device_profile_editor", "app_lock_change", "check_update", "log_clear_all_spaces" ->
            R.drawable.bg_set_icon_violet
        "app_lock_biometric", "gms_enable", "disable_flag_secure" ->
            R.drawable.bg_set_icon_blue
        "root_hide", "one_key_repair" -> R.drawable.bg_set_icon_green
        "daemon_enable", "ram_cleaner" -> R.drawable.bg_set_icon_orange
        else -> R.drawable.bg_set_icon_indigo
    }

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        setPreferencesFromResource(R.xml.setting, rootKey)

        initGms()
        initLogManagement()
        initDeviceProfile()
        initMaintenance()
        initAppLock()
        initAbout()

        invalidHideState {
            val rootHidePreference: SwitchPreferenceCompat = (findPreference("root_hide")!!)
            // Loader store is the single source of truth; the preference
            // itself is non-persistent so the two cannot diverge.
            rootHidePreference.isChecked = AppManager.mCloneSpaceLoader.hideRoot()
            rootHidePreference
        }

        invalidHideState {
            val daemonPreference: SwitchPreferenceCompat = (findPreference("daemon_enable")!!)
            daemonPreference.isChecked = AppManager.mCloneSpaceLoader.daemonEnable()
            daemonPreference
        }

        invalidHideState {
            val disableFlagSecurePreference: SwitchPreferenceCompat =
                (findPreference("disable_flag_secure")!!)
            disableFlagSecurePreference.isChecked =
                AppManager.mCloneSpaceLoader.disableFlagSecure()
            disableFlagSecurePreference
        }

    }


    private fun initLogManagement() {
        val userId = arguments?.getInt(SettingActivity.EXTRA_USER_ID, 0) ?: 0
        val currentPref: Preference = findPreference("log_clear_current_space")!!
        val allPref: Preference = findPreference("log_clear_all_spaces")!!

        fun refresh() {
            thread {
                val spaceStats = CloneLog.spaceStats(userId)
                val allStats = CloneLog.allStats()
                activity?.runOnUiThread {
                    if (!isAdded) return@runOnUiThread
                    currentPref.summary = getString(
                        R.string.log_clear_current_space_summary,
                        getString(R.string.space_name, userId + 1),
                        spaceStats.sessionCount,
                        LogCapture.formatSize(spaceStats.sizeBytes)
                    )
                    allPref.summary = getString(
                        R.string.log_clear_all_spaces_summary,
                        allStats.sessionCount,
                        LogCapture.formatSize(allStats.sizeBytes)
                    )
                }
            }
        }
        logStatsRefresh = { refresh() }
        refresh()

        findPreference<Preference>("self_check")?.setOnPreferenceClickListener {
            SelfCheckActivity.start(requireContext(), userId)
            true
        }

        currentPref.setOnPreferenceClickListener {
            confirmClearLogs(currentSpace = true, userId = userId) { refresh() }
            true
        }
        allPref.setOnPreferenceClickListener {
            confirmClearLogs(currentSpace = false, userId = userId) { refresh() }
            true
        }
    }

    private fun confirmClearLogs(currentSpace: Boolean, userId: Int, onDone: () -> Unit) {
        thread {
            val stats = if (currentSpace) CloneLog.spaceStats(userId) else CloneLog.allStats()
            activity?.runOnUiThread {
                if (!isAdded) return@runOnUiThread
                if (stats.sessionCount == 0 && stats.sizeBytes == 0L) {
                    toast(R.string.log_no_logs_to_clear)
                    return@runOnUiThread
                }
                val message = if (currentSpace) {
                    getString(
                        R.string.log_clear_current_space_confirm,
                        getString(R.string.space_name, userId + 1),
                        stats.sessionCount,
                        LogCapture.formatSize(stats.sizeBytes)
                    )
                } else {
                    getString(
                        R.string.log_clear_all_spaces_confirm,
                        stats.sessionCount,
                        LogCapture.formatSize(stats.sizeBytes)
                    )
                }
                MaterialAlertDialogBuilder(requireContext())
                    .setTitle(
                        if (currentSpace) R.string.log_clear_current_space
                        else R.string.log_clear_all_spaces
                    )
                    .setMessage(message)
                    .setPositiveButton(R.string.done) { _, _ ->
                        thread {
                            if (currentSpace) {
                                CloneLog.clearSpaceLogs(userId)
                            } else {
                                CloneLog.clearAllLogs()
                            }
                            activity?.runOnUiThread {
                                if (!isAdded) return@runOnUiThread
                                toast(R.string.log_cleared)
                                onDone()
                            }
                        }
                    }
                    .setNegativeButton(R.string.cancel, null)
                    .show()
            }
        }
    }

    private fun initAbout() {
        val versionPreference: Preference = findPreference("about_version")!!
        versionPreference.summary = UpdateChecker.currentVersion(requireContext())
        val updatePreference: Preference = findPreference("check_update")!!
        updatePreference.setOnPreferenceClickListener {
            UpdateChecker.check(requireActivity(), manual = true)
            true
        }
    }

    private fun initDeviceProfile() {
        val userId = arguments?.getInt(SettingActivity.EXTRA_USER_ID, 0) ?: 0
        val profilePreference: Preference = findPreference("device_profile")!!
        fun refresh() {
            val profile = CloneSpaceCore.get().getDeviceProfile(userId)
            profilePreference.summary = getString(
                R.string.device_profile_summary,
                getString(R.string.space_name, userId + 1),
                profile.displayModel(),
                profile.release,
                profile.androidId.take(8)
            )
        }
        deviceProfileRefresh = { refresh() }
        refresh()
        profilePreference.setOnPreferenceClickListener {
            showDeviceModelPicker(userId) { refresh() }
            true
        }
        findPreference<Preference>("device_profile_editor")?.setOnPreferenceClickListener {
            DeviceProfileEditorActivity.startForSpace(requireContext(), userId)
            true
        }
        val regeneratePreference: Preference = findPreference("device_profile_regenerate")!!
        regeneratePreference.setOnPreferenceClickListener {
            MaterialDialog(requireContext()).show {
                title(res = R.string.device_profile_regenerate_title)
                message(res = R.string.device_profile_regenerate_message)
                positiveButton(res = R.string.done) {
                    CloneSpaceCore.get().regenerateDeviceProfile(userId)
                    refresh()
                    toast(R.string.restart_module)
                }
                negativeButton(res = R.string.cancel)
            }
            true
        }
    }

    private fun initMaintenance() {
        val userId = arguments?.getInt(SettingActivity.EXTRA_USER_ID, 0) ?: 0
        val ramPref = findPreference<Preference>("ram_cleaner")
        val repairPref = findPreference<Preference>("one_key_repair")

        fun refreshRam() {
            if (ramPref == null) return
            thread {
                val spaceRunning = try {
                    CloneSpaceCore.get().getRunningProcessCount(userId)
                } catch (_: Throwable) {
                    0
                }
                val totalRunning = try {
                    CloneSpaceCore.get().getRunningProcessCount(-1)
                } catch (_: Throwable) {
                    0
                }
                activity?.runOnUiThread {
                    if (!isAdded) return@runOnUiThread
                    ramPref.summary = getString(
                        R.string.ram_cleaner_summary,
                        spaceRunning,
                        totalRunning
                    )
                }
            }
        }
        ramCleanerRefresh = { refreshRam() }
        refreshRam()

        ramPref?.setOnPreferenceClickListener {
            thread {
                val spaceRunning = try {
                    CloneSpaceCore.get().getRunningProcessCount(userId)
                } catch (_: Throwable) {
                    0
                }
                val totalRunning = try {
                    CloneSpaceCore.get().getRunningProcessCount(-1)
                } catch (_: Throwable) {
                    0
                }
                activity?.runOnUiThread {
                    if (!isAdded) return@runOnUiThread
                    val options = arrayOf(
                        getString(
                            R.string.ram_cleaner_option_space,
                            getString(R.string.space_name, userId + 1),
                            spaceRunning
                        ),
                        getString(R.string.ram_cleaner_option_all, totalRunning)
                    )
                    MaterialAlertDialogBuilder(requireContext())
                        .setTitle(R.string.ram_cleaner_title)
                        .setItems(options) { _, which ->
                            thread {
                                val killed = try {
                                    if (which == 0) {
                                        CloneSpaceCore.get().killAllApps(userId)
                                    } else {
                                        CloneSpaceCore.get().killAllAppsAllSpaces()
                                    }
                                } catch (_: Throwable) {
                                    0
                                }
                                activity?.runOnUiThread {
                                    if (!isAdded) return@runOnUiThread
                                    if (killed > 0) {
                                        toast(getString(R.string.ram_cleaner_done, killed))
                                    } else {
                                        toast(R.string.ram_cleaner_none)
                                    }
                                    refreshRam()
                                }
                            }
                        }
                        .setNegativeButton(R.string.cancel, null)
                        .show()
                }
            }
            true
        }

        repairPref?.setOnPreferenceClickListener {
            MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.one_key_repair_title)
                .setMessage(
                    getString(
                        R.string.one_key_repair_space_confirm,
                        getString(R.string.space_name, userId + 1)
                    )
                )
                .setPositiveButton(R.string.done) { _, _ ->
                    repairPref.isEnabled = false
                    toast(R.string.one_key_repair_running)
                    thread {
                        val report = CloneSpaceCore.get().repairSpace(userId)
                        activity?.runOnUiThread {
                            if (!isAdded) return@runOnUiThread
                            repairPref.isEnabled = true
                            toast(
                                getString(
                                    R.string.one_key_repair_space_done,
                                    report.appsRepaired,
                                    LogCapture.formatSize(report.bytesCleared),
                                    report.apksFixed,
                                    report.libsExtracted
                                )
                            )
                            refreshRam()
                        }
                    }
                }
                .setNegativeButton(R.string.cancel, null)
                .show()
            true
        }
    }

    private fun showDeviceModelPicker(userId: Int, onApplied: () -> Unit) {
        val names = Array(DeviceProfile.catalogSize()) { DeviceProfile.catalogDisplayName(it) }
        val current = CloneSpaceCore.get().getDeviceProfile(userId).catalogIndex()
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.device_profile_choose_title)
            .setSingleChoiceItems(names, current) { dialog, which ->
                dialog.dismiss()
                if (which == current) return@setSingleChoiceItems
                MaterialDialog(requireContext()).show {
                    title(res = R.string.device_profile_apply_title)
                    message(text = getString(
                        R.string.device_profile_apply_message, names[which]))
                    positiveButton(res = R.string.done) {
                        CloneSpaceCore.get().setDeviceProfileModel(userId, which)
                        onApplied()
                        toast(R.string.restart_module)
                    }
                    negativeButton(res = R.string.cancel)
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun initAppLock() {
        val enablePref: SwitchPreferenceCompat = findPreference("app_lock_enable")!!
        val changePref: Preference = findPreference("app_lock_change")!!
        val biometricPref: SwitchPreferenceCompat = findPreference("app_lock_biometric")!!

        enablePref.setOnPreferenceChangeListener { _, newValue ->
            val mode = if (newValue == true) LockActivity.MODE_SETUP else LockActivity.MODE_VERIFY
            pendingLockAction = mode
            lockLauncher.launch(
                Intent(requireContext(), LockActivity::class.java)
                    .putExtra(LockActivity.EXTRA_MODE, mode)
            )
            // State only changes after LockActivity succeeds; refreshAppLock syncs the switch.
            false
        }
        changePref.setOnPreferenceClickListener {
            pendingLockAction = LockActivity.MODE_CHANGE
            lockLauncher.launch(
                Intent(requireContext(), LockActivity::class.java)
                    .putExtra(LockActivity.EXTRA_MODE, LockActivity.MODE_CHANGE)
            )
            true
        }
        biometricPref.setOnPreferenceChangeListener { _, newValue ->
            if (newValue == true && !AppLockManager.isBiometricAvailable(requireContext())) {
                toast(R.string.app_lock_biometric_unavailable)
                return@setOnPreferenceChangeListener false
            }
            AppLockManager.setBiometricEnabled(requireContext(), newValue == true)
            true
        }
        refreshAppLock()
    }

    private fun refreshAppLock() {
        if (!isAdded) return
        val ctx = requireContext()
        val enabled = AppLockManager.isEnabled(ctx)
        val enablePref: SwitchPreferenceCompat = findPreference("app_lock_enable") ?: return
        val changePref: Preference = findPreference("app_lock_change") ?: return
        val biometricPref: SwitchPreferenceCompat =
            findPreference("app_lock_biometric") ?: return
        enablePref.isChecked = enabled
        changePref.isVisible = enabled
        val biometricAvailable = AppLockManager.isBiometricAvailable(ctx)
        biometricPref.isVisible = enabled
        // Keep the row enabled even without enrolled biometrics so tapping
        // it explains why instead of silently doing nothing.
        biometricPref.isEnabled = true
        biometricPref.isChecked = enabled && biometricAvailable &&
            AppLockManager.isBiometricEnabled(ctx)
        biometricPref.summary = getString(
            if (biometricAvailable) R.string.app_lock_biometric_summary
            else R.string.app_lock_biometric_unavailable
        )
    }

    /**
     * GMS is a per-space setting, so its switch lives in the current-space
     * group (no separate GMS page). Toggling installs/removes the Google
     * services environment in this space only; running clones are stopped
     * so they re-check Play services availability on reopen.
     */
    private fun initGms() {
        val userId = arguments?.getInt(SettingActivity.EXTRA_USER_ID, 0) ?: 0
        val pref: SwitchPreferenceCompat = findPreference("gms_enable") ?: return

        fun refresh() {
            if (!CloneSpaceCore.get().isSupportGms) {
                pref.isChecked = false
                pref.summary = getString(R.string.no_gms)
                pref.isEnabled = false
                return
            }
            val installed = CloneSpaceCore.get().isInstallGms(userId)
            pref.isChecked = installed
            pref.summary = if (installed) {
                getString(
                    R.string.gms_status_installed,
                    CloneSpaceCore.get().getGmsVersion(userId) ?: ""
                )
            } else {
                getString(R.string.gms_status_not_installed)
            }
        }
        refresh()

        pref.setOnPreferenceChangeListener { _, newValue ->
            val enable = newValue == true
            MaterialDialog(requireContext()).show {
                title(if (enable) R.string.enable_gms else R.string.disable_gms)
                message(if (enable) R.string.enable_gms_hint else R.string.disable_gms_hint)
                positiveButton(R.string.done) {
                    pref.isEnabled = false
                    thread {
                        val core = CloneSpaceCore.get()
                        val result = if (enable) {
                            val r = core.installGms(userId)
                            if (r.success) stopClonesInSpace(userId)
                            if (r.success) getString(R.string.gms_install_done_restart)
                            else getString(R.string.install_fail, r.msg)
                        } else {
                            val ok = core.uninstallGms(userId)
                            if (ok) stopClonesInSpace(userId)
                            getString(
                                if (ok) R.string.uninstall_success
                                else R.string.uninstall_fail
                            )
                        }
                        activity?.runOnUiThread {
                            if (!isAdded) return@runOnUiThread
                            pref.isEnabled = true
                            refresh()
                            toast(result)
                        }
                    }
                }
                negativeButton(R.string.cancel)
            }
            // Switch state only changes after install/uninstall finishes.
            false
        }
    }

    private fun stopClonesInSpace(userId: Int) {
        try {
            CloneSpaceCore.get().getInstalledPackages(0, userId).forEach { pi ->
                CloneSpaceCore.get().stopPackage(pi.packageName, userId)
            }
        } catch (ignored: Throwable) {
        }
    }

    private fun invalidHideState(block: () -> Preference) {
        val pref = block()
        pref.setOnPreferenceChangeListener { preference, newValue ->
            val tmpHide = (newValue == true)
            when (preference.key) {
                "root_hide" -> {

                    AppManager.mCloneSpaceLoader.invalidHideRoot(tmpHide)
                }
                "daemon_enable" -> {
                    AppManager.mCloneSpaceLoader.invalidDaemonEnable(tmpHide)
                }
                "disable_flag_secure" -> {
                    AppManager.mCloneSpaceLoader.invalidDisableFlagSecure(tmpHide)
                }
            }

            toast(R.string.restart_module)
            return@setOnPreferenceChangeListener true
        }
    }
}
