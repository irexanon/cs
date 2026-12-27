package com.onebitmonochrome.blacksbbox.view.setting

import android.app.Activity
import android.content.res.ColorStateList
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.ColorRes
import androidx.annotation.DrawableRes
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.fragment.app.Fragment
import androidx.preference.PreferenceManager
import com.onebitmonochrome.blacksbbox.R
import com.onebitmonochrome.blacksbbox.databinding.FragmentSettingsExpressiveBinding
import com.onebitmonochrome.blacksbbox.databinding.ItemM3eSettingRowBinding
import com.onebitmonochrome.blacksbbox.util.AppLockManager
import com.onebitmonochrome.blacksbbox.util.ClonePermissionManager
import com.onebitmonochrome.blacksbbox.util.ExpressiveMotion
import com.onebitmonochrome.blacksbbox.util.ExpressiveSheet
import com.onebitmonochrome.blacksbbox.util.LanguageManager
import com.onebitmonochrome.blacksbbox.util.SwiftSpaceBackup
import com.onebitmonochrome.blacksbbox.util.ThemeManager
import com.onebitmonochrome.blacksbbox.util.UpdateChecker
import com.onebitmonochrome.blacksbbox.util.toast
import com.onebitmonochrome.blacksbbox.view.fake.FakeManagerActivity
import com.onebitmonochrome.blacksbbox.view.gms.GmsManagerActivity
import com.onebitmonochrome.blacksbbox.view.lock.LockActivity
import com.onebitmonochrome.blacksbbox.view.log.LogActivity
import com.onebitmonochrome.blacksbbox.view.autotest.AutoTestActivity
import com.onebitmonochrome.blacksbbox.view.permissions.PermissionsActivity
import top.niunaijun.blackbox.BlackBoxCore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Clean, simplified Settings screen with 3 focused sections.
 */
class SettingFragment : Fragment() {

    private var _binding: FragmentSettingsExpressiveBinding? = null
    private val binding get() = _binding!!

