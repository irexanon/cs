package com.silospace.app.view.setting

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.util.Log
import androidx.activity.result.contract.ActivityResultContracts
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.preference.Preference
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceGroupAdapter
import androidx.preference.PreferenceScreen
import androidx.preference.PreferenceViewHolder
import androidx.preference.SwitchPreferenceCompat
import androidx.preference.PreferenceFragmentCompat
import androidx.recyclerview.widget.RecyclerView
import com.silospace.engine.CloneSpaceCore
import com.silospace.engine.core.device.DeviceProfile
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.silospace.app.R
import com.silospace.app.app.AppManager
import com.silospace.app.util.toast
import com.afollestad.materialdialogs.MaterialDialog
import com.silospace.app.util.AppLockManager
import com.silospace.app.util.UpdateChecker
import com.silospace.app.util.independent.IndependentSigningKey
import com.silospace.app.util.independent.IndependentStore
import java.security.MessageDigest
import com.silospace.app.view.lock.LockActivity
import com.silospace.engine.core.log.CloneLog
import com.silospace.app.view.log.LogCapture
import com.silospace.app.view.log.ShellLogs
import com.silospace.app.view.switcher.FloatingSwitcherManager
import kotlin.concurrent.thread

class SettingFragment : PreferenceFragmentCompat() {

    private var pendingLockAction: String? = null
    private var logStatsRefresh: (() -> Unit)? = null
    private var deviceProfileRefresh: (() -> Unit)? = null
    private var ramCleanerRefresh: (() -> Unit)? = null

    /** Export password held only until the SAF picker returns; wiped after. */
    private var pendingExportPassword: CharArray? = null