    private val verifyDisableLockLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val ctx = context ?: return@registerForActivityResult
            AppLockManager.disable(ctx)
            toast(R.string.app_lock_disabled_toast)
            rebuildSections()
        }
    }

    private val exportBackupLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        val ctx = context ?: return@registerForActivityResult
        val ok = SwiftSpaceBackup.exportToUri(ctx, uri)
        toast(if (ok) R.string.backup_export_success else R.string.backup_export_failed)
    }

    private val importBackupLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        val ctx = context ?: return@registerForActivityResult
        val stats = SwiftSpaceBackup.importFromUri(ctx, uri)
        if (stats != null) {
            toast(
                getString(
                    R.string.backup_import_success,
                    stats.favoritesAdded,
                    stats.badgesRestored,
                    stats.labelsRestored
                )
            )
            rebuildSections()
        } else {
            toast(R.string.backup_import_failed)
        }
    }

    private data class RowSpec(
        val title: String,
        val subtitle: String,
        @DrawableRes val icon: Int,
        @ColorRes val badgeBg: Int = R.color.primary_container,
        @ColorRes val iconTint: Int = R.color.on_primary_container,
        val badge: String? = null,
        @ColorRes val badgeColor: Int = R.color.primary_container,
        @ColorRes val badgeTextColor: Int = R.color.on_primary_container,
        val isSwitch: Boolean = false,
        val checked: Boolean = false,
        val showChevron: Boolean = true,
        val onToggle: ((Boolean) -> Boolean)? = null,
        val onClick: (() -> Unit)? = null
    )

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentSettingsExpressiveBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.heroVersion.text = "v${appVersionName()}"
        rebuildSections()
    }

    override fun onResume() {
        super.onResume()
        if (_binding != null) {
            rebuildSections()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    private fun rebuildSections() {
        val ctx = context ?: return
        val root = binding.sectionsRoot
        root.removeAllViews()
        val sp = PreferenceManager.getDefaultSharedPreferences(ctx)

        // 1. Core Features
        val hasPin = AppLockManager.hasPin(ctx)
        val permsOk = ClonePermissionManager.isAllFilesGranted() &&
            ClonePermissionManager.areNotificationsEnabled(ctx)
        addSection(
            root,
            getString(R.string.settings_section_services),
            listOf(
                RowSpec(
                    title = getString(R.string.gms_manager),
                    subtitle = if (BlackBoxCore.get().isSupportGms) getString(R.string.settings_gms_subtitle) else getString(R.string.no_gms),
                    icon = R.drawable.ic_gms_cloud,
                    onClick = { GmsManagerActivity.start(ctx) }
                ),
                RowSpec(
                    title = getString(R.string.fake_location_title),
                    subtitle = getString(R.string.settings_fake_gps_subtitle),
                    icon = R.drawable.ic_location_pin,
                    onClick = { FakeManagerActivity.start(ctx, -1) }
                ),
                RowSpec(
                    title = getString(R.string.app_lock_title),
                    subtitle = getString(if (hasPin) R.string.app_lock_on_summary else R.string.app_lock_off_summary),
                    icon = R.drawable.ic_lock_shield,
                    badge = getString(if (hasPin) R.string.status_on else R.string.status_off),
                    badgeColor = if (hasPin) R.color.primary_container else R.color.surface_container_high,
                    badgeTextColor = if (hasPin) R.color.on_primary_container else R.color.secondary_text,
                    onClick = { handleAppLockClick() }
                ),
                RowSpec(
                    title = getString(R.string.permissions_title),
                    subtitle = getString(R.string.permissions_subtitle),
                    icon = R.drawable.ic_permissions_shield,
                    badge = getString(if (permsOk) R.string.perm_status_allowed else R.string.perm_status_open),
                    badgeColor = if (permsOk) R.color.primary_container else R.color.surface_container_high,
                    badgeTextColor = if (permsOk) R.color.on_primary_container else R.color.secondary_text,
                    onClick = { PermissionsActivity.start(ctx) }
                )
            )
        )

        // 2. Preferences
        val themeLabel = when (ThemeManager.current(ctx)) {
            ThemeManager.LIGHT -> getString(R.string.theme_light)
            ThemeManager.DARK -> getString(R.string.theme_dark)
            else -> getString(R.string.theme_system)
        }
        val langLabel = when (LanguageManager.current(ctx)) {
            LanguageManager.ENGLISH -> getString(R.string.language_english)
            LanguageManager.CHINESE -> getString(R.string.language_chinese)
            else -> getString(R.string.language_system)
        }
        addSection(
            root,
            getString(R.string.settings_section_appearance),
            listOf(
                RowSpec(
                    title = getString(R.string.theme_title),
                    subtitle = getString(R.string.settings_theme_subtitle),
                    icon = R.drawable.ic_palette_badge,
                    badge = themeLabel,
                    onClick = { showThemeSheet() }
                ),
                RowSpec(
                    title = getString(R.string.language_title),
                    subtitle = getString(R.string.settings_language_subtitle),
                    icon = R.drawable.ic_language,
                    badge = langLabel,
                    onClick = { showLanguageSheet() }
                ),
                RowSpec(
                    title = getString(R.string.daemon_enable),
                    subtitle = getString(R.string.settings_daemon_subtitle),
                    icon = R.drawable.ic_boost_bolt,
                    isSwitch = true,
                    checked = sp.getBoolean("daemon_enable", false),
                    showChevron = false,
                    onToggle = { enabled ->
                        sp.edit().putBoolean("daemon_enable", enabled).apply()
                        toast(R.string.restart_module)
                        true
                    }
                )
            )
        )

        // 3. Data & Support
        addSection(
            root,
            getString(R.string.settings_section_controls),
            listOf(
                RowSpec(
                    title = getString(R.string.tool_backup),
                    subtitle = getString(R.string.backup_sheet_subtitle),
                    icon = R.drawable.ic_backup_cloud,
                    onClick = { showBackupSheet() }
                ),
                RowSpec(
                    title = getString(R.string.auto_test_title),
                    subtitle = getString(R.string.auto_test_subtitle),
                    icon = R.drawable.ic_boost_bolt,
                    badge = getString(R.string.auto_test_badge),
                    onClick = { AutoTestActivity.start(ctx) }
                ),
                RowSpec(
                    title = getString(R.string.tool_diagnostics),
                    subtitle = getString(R.string.diagnostics_sheet_subtitle),
                    icon = R.drawable.ic_health_check,
                    onClick = { showDiagnosticsSheet() }
                ),
                RowSpec(
                    title = getString(R.string.check_updates_title),
                    subtitle = "SwiftSpace v${appVersionName()}",
                    icon = R.drawable.ic_update_spark,
                    onClick = { UpdateChecker.check(requireActivity()) }
                )
            )
        )
    }

    private fun addSection(parent: LinearLayout, title: String, rows: List<RowSpec>) {
        val ctx = requireContext()
        val header = TextView(ctx).apply {
            text = title
            textSize = 12.5f
            setTextColor(ContextCompat.getColor(ctx, R.color.primary))
            typeface = ResourcesCompat.getFont(ctx, R.font.fredoka)
            setPadding(dp(8), dp(10), dp(8), dp(8))
        }
        parent.addView(header)

        val inflater = LayoutInflater.from(ctx)
        rows.forEachIndexed { index, spec ->
            val row = ItemM3eSettingRowBinding.inflate(inflater, parent, false)
            val bgRes = when {
                rows.size == 1 -> R.drawable.bg_m3e_group_single
                index == 0 -> R.drawable.bg_m3e_group_top
                index == rows.lastIndex -> R.drawable.bg_m3e_group_bottom
                else -> R.drawable.bg_m3e_group_middle
            }
            row.root.setBackgroundResource(bgRes)
            if (index < rows.lastIndex) {
                (row.root.layoutParams as? LinearLayout.LayoutParams)?.bottomMargin = dp(2)
            } else {
                (row.root.layoutParams as? LinearLayout.LayoutParams)?.bottomMargin = dp(8)
            }

            row.rowTitle.text = spec.title
            row.rowSubtitle.text = spec.subtitle
            row.rowIcon.setImageResource(spec.icon)
            row.rowIconBg.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(ctx, spec.badgeBg))
            row.rowIcon.imageTintList = ColorStateList.valueOf(ContextCompat.getColor(ctx, spec.iconTint))

            if (!spec.badge.isNullOrBlank()) {
                row.rowBadge.visibility = View.VISIBLE
                row.rowBadge.text = spec.badge
                row.rowBadge.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(ctx, spec.badgeColor))
                row.rowBadge.setTextColor(ContextCompat.getColor(ctx, spec.badgeTextColor))
            } else {
                row.rowBadge.visibility = View.GONE
            }

            if (spec.isSwitch) {
                row.rowSwitch.visibility = View.VISIBLE
                row.rowChevron.visibility = View.GONE
                row.rowSwitch.isChecked = spec.checked
                row.rowSwitch.setOnCheckedChangeListener { buttonView, isChecked ->
                    val accepted = spec.onToggle?.invoke(isChecked) ?: true
                    if (!accepted) {
                        buttonView.setOnCheckedChangeListener(null)
                        buttonView.isChecked = !isChecked
                    }
                }
                row.root.setOnClickListener { row.rowSwitch.performClick() }
            } else {
                row.rowSwitch.visibility = View.GONE
                row.rowChevron.visibility = if (spec.showChevron) View.VISIBLE else View.GONE
                row.root.setOnClickListener { v ->
                    ExpressiveMotion.springPop(v, downScale = 0.98f) {
                        spec.onClick?.invoke()
                    }
                }
            }

            parent.addView(row.root)
        }
    }

    private fun showThemeSheet() {
        val ctx = requireContext()
        val current = ThemeManager.current(ctx)
        val sheet = ExpressiveSheet(ctx, getString(R.string.theme_title), getString(R.string.settings_theme_subtitle))
        listOf(
            Triple(ThemeManager.SYSTEM, R.string.theme_system, R.drawable.ic_update_spark),
            Triple(ThemeManager.LIGHT, R.string.theme_light, R.drawable.ic_palette_badge),
            Triple(ThemeManager.DARK, R.string.theme_dark, R.drawable.ic_lock_shield)
        ).forEach { (mode, labelRes, icon) ->
            sheet.action(
                label = getString(labelRes),
                iconRes = icon,
                badge = if (current == mode) getString(R.string.status_active) else null,
                selected = current == mode
            ) {
                PreferenceManager.getDefaultSharedPreferences(ctx).edit().putString(ThemeManager.KEY, mode).apply()
                ThemeManager.apply(mode)
                rebuildSections()
            }
        }
        sheet.show()
    }

    private fun showLanguageSheet() {
        val ctx = requireContext()
        val current = LanguageManager.current(ctx)
        val sheet = ExpressiveSheet(ctx, getString(R.string.language_title), getString(R.string.settings_language_subtitle))
        listOf(
            LanguageManager.SYSTEM to R.string.language_system,
            LanguageManager.ENGLISH to R.string.language_english,
            LanguageManager.CHINESE to R.string.language_chinese
        ).forEach { (mode, labelRes) ->
            sheet.action(
                label = getString(labelRes),
                iconRes = R.drawable.ic_language,
                badge = if (current == mode) getString(R.string.status_active) else null,
                selected = current == mode
            ) {
                LanguageManager.set(ctx, mode)
                requireActivity().recreate()
            }
        }
        sheet.show()
    }

    private fun handleAppLockClick() {
        val ctx = requireContext()
        if (!AppLockManager.hasPin(ctx)) {
            startActivity(LockActivity.setupIntent(ctx))
            return
        }
        val sheet = ExpressiveSheet(ctx, getString(R.string.app_lock_title), getString(R.string.app_lock_on_summary))
        sheet.action(R.string.app_lock_change_pin, R.drawable.ic_edit_round) {
            startActivity(LockActivity.setupIntent(ctx))
        }
        sheet.action(R.string.app_lock_disable, R.drawable.ic_delete_trash, destructive = true) {
            verifyDisableLockLauncher.launch(
                LockActivity.verifyIntent(ctx, getString(R.string.app_lock_disable_subtitle))
            )
        }
        sheet.show()
    }

    private fun showBackupSheet() {
        val ctx = requireContext()
        ExpressiveSheet(ctx, getString(R.string.backup_sheet_title), getString(R.string.backup_sheet_subtitle))
            .action(R.string.backup_export_action, R.drawable.ic_backup_cloud) {
                val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                exportBackupLauncher.launch("SwiftSpace_Backup_$stamp.json")
            }
            .action(R.string.backup_import_action, R.drawable.ic_folder_move) {
                importBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
            }
            .show()
    }

    private fun showDiagnosticsSheet() {
        val ctx = requireContext()
        ExpressiveSheet(ctx, getString(R.string.diagnostics_sheet_title), getString(R.string.diagnostics_sheet_subtitle))
            .action(R.string.auto_test_title, R.drawable.ic_boost_bolt) {
                AutoTestActivity.start(ctx)
            }
            .action(R.string.self_check_title, R.drawable.ic_health_check) {
                SelfCheckActivity.start(ctx)
            }
            .action(R.string.log_viewer_title, R.drawable.ic_log_bug) {
                LogActivity.start(ctx)
            }
            .show()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun appVersionName(): String {
        val ctx = context ?: return ""
        return runCatching {
            ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName.orEmpty()
        }.getOrDefault("")
    }
}