    private val exportKeyDocumentLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val password = pendingExportPassword
        pendingExportPassword = null
        val uri = result.data?.data
        if (password == null || result.resultCode != Activity.RESULT_OK || uri == null) {
            password?.fill(0.toChar())
            return@registerForActivityResult
        }
        val ctx = context?.applicationContext ?: run {
            password.fill(0.toChar())
            return@registerForActivityResult
        }
        thread {
            val error = try {
                val out = ctx.contentResolver.openOutputStream(uri, "wt")
                    ?: throw IllegalStateException("cannot open export destination")
                out.use { IndependentSigningKey.exportBackup(ctx, password, it) }
                null
            } catch (e: Exception) {
                Log.e(TAG, "independent key export failed", e)
                e
            } finally {
                password.fill(0.toChar())
            }
            activity?.runOnUiThread {
                if (!isAdded) return@runOnUiThread
                toast(
                    if (error == null) R.string.independent_key_export_done
                    else R.string.independent_key_export_failed
                )
                refreshIndependentKeySummary()
            }
        }
    }

    private val importKeyDocumentLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val uri = result.data?.data
        if (result.resultCode != Activity.RESULT_OK || uri == null) {
            return@registerForActivityResult
        }
        showKeyPasswordDialog(
            titleRes = R.string.independent_key_import,
            messageRes = R.string.independent_key_import_password_message,
            confirmField = false
        ) { password -> parseAndConfirmKeyImport(uri, password) }
    }

    companion object {
        const val ARG_DEVELOPER = "developer"
        private const val TAG = "SettingFragment"
        private const val KEY_BACKUP_FILE_NAME = "clonespace-independent-key.csikb"
    }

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

    private val overlayPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        val ctx = context ?: return@registerForActivityResult
        if (FloatingSwitcherManager.hasOverlayPermission(ctx)) {
            FloatingSwitcherManager.setEnabled(ctx, true)
            FloatingSwitcherManager.start(ctx)
        } else {
            FloatingSwitcherManager.setEnabled(ctx, false)
            FloatingSwitcherManager.stop(ctx)
        }
        refreshFloatingSwitcher()
    }

    override fun onResume() {
        super.onResume()
        // Log sizes, device profile, and live running count may have changed while away.
        logStatsRefresh?.invoke()
        deviceProfileRefresh?.invoke()
        ramCleanerRefresh?.invoke()
        refreshIndependentKeySummary()
        refreshFloatingSwitcher()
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
        "device_profile_regenerate", "device_profile_editor", "app_lock_change",
        "check_update", "log_clear_all_spaces", "independent_key_export",
        "floating_switcher_enable" ->
            R.drawable.bg_set_icon_violet
        "app_lock_biometric", "gms_enable", "disable_flag_secure",
        "independent_key_import" ->
            R.drawable.bg_set_icon_blue
        "root_hide", "one_key_repair" -> R.drawable.bg_set_icon_green
        "daemon_enable", "ram_cleaner" -> R.drawable.bg_set_icon_orange
        else -> R.drawable.bg_set_icon_indigo
    }

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        // Developer options is a sub-page with its own preference
        // resource: logs, self-check and the signing key live there
        // instead of cluttering the main settings list.
        val developer = arguments?.getBoolean(ARG_DEVELOPER, false) == true
        setPreferencesFromResource(
            if (developer) R.xml.setting_developer else R.xml.setting, rootKey
        )
        if (developer) {
            initLogManagement()
            initIndependentKey()
            return
        }

        initGms()
        initDeviceProfile()
        initMaintenance()
        initAppLock()
        initFloatingSwitcher()
        initAbout()
        findPreference<Preference>("developer_options")
            ?.setOnPreferenceClickListener {
                (activity as? SettingActivity)?.openDeveloperOptions()
                true
            }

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
            val ctx = context?.applicationContext ?: return
            thread {
                val hostSpace = CloneLog.spaceStats(userId)
                val hostAll = CloneLog.allStats()
                var curSessions = 0
                var curBytes = 0L
                var allSessions = 0
                var allBytes = 0L
                try {
                    for (shell in IndependentStore.listAllInstances(ctx)) {
                        val st = ShellLogs.stats(ctx, shell.packageName, shell.orig)
                        allSessions += st.sessionCount
                        allBytes += st.sizeBytes
                        if (shell.userId == userId) {
                            curSessions += st.sessionCount
                            curBytes += st.sizeBytes
                        }
                    }
                } catch (_: Exception) {
                }
                val spaceStats = CloneLog.logStats(
                    hostSpace.sizeBytes + curBytes,
                    hostSpace.sessionCount + curSessions,
                    hostSpace.appCount
                )
                val allStats = CloneLog.logStats(
                    hostAll.sizeBytes + allBytes,
                    hostAll.sessionCount + allSessions,
                    hostAll.appCount
                )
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
        val ctx = context?.applicationContext ?: return
        thread {
            // Shell clones keep logs in their own uid's directory;
            // host-only stats/clear left them untouched.
            val shells = try {
                if (currentSpace) IndependentStore.listInstances(ctx, userId)
                else IndependentStore.listAllInstances(ctx)
            } catch (_: Exception) {
                emptyList()
            }
            val hostStats = if (currentSpace) CloneLog.spaceStats(userId) else CloneLog.allStats()
            var shellSessions = 0
            var shellBytes = 0L
            for (shell in shells) {
                val st = ShellLogs.stats(ctx, shell.packageName, shell.orig)
                shellSessions += st.sessionCount
                shellBytes += st.sizeBytes
            }
            val stats = CloneLog.logStats(
                hostStats.sizeBytes + shellBytes,
                hostStats.sessionCount + shellSessions,
                hostStats.appCount
            )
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
                            for (shell in shells) {
                                ShellLogs.clearAll(ctx, shell.packageName, shell.orig)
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

    // ---- Independent signing key backup ----

    private fun initIndependentKey() {
        findPreference<Preference>("independent_key_export")
            ?.setOnPreferenceClickListener {
                startKeyExport()
                true
            }
        findPreference<Preference>("independent_key_import")
            ?.setOnPreferenceClickListener {
                MaterialAlertDialogBuilder(requireContext())
                    .setTitle(R.string.independent_key_import)
                    .setMessage(R.string.independent_key_import_warning)
                    .setPositiveButton(R.string.independent_key_import_choose) { _, _ ->
                        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                            addCategory(Intent.CATEGORY_OPENABLE)
                            // .csikb has no registered MIME type; providers
                            // report it inconsistently, so accept anything
                            // and validate the file contents instead.
                            type = "*/*"
                        }
                        importKeyDocumentLauncher.launch(intent)
                    }
                    .setNegativeButton(R.string.cancel, null)
                    .show()
                true
            }
        refreshIndependentKeySummary()
    }

    private fun refreshIndependentKeySummary() {
        if (!isAdded) return
        val exportPref = findPreference<Preference>("independent_key_export")
            ?: return
        val ctx = requireContext()
        exportPref.summary = try {
            when (IndependentSigningKey.keyState(ctx)) {
                IndependentSigningKey.KeyState.NONE ->
                    getString(R.string.independent_key_state_none)
                IndependentSigningKey.KeyState.LEGACY_NON_EXPORTABLE ->
                    getString(R.string.independent_key_state_legacy)
                IndependentSigningKey.KeyState.EXPORTABLE -> {
                    val cert = IndependentSigningKey.existingCertificate(ctx)
                    if (cert == null) {
                        getString(R.string.independent_key_state_none)
                    } else {
                        getString(
                            R.string.independent_key_state_exportable,
                            shortFingerprint(cert)
                        )
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "independent key state failed", e)
            getString(R.string.independent_key_state_error)
        }
    }

    private fun shortFingerprint(
        certificate: java.security.cert.X509Certificate
    ): String = IndependentSigningKey.fingerprint(certificate).take(23) + "…"

    private fun startKeyExport() {
        val ctx = requireContext()
        val state = try {
            IndependentSigningKey.keyState(ctx)
        } catch (e: Exception) {
            Log.e(TAG, "independent key state failed", e)
            toast(R.string.independent_key_state_error)
            return
        }
        if (state == IndependentSigningKey.KeyState.LEGACY_NON_EXPORTABLE) {
            // P1 keys live in AndroidKeyStore and can never leave it. The
            // only path to a backup is a new identity, which orphans
            // updates of copies signed by the old one: say so plainly.
            MaterialAlertDialogBuilder(ctx)
                .setTitle(R.string.independent_key_legacy_title)
                .setMessage(R.string.independent_key_legacy_message)
                .setPositiveButton(R.string.independent_key_switch_action) { _, _ ->
                    thread {
                        val error = try {
                            IndependentSigningKey.switchToExportableKey(
                                ctx.applicationContext
                            )
                            null
                        } catch (e: Exception) {
                            Log.e(TAG, "switch to exportable key failed", e)
                            e
                        }
                        activity?.runOnUiThread {
                            if (!isAdded) return@runOnUiThread
                            refreshIndependentKeySummary()
                            if (error == null) {
                                showExportPasswordDialog()
                            } else {
                                toast(R.string.independent_key_export_failed)
                            }
                        }
                    }
                }
                .setNegativeButton(R.string.cancel, null)
                .show()
            return
        }
        showExportPasswordDialog()
    }

    private fun showExportPasswordDialog() {
        showKeyPasswordDialog(
            titleRes = R.string.independent_key_export,
            messageRes = R.string.independent_key_export_warning,
            confirmField = true
        ) { password ->
            pendingExportPassword?.fill(0.toChar())
            pendingExportPassword = password
            val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "application/octet-stream"
                putExtra(Intent.EXTRA_TITLE, KEY_BACKUP_FILE_NAME)
            }
            exportKeyDocumentLauncher.launch(intent)
        }
    }

    /**
     * Password entry with the cream pill fields used elsewhere. Validation
     * errors keep the dialog open; the password is handed over as a
     * CharArray the caller wipes after use.
     */
    private fun showKeyPasswordDialog(
        titleRes: Int,
        messageRes: Int,
        confirmField: Boolean,
        onPassword: (CharArray) -> Unit
    ) {
        val ctx = requireContext()
        val density = resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()

        fun passwordField(hintRes: Int): EditText = EditText(ctx).apply {
            hint = getString(hintRes)
            inputType = InputType.TYPE_CLASS_TEXT or
                InputType.TYPE_TEXT_VARIATION_PASSWORD
            setBackgroundResource(R.drawable.bg_search)
            setPadding(dp(16), dp(12), dp(16), dp(12))
            setTextColor(ctx.getColor(R.color.primary_text))
            setHintTextColor(ctx.getColor(R.color.secondary_text))
            textSize = 15f
        }

        val passwordField = passwordField(R.string.independent_key_password_hint)
        val confirmPasswordField =
            if (confirmField) passwordField(R.string.independent_key_password_confirm_hint)
            else null
        val container = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(8), dp(24), 0)
            addView(passwordField)
            confirmPasswordField?.let {
                addView(it, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(12) })
            }
        }

        val dialog = MaterialAlertDialogBuilder(ctx)
            .setTitle(titleRes)
            .setMessage(messageRes)
            .setView(container)
            .setPositiveButton(R.string.done, null)
            .setNegativeButton(R.string.cancel, null)
            .show()
        dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE)
            .setOnClickListener {
                val password = passwordField.text.toString()
                when {
                    password.length < 8 -> passwordField.error =
                        getString(R.string.independent_key_password_too_short)
                    confirmPasswordField != null &&
                        confirmPasswordField.text.toString() != password ->
                        confirmPasswordField.error =
                            getString(R.string.independent_key_password_mismatch)
                    else -> {
                        val chars = password.toCharArray()
                        passwordField.text.clear()
                        confirmPasswordField?.text?.clear()
                        dialog.dismiss()
                        onPassword(chars)
                    }
                }
            }
    }

    private fun parseAndConfirmKeyImport(uri: Uri, password: CharArray) {
        val ctx = context?.applicationContext ?: run {
            password.fill(0.toChar())
            return
        }
        thread {
            val parsed = try {
                val input = ctx.contentResolver.openInputStream(uri)
                    ?: throw IllegalStateException("cannot open backup file")
                input.use { IndependentSigningKey.parseBackup(password, it) }
            } catch (e: Exception) {
                Log.w(TAG, "independent key backup parse failed: ${e.message}")
                null
            } finally {
                password.fill(0.toChar())
            }
            activity?.runOnUiThread {
                if (!isAdded) return@runOnUiThread
                if (parsed == null) {
                    toast(R.string.independent_key_import_failed)
                } else {
                    confirmKeyImport(parsed)
                }
            }
        }
    }

    private fun confirmKeyImport(backup: IndependentSigningKey.ParsedBackup) {
        val ctx = requireContext()
        val currentCert = try {
            IndependentSigningKey.existingCertificate(ctx)
        } catch (e: Exception) {
            Log.e(TAG, "existing certificate failed", e)
            null
        }
        if (currentCert != null &&
            MessageDigest.isEqual(currentCert.encoded, backup.certificate.encoded)
        ) {
            toast(R.string.independent_key_import_same)
            return
        }
        // Impact preview: installed copies signed by the imported identity
        // become updatable again; copies signed by anything else stop being
        // updatable in place once the identity switches.
        var matching = 0
        var mismatching = 0
        try {
            for (instance in IndependentStore.listAllInstances(ctx)) {
                val cert = IndependentStore.installedSigningCertificate(
                    ctx, instance.packageName
                ) ?: continue
                if (MessageDigest.isEqual(cert, backup.certificate.encoded)) {
                    matching++
                } else {
                    mismatching++
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "key import impact count failed", e)
        }
        MaterialAlertDialogBuilder(ctx)
            .setTitle(R.string.independent_key_import)
            .setMessage(
                getString(
                    R.string.independent_key_import_confirm_message,
                    shortFingerprint(backup.certificate),
                    matching,
                    mismatching
                )
            )
            .setPositiveButton(R.string.independent_key_import_action) { _, _ ->
                thread {
                    val error = try {
                        IndependentSigningKey.applyBackup(
                            ctx.applicationContext, backup
                        )
                        null
                    } catch (e: Exception) {
                        Log.e(TAG, "independent key import failed", e)
                        e
                    }
                    activity?.runOnUiThread {
                        if (!isAdded) return@runOnUiThread
                        toast(
                            if (error == null) R.string.independent_key_import_done
                            else R.string.independent_key_import_failed
                        )
                        refreshIndependentKeySummary()
                    }
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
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

    private fun initFloatingSwitcher() {
        val pref = findPreference<SwitchPreferenceCompat>(
            FloatingSwitcherManager.PREF_KEY_ENABLED
        ) ?: return
        refreshFloatingSwitcher()
        pref.setOnPreferenceChangeListener { _, newValue ->
            val ctx = context ?: return@setOnPreferenceChangeListener false
            val enable = newValue == true
            if (!enable) {
                FloatingSwitcherManager.setEnabled(ctx, false)
                FloatingSwitcherManager.stop(ctx)
                return@setOnPreferenceChangeListener true
            }
            if (FloatingSwitcherManager.hasOverlayPermission(ctx)) {
                FloatingSwitcherManager.setEnabled(ctx, true)
                FloatingSwitcherManager.start(ctx)
                return@setOnPreferenceChangeListener true
            }
            MaterialAlertDialogBuilder(ctx)
                .setTitle(R.string.floating_switcher_permission_title)
                .setMessage(R.string.floating_switcher_permission_message)
                .setPositiveButton(R.string.grant_permission) { _, _ ->
                    try {
                        val intent = Intent(
                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:${ctx.packageName}")
                        )
                        overlayPermissionLauncher.launch(intent)
                    } catch (e: Exception) {
                        Log.w(TAG, "Failed to open overlay settings: ${e.message}")
                    }
                }
                .setNegativeButton(R.string.cancel, null)
                .show()
            false
        }
    }

    private fun refreshFloatingSwitcher() {
        if (!isAdded) return
        val ctx = context ?: return
        val pref = findPreference<SwitchPreferenceCompat>(
            FloatingSwitcherManager.PREF_KEY_ENABLED
        ) ?: return
        val permitted = FloatingSwitcherManager.hasOverlayPermission(ctx)
        val enabled = FloatingSwitcherManager.isEnabled(ctx)
        if (enabled && !permitted) {
            FloatingSwitcherManager.setEnabled(ctx, false)
            FloatingSwitcherManager.stop(ctx)
        }
        pref.isChecked = enabled && permitted
    }
}
