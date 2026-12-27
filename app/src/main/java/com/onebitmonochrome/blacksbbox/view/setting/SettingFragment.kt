package com.onebitmonochrome.blacksbbox.view.setting

import android.app.Activity
import android.content.Intent
import android.content.res.ColorStateList
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.ColorRes
import androidx.annotation.DrawableRes
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.fragment.app.Fragment
import androidx.preference.PreferenceManager
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.onebitmonochrome.blacksbbox.R
import com.onebitmonochrome.blacksbbox.app.AppFreezeManager
import com.onebitmonochrome.blacksbbox.app.AppManager
import com.onebitmonochrome.blacksbbox.data.CloneStore
import com.onebitmonochrome.blacksbbox.databinding.FragmentSettingsExpressiveBinding
import com.onebitmonochrome.blacksbbox.databinding.ItemCreditBinding
import com.onebitmonochrome.blacksbbox.databinding.ItemCreditHeaderBinding
import com.onebitmonochrome.blacksbbox.databinding.ItemM3eSettingRowBinding
import com.onebitmonochrome.blacksbbox.databinding.SheetCreditsBinding
import com.onebitmonochrome.blacksbbox.util.AppLockManager
import com.onebitmonochrome.blacksbbox.util.ClonePermissionManager
import com.onebitmonochrome.blacksbbox.util.ExpressiveMotion
import com.onebitmonochrome.blacksbbox.util.ExpressiveSheet
import com.onebitmonochrome.blacksbbox.util.LanguageManager
import com.onebitmonochrome.blacksbbox.util.LocationFavoritesStore
import com.onebitmonochrome.blacksbbox.util.LocationMotionPrefs
import com.onebitmonochrome.blacksbbox.util.SwiftSpaceBackup
import com.onebitmonochrome.blacksbbox.util.ThemeManager
import com.onebitmonochrome.blacksbbox.util.UpdateChecker
import com.onebitmonochrome.blacksbbox.util.toast
import com.onebitmonochrome.blacksbbox.view.fake.FakeManagerActivity
import com.onebitmonochrome.blacksbbox.view.gms.GmsManagerActivity
import com.onebitmonochrome.blacksbbox.view.lock.LockActivity
import com.onebitmonochrome.blacksbbox.view.log.LogActivity
import com.onebitmonochrome.blacksbbox.util.GuestCrashJournal
import com.onebitmonochrome.blacksbbox.util.GuestCrashRedactor
import com.onebitmonochrome.blacksbbox.service.FloatingSwitcherService
import com.onebitmonochrome.blacksbbox.util.EncryptedBackupManager
import com.onebitmonochrome.blacksbbox.util.IsolationPolicyStore
import com.onebitmonochrome.blacksbbox.util.LauncherIconManager
import com.onebitmonochrome.blacksbbox.util.OnboardingSheet
import com.onebitmonochrome.blacksbbox.util.PrivacyVaultManager
import com.onebitmonochrome.blacksbbox.view.updates.UpdateHistoryActivity
import android.provider.Settings
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.widget.EditText
import com.onebitmonochrome.blacksbbox.view.permissions.PermissionsActivity
import com.onebitmonochrome.blacksbbox.view.space.SpaceDetailsActivity
import top.niunaijun.blackbox.BlackBoxCore
import top.niunaijun.blackbox.fake.network.ProxyConfig
import top.niunaijun.blackbox.utils.FileLog
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.concurrent.thread

/**
 * Pixel-style Material 3 Expressive Settings screen using grouped segmented cards
 * (26dp outer / 6dp inner corners, 2dp gap, tonal squircle icon badges, zero dividers).
 */
class SettingFragment : Fragment() {

    private var _binding: FragmentSettingsExpressiveBinding? = null
    private val binding get() = _binding!!

    private var cachedPermBadge: String? = null
    private var cachedPermOk: Boolean = true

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

    private var pendingEncryptedPassword: String? = null

    private val pickBackupFolderLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        val ctx = context ?: return@registerForActivityResult
        EncryptedBackupManager.setBackupFolderUri(ctx, uri)
        toast(R.string.backup_folder_saved)
        rebuildSections()
    }

    private val exportEncryptedLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        val pw = pendingEncryptedPassword
        pendingEncryptedPassword = null
        if (uri == null || pw.isNullOrEmpty()) return@registerForActivityResult
        val ctx = context ?: return@registerForActivityResult
        toast(R.string.enc_backup_working)
        thread {
            val ok = EncryptedBackupManager.exportEncryptedToUri(ctx, uri, pw)
            activity?.runOnUiThread {
                if (!isAdded) return@runOnUiThread
                toast(if (ok) R.string.enc_backup_export_ok else R.string.backup_export_failed)
                rebuildSections()
            }
        }
    }

    private val importEncryptedLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        val pw = pendingEncryptedPassword
        pendingEncryptedPassword = null
        if (uri == null || pw.isNullOrEmpty()) return@registerForActivityResult
        val ctx = context ?: return@registerForActivityResult
        toast(R.string.enc_backup_working)
        thread {
            val summary = EncryptedBackupManager.importEncryptedFromUri(ctx, uri, pw)
            activity?.runOnUiThread {
                if (!isAdded) return@runOnUiThread
                if (summary != null) {
                    toast(getString(R.string.backup_import_success, summary.favoritesAdded, summary.badgesRestored, summary.labelsRestored))
                    refreshHeroAndSections()
                } else {
                    toast(R.string.enc_backup_wrong_password)
                }
            }
        }
    }

    private val overlayPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        val ctx = context ?: return@registerForActivityResult
        if (FloatingSwitcherService.canDrawOverlays(ctx)) {
            FloatingSwitcherService.setEnabled(ctx, true)
            toast(R.string.floating_switcher_enabled)
        } else {
            toast(R.string.floating_switcher_perm_needed)
        }
        rebuildSections()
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
            refreshHeroAndSections()
        } else {
            toast(R.string.backup_import_failed)
        }
    }

    private data class RowSpec(
        val title: String,
        val subtitle: String,
        @DrawableRes val icon: Int,
        @ColorRes val badgeBg: Int,
        @ColorRes val iconTint: Int,
        val badge: String? = null,
        @ColorRes val badgeColor: Int = R.color.surface_container_high,
        @ColorRes val badgeTextColor: Int = R.color.secondary_text,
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
        val baseBottom = binding.settingsContainer.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(binding.settingsScroll) { _, insets ->
            val nav = insets.getInsets(WindowInsetsCompat.Type.navigationBars())
            binding.settingsContainer.updatePadding(bottom = baseBottom + nav.bottom)
            insets
        }
        ViewCompat.requestApplyInsets(binding.settingsScroll)

        binding.heroCard.setOnClickListener {
            ExpressiveMotion.springPop(it, downScale = 0.97f) {
                PermissionsActivity.start(requireContext())
            }
        }
        refreshHeroAndSections()
        // Subtle entrance
        binding.heroCard.alpha = 0f
        binding.heroCard.translationY = 18f
        binding.heroCard.animate().alpha(1f).translationY(0f).setDuration(260)
            .setInterpolator(DecelerateInterpolator()).start()
    }

    override fun onResume() {
        super.onResume()
        refreshHeroAndSections()
        scanPermissionsAsync()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    private fun refreshHeroAndSections() {
        val ctx = context ?: return
        val groups = runCatching { CloneStore.groups() }.getOrDefault(emptyList())
        val cloneCount = groups.sumOf { g ->
            runCatching { CloneStore.groupClones(g.id).count { !CloneStore.isHelper(it.packageName) } }.getOrDefault(0)
        }
        val favCount = LocationFavoritesStore.getAll(ctx).size
        val version = UpdateChecker.currentVersion(ctx)

        binding.heroVersion.text = getString(R.string.settings_hero_version, version)
        binding.statSpaces.text = groups.size.toString()
        binding.statClones.text = cloneCount.toString()
        binding.statFavorites.text = favCount.toString()
        binding.heroPermBadge.text = cachedPermBadge ?: getString(R.string.permissions_title)

        rebuildSections()
    }

    private fun scanPermissionsAsync() {
        val ctx = context?.applicationContext ?: return
        thread {
            val snap = runCatching { ClonePermissionManager.scan(ctx) }.getOrNull() ?: return@thread
            val badge = if (snap.totalActionable == 0) {
                ctx.getString(R.string.perm_all_clear)
            } else {
                ctx.getString(R.string.perm_ready_ratio, snap.readyCount, snap.totalActionable)
            }
            val ok = snap.actionRequired.isEmpty()
            activity?.runOnUiThread {
                if (_binding == null || !isAdded) return@runOnUiThread
                cachedPermBadge = badge
                cachedPermOk = ok
                binding.heroPermBadge.text = badge
                rebuildSections()
            }
        }
    }

    private fun rebuildSections() {
        val ctx = context ?: return
        val root = binding.sectionsRoot
        root.removeAllViews()
        val sp = PreferenceManager.getDefaultSharedPreferences(ctx)

        // 1. Appearance & Language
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
                    badgeBg = R.color.primary_container,
                    iconTint = R.color.on_primary_container,
                    badge = themeLabel,
                    badgeColor = R.color.primary_container,
                    badgeTextColor = R.color.on_primary_container,
                    onClick = { showThemeSheet() }
                ),
                RowSpec(
                    title = getString(R.string.language_title),
                    subtitle = getString(R.string.settings_language_subtitle),
                    icon = R.drawable.ic_language,
                    badgeBg = R.color.tertiary_container,
                    iconTint = R.color.on_tertiary_container,
                    badge = langLabel,
                    badgeColor = R.color.tertiary_container,
                    badgeTextColor = R.color.on_tertiary_container,
                    onClick = { showLanguageSheet() }
                ),
                RowSpec(
                    title = getString(R.string.launcher_icon_title),
                    subtitle = getString(R.string.launcher_icon_subtitle),
                    icon = R.drawable.ic_palette_badge,
                    badgeBg = R.color.secondary_container,
                    iconTint = R.color.on_secondary_container,
                    badge = getString(
                        if (LauncherIconManager.currentStyle(ctx) == LauncherIconManager.STYLE_BETA)
                            R.string.launcher_icon_beta else R.string.launcher_icon_classic
                    ),
                    badgeColor = R.color.secondary_container,
                    badgeTextColor = R.color.on_secondary_container,
                    onClick = { showLauncherIconSheet() }
                )
            )
        )

        // 2. Permissions & Access (AppTwin-style!)
        val allFilesOk = ClonePermissionManager.isAllFilesGranted()
        val notifOk = ClonePermissionManager.areNotificationsEnabled(ctx)
        addSection(
            root,
            getString(R.string.settings_section_permissions),
            listOf(
                RowSpec(
                    title = getString(R.string.permissions_title),
                    subtitle = getString(R.string.permissions_subtitle),
                    icon = R.drawable.ic_permissions_shield,
                    badgeBg = if (cachedPermOk) R.color.tertiary_container else R.color.secondary_container,
                    iconTint = if (cachedPermOk) R.color.on_tertiary_container else R.color.on_secondary_container,
                    badge = cachedPermBadge,
                    badgeColor = if (cachedPermOk) R.color.tertiary_container else R.color.secondary_container,
                    badgeTextColor = if (cachedPermOk) R.color.on_tertiary_container else R.color.on_secondary_container,
                    onClick = { PermissionsActivity.start(ctx) }
                ),
                RowSpec(
                    title = getString(R.string.perm_shortcut_files_title),
                    subtitle = getString(R.string.perm_shortcut_files_summary),
                    icon = R.drawable.ic_folder_storage,
                    badgeBg = if (allFilesOk) R.color.tertiary_container else R.color.secondary_container,
                    iconTint = if (allFilesOk) R.color.on_tertiary_container else R.color.on_secondary_container,
                    badge = getString(if (allFilesOk) R.string.perm_status_allowed else R.string.perm_status_open),
                    badgeColor = if (allFilesOk) R.color.tertiary_container else R.color.secondary_container,
                    badgeTextColor = if (allFilesOk) R.color.on_tertiary_container else R.color.on_secondary_container,
                    onClick = {
                        ClonePermissionManager.openPermissionSettings(
                            ctx,
                            android.Manifest.permission.MANAGE_EXTERNAL_STORAGE
                        )
                    }
                ),
                RowSpec(
                    title = getString(R.string.perm_shortcut_notif_title),
                    subtitle = getString(R.string.perm_shortcut_notif_summary),
                    icon = R.drawable.ic_notifications_bell,
                    badgeBg = if (notifOk) R.color.primary_container else R.color.error_container,
                    iconTint = if (notifOk) R.color.on_primary_container else R.color.on_error_container,
                    badge = getString(if (notifOk) R.string.perm_status_allowed else R.string.perm_status_off),
                    badgeColor = if (notifOk) R.color.primary_container else R.color.error_container,
                    badgeTextColor = if (notifOk) R.color.on_primary_container else R.color.on_error_container,
                    onClick = { ClonePermissionManager.openNotificationSettings(ctx) }
                ),
                RowSpec(
                    title = getString(R.string.space_details_title),
                    subtitle = getString(R.string.space_details_settings_subtitle),
                    icon = R.drawable.ic_folder_storage,
                    badgeBg = R.color.primary_container,
                    iconTint = R.color.on_primary_container,
                    onClick = {
                        val gid = CloneStore.groups().firstOrNull()?.id ?: return@RowSpec
                        SpaceDetailsActivity.start(ctx, gid)
                    }
                ),
                RowSpec(
                    title = getString(R.string.album_management),
                    subtitle = getString(R.string.settings_album_subtitle),
                    icon = R.drawable.ic_gallery_photo,
                    badgeBg = R.color.secondary_container,
                    iconTint = R.color.on_secondary_container,
                    onClick = { SettingActivity.openAlbums(ctx) }
                )
            )
        )

        // 3. Security & Privacy
        val hasPin = AppLockManager.hasPin(ctx)
        val lockedCount = if (hasPin) AppLockManager.lockedCloneCount(ctx) else 0
        val lockSubtitle = when {
            !hasPin -> getString(R.string.app_lock_off_summary)
            lockedCount > 0 -> getString(R.string.app_lock_on_clones_summary, lockedCount)
            else -> getString(R.string.app_lock_on_summary)
        }
        val securityRows = mutableListOf<RowSpec>()
        securityRows += RowSpec(
            title = getString(R.string.app_lock_title),
            subtitle = lockSubtitle,
            icon = R.drawable.ic_lock_shield,
            badgeBg = R.color.primary_container,
            iconTint = R.color.on_primary_container,
            badge = getString(if (hasPin) R.string.status_locked else R.string.status_off),
            badgeColor = if (hasPin) R.color.primary_container else R.color.surface_container_high,
            badgeTextColor = if (hasPin) R.color.on_primary_container else R.color.secondary_text,
            onClick = { handleAppLockClick() }
        )
        if (AppLockManager.isBiometricAvailable(ctx)) {
            securityRows += RowSpec(
                title = getString(R.string.app_lock_biometric_title),
                subtitle = getString(R.string.app_lock_biometric_summary),
                icon = R.drawable.ic_fingerprint,
                badgeBg = R.color.tertiary_container,
                iconTint = R.color.on_tertiary_container,
                isSwitch = true,
                checked = AppLockManager.isBiometricEnabled(ctx),
                showChevron = false,
                onToggle = { enabled ->
                    if (enabled && !AppLockManager.hasPin(ctx)) {
                        toast(R.string.app_lock_setup_pin_first)
                        startActivity(LockActivity.setupIntent(ctx))
                        false
                    } else {
                        AppLockManager.setBiometricEnabled(ctx, enabled)
                        true
                    }
                }
            )
        }
        securityRows += RowSpec(
            title = getString(R.string.root_hide),
            subtitle = getString(R.string.settings_root_hide_subtitle),
            icon = R.drawable.ic_root_hide,
            badgeBg = R.color.secondary_container,
            iconTint = R.color.on_secondary_container,
            isSwitch = true,
            checked = AppManager.mBlackBoxLoader.hideRoot(),
            showChevron = false,
            onToggle = { enabled ->
                AppManager.mBlackBoxLoader.invalidHideRoot(enabled)
                sp.edit().putBoolean("root_hide", enabled).apply()
                toast(R.string.restart_module)
                true
            }
        )
        securityRows += RowSpec(
            title = getString(R.string.disable_flag_secure),
            subtitle = getString(R.string.settings_flag_secure_subtitle),
            icon = R.drawable.ic_screenshot_shield,
            badgeBg = R.color.primary_container,
            iconTint = R.color.on_primary_container,
            isSwitch = true,
            checked = AppManager.mBlackBoxLoader.disableFlagSecure(),
            showChevron = false,
            onToggle = { enabled ->
                AppManager.mBlackBoxLoader.invalidDisableFlagSecure(enabled)
                sp.edit().putBoolean("disable_flag_secure", enabled).apply()
                toast(R.string.restart_module)
                true
            }
        )
        securityRows += RowSpec(
            title = getString(R.string.host_signing_fallback),
            subtitle = getString(R.string.settings_signing_subtitle),
            icon = R.drawable.ic_signing_key,
            badgeBg = R.color.error_container,
            iconTint = R.color.on_error_container,
            isSwitch = true,
            checked = sp.getBoolean("host_signing_fallback", false),
            showChevron = false,
            onToggle = { enabled ->
                if (!enabled) {
                    sp.edit().putBoolean("host_signing_fallback", false).apply()
                    toast(R.string.restart_module)
                    true
                } else {
                    MaterialAlertDialogBuilder(ctx)
                        .setTitle(R.string.host_signing_fallback_dialog_title)
                        .setMessage(R.string.host_signing_fallback_dialog_message)
                        .setPositiveButton(R.string.enable) { _, _ ->
                            sp.edit().putBoolean("host_signing_fallback", true).apply()
                            toast(R.string.restart_module)
                            rebuildSections()
                        }
                        .setNegativeButton(R.string.cancel, null)
                        .show()
                    false
                }
            }
        )
        val hasVaultPin = PrivacyVaultManager.hasVaultPin(ctx)
        val hiddenCount = PrivacyVaultManager.hiddenGroupIds(ctx).size
        securityRows += RowSpec(
            title = getString(R.string.vault_settings_title),
            subtitle = if (hasVaultPin) getString(R.string.vault_settings_on_subtitle, hiddenCount)
                else getString(R.string.vault_settings_off_subtitle),
            icon = R.drawable.ic_lock_shield,
            badgeBg = R.color.primary_container,
            iconTint = R.color.on_primary_container,
            badge = getString(if (hasVaultPin) R.string.status_locked else R.string.status_off),
            badgeColor = if (hasVaultPin) R.color.primary_container else R.color.surface_container_high,
            badgeTextColor = if (hasVaultPin) R.color.on_primary_container else R.color.secondary_text,
            onClick = { showPrivacyVaultSheet() }
        )
        securityRows += RowSpec(
            title = getString(R.string.strict_isolation_title),
            subtitle = getString(R.string.strict_isolation_subtitle),
            icon = R.drawable.ic_permissions_shield,
            badgeBg = R.color.tertiary_container,
            iconTint = R.color.on_tertiary_container,
            isSwitch = true,
            checked = IsolationPolicyStore.isStrictIsolation(ctx),
            showChevron = false,
            onToggle = { enabled ->
                IsolationPolicyStore.setStrictIsolation(ctx, enabled)
                true
            }
        )
        securityRows += RowSpec(
            title = getString(R.string.clipboard_guard_title),
            subtitle = getString(R.string.clipboard_guard_subtitle),
            icon = R.drawable.ic_screenshot_shield,
            badgeBg = R.color.secondary_container,
            iconTint = R.color.on_secondary_container,
            isSwitch = true,
            checked = IsolationPolicyStore.isClipboardGuardEnabled(ctx),
            showChevron = false,
            onToggle = { enabled ->
                IsolationPolicyStore.setClipboardGuardEnabled(ctx, enabled)
                true
            }
        )
        securityRows += RowSpec(
            title = getString(R.string.perm_watcher_title),
            subtitle = getString(R.string.perm_watcher_subtitle),
            icon = R.drawable.ic_notifications_bell,
            badgeBg = R.color.primary_container,
            iconTint = R.color.on_primary_container,
            isSwitch = true,
            checked = IsolationPolicyStore.isPermissionWatcherEnabled(ctx),
            showChevron = false,
            onToggle = { enabled ->
                IsolationPolicyStore.setPermissionWatcherEnabled(ctx, enabled)
                true
            }
        )
        addSection(root, getString(R.string.settings_section_security), securityRows)

        // 4. Google Services, Proxy & Fake Location
        val sources = runCatching { ProxyConfig.sources() }.getOrDefault(emptyList())
        val proxyEmpty = sources.isEmpty()
        val proxyBadge = if (proxyEmpty) getString(R.string.settings_add_badge)
            else getString(R.string.settings_nodes_badge, sources.sumOf { it.count })
        val favCount = LocationFavoritesStore.getAll(ctx).size
        addSection(
            root,
            getString(R.string.settings_section_services),
            listOf(
                RowSpec(
                    title = getString(R.string.gms_manager),
                    subtitle = if (BlackBoxCore.get().isSupportGms) getString(R.string.settings_gms_subtitle) else getString(R.string.no_gms),
                    icon = R.drawable.ic_gms_cloud,
                    badgeBg = R.color.primary_container,
                    iconTint = R.color.on_primary_container,
                    onClick = { GmsManagerActivity.start(ctx) }
                ),
                RowSpec(
                    title = getString(if (proxyEmpty) R.string.proxy_import_title else R.string.proxy_mine),
                    subtitle = if (proxyEmpty) getString(R.string.proxy_import_hint)
                        else getString(R.string.proxy_catalog_count, sources.size, sources.sumOf { it.count }),
                    icon = R.drawable.ic_proxy_node,
                    badgeBg = R.color.tertiary_container,
                    iconTint = R.color.on_tertiary_container,
                    badge = proxyBadge,
                    badgeColor = R.color.tertiary_container,
                    badgeTextColor = R.color.on_tertiary_container,
                    onClick = {
                        if (proxyEmpty) editProxySource(null) { rebuildSections() }
                        else SettingActivity.openProxies(ctx)
                    }
                ),
                RowSpec(
                    title = getString(R.string.fake_location_title),
                    subtitle = getString(R.string.settings_fake_gps_subtitle),
                    icon = R.drawable.ic_location_pin,
                    badgeBg = R.color.secondary_container,
                    iconTint = R.color.on_secondary_container,
                    onClick = { FakeManagerActivity.start(ctx, -1) }
                ),
                RowSpec(
                    title = getString(R.string.fake_location_favorites_title),
                    subtitle = if (favCount == 0) getString(R.string.fake_location_favorites_summary)
                        else getString(R.string.fake_location_favorites_count, favCount),
                    icon = R.drawable.ic_star_fav,
                    badgeBg = R.color.primary_container,
                    iconTint = R.color.on_primary_container,
                    badge = favCount.toString(),
                    onClick = { showSavedFavoritesDialog() }
                ),
                RowSpec(
                    title = getString(R.string.fake_location_joystick_default_title),
                    subtitle = getString(R.string.settings_joystick_subtitle),
                    icon = R.drawable.ic_joystick,
                    badgeBg = R.color.tertiary_container,
                    iconTint = R.color.on_tertiary_container,
                    isSwitch = true,
                    checked = LocationMotionPrefs.getGlobalJoystickDefault(ctx),
                    showChevron = false,
                    onToggle = { enabled ->
                        LocationMotionPrefs.setGlobalJoystickDefault(enabled, ctx)
                        true
                    }
                )
            )
        )

        // 5. Engine Controls & Backup
        addSection(
            root,
            getString(R.string.settings_section_controls),
            listOf(
                RowSpec(
                    title = getString(R.string.daemon_enable),
                    subtitle = getString(R.string.settings_daemon_subtitle),
                    icon = R.drawable.ic_boost_bolt,
                    badgeBg = R.color.primary_container,
                    iconTint = R.color.on_primary_container,
                    isSwitch = true,
                    checked = AppManager.mBlackBoxLoader.daemonEnable(),
                    showChevron = false,
                    onToggle = { enabled ->
                        AppManager.mBlackBoxLoader.invalidDaemonEnable(enabled)
                        sp.edit().putBoolean("daemon_enable", enabled).apply()
                        toast(R.string.restart_module)
                        true
                    }
                ),
                RowSpec(
                    title = getString(R.string.freeze_app_instantly_title),
                    subtitle = getString(R.string.settings_freeze_subtitle),
                    icon = R.drawable.ic_snowflake_tinted,
                    badgeBg = R.color.tertiary_container,
                    iconTint = R.color.on_tertiary_container,
                    isSwitch = true,
                    checked = AppFreezeManager.isInstantFreezeButtonEnabled(),
                    showChevron = false,
                    onToggle = { enabled ->
                        if (!enabled) {
                            AppFreezeManager.setInstantFreezeButtonEnabled(false)
                            true
                        } else {
                            MaterialAlertDialogBuilder(ctx)
                                .setTitle(R.string.freeze_app_instantly_dialog_title)
                                .setMessage(R.string.freeze_app_instantly_dialog_message)
                                .setPositiveButton(R.string.enable) { _, _ ->
                                    AppFreezeManager.setInstantFreezeButtonEnabled(true)
                                    rebuildSections()
                                }
                                .setNegativeButton(R.string.cancel, null)
                                .show()
                            false
                        }
                    }
                ),
                RowSpec(
                    title = getString(R.string.backup_export_title),
                    subtitle = getString(R.string.settings_export_subtitle),
                    icon = R.drawable.ic_export_file,
                    badgeBg = R.color.primary_container,
                    iconTint = R.color.on_primary_container,
                    onClick = {
                        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                        exportBackupLauncher.launch("swiftspace_backup_$stamp.json")
                    }
                ),
                RowSpec(
                    title = getString(R.string.backup_import_title),
                    subtitle = getString(R.string.settings_import_subtitle),
                    icon = R.drawable.ic_import_file,
                    badgeBg = R.color.secondary_container,
                    iconTint = R.color.on_secondary_container,
                    onClick = { importBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) }
                ),
                RowSpec(
                    title = getString(R.string.floating_switcher_title),
                    subtitle = getString(R.string.floating_switcher_subtitle),
                    icon = R.drawable.ic_boost_bolt,
                    badgeBg = R.color.tertiary_container,
                    iconTint = R.color.on_tertiary_container,
                    isSwitch = true,
                    checked = FloatingSwitcherService.isEnabled(ctx),
                    showChevron = false,
                    onToggle = { enabled ->
                        if (!enabled) {
                            FloatingSwitcherService.setEnabled(ctx, false)
                            true
                        } else if (FloatingSwitcherService.canDrawOverlays(ctx)) {
                            FloatingSwitcherService.setEnabled(ctx, true)
                            toast(R.string.floating_switcher_enabled)
                            true
                        } else {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                                val intent = Intent(
                                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                    Uri.parse("package:${ctx.packageName}")
                                )
                                overlayPermissionLauncher.launch(intent)
                            }
                            false
                        }
                    }
                ),
                RowSpec(
                    title = getString(R.string.backup_folder_title),
                    subtitle = EncryptedBackupManager.getBackupFolderLabel(ctx).ifBlank {
                        getString(R.string.backup_folder_subtitle)
                    },
                    icon = R.drawable.ic_folder_storage,
                    badgeBg = R.color.primary_container,
                    iconTint = R.color.on_primary_container,
                    onClick = { pickBackupFolderLauncher.launch(null) }
                ),
                RowSpec(
                    title = getString(R.string.auto_backup_title),
                    subtitle = getString(R.string.auto_backup_subtitle),
                    icon = R.drawable.ic_backup_cloud,
                    badgeBg = R.color.secondary_container,
                    iconTint = R.color.on_secondary_container,
                    badge = when (EncryptedBackupManager.getScheduleDays(ctx)) {
                        1 -> getString(R.string.auto_backup_daily)
                        7 -> getString(R.string.auto_backup_weekly)
                        else -> getString(R.string.status_off)
                    },
                    badgeColor = R.color.secondary_container,
                    badgeTextColor = R.color.on_secondary_container,
                    onClick = { showAutoBackupSheet() }
                ),
                RowSpec(
                    title = getString(R.string.enc_backup_export_title),
                    subtitle = getString(R.string.enc_backup_export_subtitle),
                    icon = R.drawable.ic_lock_shield,
                    badgeBg = R.color.primary_container,
                    iconTint = R.color.on_primary_container,
                    onClick = { promptEncryptedPassword(isExport = true) }
                ),
                RowSpec(
                    title = getString(R.string.enc_backup_import_title),
                    subtitle = getString(R.string.enc_backup_import_subtitle),
                    icon = R.drawable.ic_lock_open,
                    badgeBg = R.color.tertiary_container,
                    iconTint = R.color.on_tertiary_container,
                    onClick = { promptEncryptedPassword(isExport = false) }
                )
            )
        )

        // 6. Diagnostics & Logs
        addSection(
            root,
            getString(R.string.settings_section_diagnostics),
            listOf(
                RowSpec(
                    title = getString(R.string.log_viewer_title),
                    subtitle = getString(R.string.settings_logs_subtitle),
                    icon = R.drawable.ic_log_bug,
                    badgeBg = R.color.secondary_container,
                    iconTint = R.color.on_secondary_container,
                    onClick = { LogActivity.start(ctx) }
                ),
                RowSpec(
                    title = getString(R.string.self_check_title),
                    subtitle = getString(R.string.settings_self_check_subtitle),
                    icon = R.drawable.ic_health_check,
                    badgeBg = R.color.tertiary_container,
                    iconTint = R.color.on_tertiary_container,
                    onClick = { SelfCheckActivity.start(ctx) }
                ),
                RowSpec(
                    title = getString(R.string.send_logs_title),
                    subtitle = getString(R.string.settings_share_log_subtitle),
                    icon = R.drawable.ic_share_round,
                    badgeBg = R.color.primary_container,
                    iconTint = R.color.on_primary_container,
                    onClick = { prepareAndShareLogs() }
                )
            )
        )

        // 7. About
        addSection(
            root,
            getString(R.string.settings_section_about),
            listOf(
                RowSpec(
                    title = getString(R.string.about_upstream_title),
                    subtitle = getString(R.string.settings_credits_subtitle),
                    icon = R.drawable.ic_info_circle,
                    badgeBg = R.color.primary_container,
                    iconTint = R.color.on_primary_container,
                    onClick = { showCredits() }
                ),
                RowSpec(
                    title = getString(R.string.check_update_title),
                    subtitle = getString(R.string.check_update_summary, UpdateChecker.currentVersion(ctx)),
                    icon = R.drawable.ic_update_spark,
                    badgeBg = R.color.tertiary_container,
                    iconTint = R.color.on_tertiary_container,
                    onClick = { UpdateChecker.check(requireActivity()) }
                ),
                RowSpec(
                    title = getString(R.string.update_history_title),
                    subtitle = getString(R.string.update_history_subtitle),
                    icon = R.drawable.ic_info_circle,
                    badgeBg = R.color.secondary_container,
                    iconTint = R.color.on_secondary_container,
                    onClick = { UpdateHistoryActivity.start(ctx) }
                ),
                RowSpec(
                    title = getString(R.string.onboarding_menu_title),
                    subtitle = getString(R.string.onboarding_subtitle),
                    icon = R.drawable.ic_update_spark,
                    badgeBg = R.color.primary_container,
                    iconTint = R.color.on_primary_container,
                    onClick = { OnboardingSheet.show(ctx) }
                ),
                RowSpec(
                    title = getString(R.string.settings_contact_title),
                    subtitle = CONTACT_EMAIL,
                    icon = R.drawable.ic_mail_contact,
                    badgeBg = R.color.secondary_container,
                    iconTint = R.color.on_secondary_container,
                    onClick = { openLink("mailto:$CONTACT_EMAIL") }
                )
            )
        )
    }

    private fun addSection(parent: LinearLayout, title: String, rows: List<RowSpec>) {
        val ctx = requireContext()
        val header = TextView(ctx).apply {
            text = title
            setTextColor(ContextCompat.getColor(ctx, R.color.primary))
            textSize = 13f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            runCatching { typeface = androidx.core.content.res.ResourcesCompat.getFont(ctx, R.font.fredoka) }
            setPadding(dp(10), dp(20), dp(10), dp(8))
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
                        buttonView.setOnCheckedChangeListener { btn, next ->
                            if (spec.onToggle?.invoke(next) == false) {
                                btn.isChecked = !next
                            }
                        }
                    }
                }
                row.root.setOnClickListener {
                    row.rowSwitch.performClick()
                }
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
        } else {
            val sheet = ExpressiveSheet(ctx, getString(R.string.app_lock_title), getString(R.string.app_lock_on_summary))
            sheet.action(R.string.app_lock_change_pin, R.drawable.ic_edit_round) {
                startActivity(LockActivity.changeIntent(ctx))
            }
            sheet.action(R.string.app_lock_disable_pin, R.drawable.ic_lock_open, destructive = true) {
                verifyDisableLockLauncher.launch(LockActivity.verifyIntent(ctx))
            }
            sheet.show()
        }
    }

    private fun showSavedFavoritesDialog() {
        val ctx = requireContext()
        val favorites = LocationFavoritesStore.getAll(ctx)
        if (favorites.isEmpty()) {
            toast(R.string.fake_location_fav_empty)
            return
        }
        val items = favorites.map { fav ->
            "${fav.name} (${String.format(Locale.US, "%.4f, %.4f", fav.lat, fav.lon)})"
        }.toTypedArray()
        MaterialAlertDialogBuilder(ctx)
            .setTitle(R.string.fake_location_fav_delete_title)
            .setItems(items) { _, which ->
                LocationFavoritesStore.remove(ctx, favorites[which].id)
                toast(R.string.remove_success)
                refreshHeroAndSections()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun prepareAndShareLogs() {
        toast(R.string.share_logs_preparing)
        thread {
            try {
                val logFile = buildShareableLogFile()
                activity?.runOnUiThread {
                    if (isAdded) shareLogFile(logFile)
                }
            } catch (_: Exception) {
                activity?.runOnUiThread {
                    if (isAdded) toast(R.string.share_logs_failed)
                }
            }
        }
    }

    private fun buildShareableLogFile(): File {
        val context = requireContext()
        val outDir = File(context.cacheDir, "shared_logs")
        if (!outDir.exists()) outDir.mkdirs()
        val fileName = "swiftspace_log_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())}.txt"
        val outFile = File(outDir, fileName)
        FileOutputStream(outFile).use { fos ->
            fos.write("Caption: Manual Log Share from Settings\n\n${getDeviceInfoString()}\n".toByteArray(StandardCharsets.UTF_8))
            val engineLogs = FileLog.getLogDir(context).listFiles()
                ?.sortedWith(compareBy({ it.name.removeSuffix(".old") }, { !it.name.endsWith(".old") }))
                .orEmpty()
            for (logFile in engineLogs) {
                fos.write("\n--- ENGINE LOG: ${logFile.name} ---\n".toByteArray(StandardCharsets.UTF_8))
                logFile.inputStream().use { it.copyTo(fos) }
            }
            val crashes = GuestCrashJournal.exportText(context, redact = true)
            if (crashes.isNotBlank()) {
                fos.write(("\n--- CRASH JOURNAL (REDACTED) ---\n" + crashes + "\n").toByteArray(StandardCharsets.UTF_8))
            }
            fos.write("\n--- LOGCAT (system) ---\n".toByteArray(StandardCharsets.UTF_8))
            val process = Runtime.getRuntime().exec(arrayOf("logcat", "-d", "-v", "threadtime"))
            process.inputStream.use { input ->
                val buffer = ByteArray(8192)
                while (true) {
                    val len = input.read(buffer)
                    if (len <= 0) break
                    fos.write(buffer, 0, len)
                }
            }
        }
        return outFile
    }

    private fun shareLogFile(file: File) {
        val context = requireContext()
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "SwiftSpace debug logs")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(sendIntent, getString(R.string.share_logs_chooser_title)))
    }

    private fun getDeviceInfoString(): String = buildString {
        append("DEVICE INFORMATION\n------------------\n")
        append("Android Version: ").append(Build.VERSION.RELEASE).append("\n")
        append("SDK Level: ").append(Build.VERSION.SDK_INT).append("\n")
        append("Build ID: ").append(Build.ID).append("\n")
        append("Manufacturer: ").append(Build.MANUFACTURER).append("\n")
        append("Model: ").append(Build.MODEL).append("\n")
        append("ABIs: ").append(Build.SUPPORTED_ABIS.joinToString()).append("\n")
    }

    private fun showCredits() {
        val sections = listOf(
            R.string.about_this_project_title to listOf(
                Triple(R.string.about_source_title, R.string.about_source_summary, UpdateChecker.REPO_URL),
                Triple(R.string.about_licenses_title, R.string.about_licenses_summary, LICENSES)
            ),
            R.string.about_main_base_title to listOf(
                Triple(R.string.about_owner_title, R.string.about_owner_summary, "https://github.com/Black00Z"),
                Triple(R.string.about_newblackbox_title, R.string.about_link_summary, "https://github.com/ALEX5402/NewBlackbox")
            ),
            R.string.about_framework_base_title to listOf(
                Triple(R.string.about_virtualapp_title, R.string.about_link_summary, "https://github.com/asLody/VirtualApp"),
                Triple(R.string.about_virtualapk_title, R.string.about_link_summary, "https://github.com/didi/VirtualAPK")
            ),
            R.string.about_native_hooking_title to listOf(
                Triple(R.string.about_dobby_title, R.string.about_link_summary, "https://github.com/jmpews/Dobby"),
                Triple(R.string.about_xdl_title, R.string.about_link_summary, "https://github.com/hexhacking/xDL")
            ),
            R.string.about_reflection_title to listOf(
                Triple(R.string.about_blackreflection_title, R.string.about_link_summary, "https://github.com/CodingGay/BlackReflection"),
                Triple(R.string.about_freereflection_title, R.string.about_link_summary, "https://github.com/tiann/FreeReflection")
            ),
            R.string.about_ai_note_title to listOf(
                Triple(R.string.about_ai_note_summary, 0, null)
            )
        )
        val dialog = BottomSheetDialog(requireContext())
        val sheet = SheetCreditsBinding.inflate(layoutInflater)
        val rows = mutableListOf<View>()
        for ((header, entries) in sections) {
            val headerView = ItemCreditHeaderBinding.inflate(layoutInflater, sheet.creditsList, false).root
            headerView.setText(header)
            sheet.creditsList.addView(headerView)
            rows += headerView
            for ((title, summary, url) in entries) {
                val row = ItemCreditBinding.inflate(layoutInflater, sheet.creditsList, false)
                row.creditTitle.setText(title)
                if (summary != 0) row.creditSummary.setText(summary) else row.creditSummary.visibility = View.GONE
                if (url == LICENSES) {
                    row.root.setOnClickListener { showLicenses() }
                } else if (url != null) {
                    row.root.setOnClickListener { openLink(url) }
                } else {
                    row.root.isClickable = false
                    row.root.background = null
                }
                sheet.creditsList.addView(row.root)
                rows += row.root
            }
        }
        dialog.setContentView(sheet.root)
        dialog.setOnShowListener {
            rows.forEachIndexed { i, view ->
                view.alpha = 0f
                view.translationY = 24f
                view.animate().alpha(1f).translationY(0f)
                    .setStartDelay(50L + i * 20L).setDuration(240)
                    .setInterpolator(DecelerateInterpolator()).start()
            }
        }
        dialog.show()
    }

    private fun showLicenses() {
        val context = requireContext()
        val text = runCatching {
            context.assets.open("THIRD_PARTY_NOTICES.txt").bufferedReader().use { it.readText() }
        }.getOrDefault("")
        MaterialAlertDialogBuilder(context)
            .setTitle(R.string.about_licenses_title)
            .setMessage(getString(R.string.about_licenses_header) + "\n\n" + text)
            .setPositiveButton(R.string.done, null)
            .show()
    }

    private fun openLink(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (_: Exception) {
            toast(R.string.share_logs_failed)
        }
    }

    private fun showLauncherIconSheet() {
        val ctx = requireContext()
        val current = LauncherIconManager.currentStyle(ctx)
        val sheet = ExpressiveSheet(ctx, getString(R.string.launcher_icon_title), getString(R.string.launcher_icon_subtitle))
        sheet.action(R.string.launcher_icon_classic, R.drawable.ic_palette_badge, selected = current == LauncherIconManager.STYLE_CLASSIC) {
            if (LauncherIconManager.apply(ctx, LauncherIconManager.STYLE_CLASSIC)) {
                toast(R.string.launcher_icon_applied)
                rebuildSections()
            }
        }
        sheet.action(R.string.launcher_icon_beta, R.drawable.ic_update_spark, selected = current == LauncherIconManager.STYLE_BETA) {
            if (LauncherIconManager.apply(ctx, LauncherIconManager.STYLE_BETA)) {
                toast(R.string.launcher_icon_applied)
                rebuildSections()
            }
        }
        sheet.show()
    }

    private fun showAutoBackupSheet() {
        val ctx = requireContext()
        val current = EncryptedBackupManager.getScheduleDays(ctx)
        val sheet = ExpressiveSheet(ctx, getString(R.string.auto_backup_title), getString(R.string.auto_backup_subtitle))
        sheet.action(R.string.status_off, R.drawable.ic_stop_circle, selected = current == 0) {
            EncryptedBackupManager.setScheduleDays(ctx, 0)
            rebuildSections()
        }
        sheet.action(R.string.auto_backup_daily, R.drawable.ic_backup_cloud, selected = current == 1) {
            EncryptedBackupManager.setScheduleDays(ctx, 1)
            rebuildSections()
        }
        sheet.action(R.string.auto_backup_weekly, R.drawable.ic_backup_cloud, selected = current == 7) {
            EncryptedBackupManager.setScheduleDays(ctx, 7)
            rebuildSections()
        }
        sheet.show()
    }

    private fun showPrivacyVaultSheet() {
        val ctx = requireContext()
        val hasPin = PrivacyVaultManager.hasVaultPin(ctx)
        val hasDecoy = PrivacyVaultManager.hasDecoyPin(ctx)
        val sheet = ExpressiveSheet(
            ctx,
            getString(R.string.vault_settings_title),
            getString(R.string.vault_sheet_subtitle)
        )
        sheet.action(
            if (hasPin) R.string.vault_change_pin else R.string.vault_set_pin,
            R.drawable.ic_lock_shield
        ) {
            promptPinDialog(R.string.vault_set_pin, R.string.vault_pin_hint) { pin ->
                if (PrivacyVaultManager.setVaultPin(ctx, pin)) {
                    toast(R.string.vault_pin_saved)
                    rebuildSections()
                } else {
                    toast(R.string.vault_pin_too_short)
                }
            }
        }
        if (hasPin) {
            sheet.action(
                if (hasDecoy) R.string.vault_change_decoy else R.string.vault_set_decoy,
                R.drawable.ic_root_hide
            ) {
                promptPinDialog(R.string.vault_set_decoy, R.string.vault_decoy_hint) { pin ->
                    if (PrivacyVaultManager.setDecoyPin(ctx, pin)) {
                        toast(R.string.vault_decoy_saved)
                    } else {
                        toast(R.string.vault_decoy_conflict)
                    }
                }
            }
            sheet.action(R.string.vault_disable, R.drawable.ic_delete_trash, destructive = true) {
                PrivacyVaultManager.clearVaultPin(ctx)
                toast(R.string.vault_disabled_toast)
                rebuildSections()
            }
        }
        sheet.show()
    }

    private fun promptPinDialog(titleRes: Int, hintRes: Int, onPin: (String) -> Unit) {
        val ctx = requireContext()
        val input = EditText(ctx).apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
            hint = getString(hintRes)
            setSingleLine(true)
        }
        MaterialAlertDialogBuilder(ctx)
            .setTitle(titleRes)
            .setView(input)
            .setPositiveButton(R.string.done) { _, _ ->
                onPin(input.text?.toString()?.trim().orEmpty())
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun promptEncryptedPassword(isExport: Boolean) {
        val ctx = requireContext()
        val wrap = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(12), dp(22), dp(4))
        }
        val input = EditText(ctx).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            hint = getString(R.string.enc_backup_password_hint)
            setSingleLine(true)
        }
        val strengthView = TextView(ctx).apply {
            textSize = 12f
            setPadding(dp(2), dp(8), dp(2), dp(0))
            setTextColor(ContextCompat.getColor(ctx, R.color.secondary_text))
            visibility = if (isExport) View.VISIBLE else View.GONE
            text = getString(R.string.enc_backup_strength_fmt, EncryptedBackupManager.PasswordStrength.WEAK.label)
        }
        if (isExport) {
            input.addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                override fun afterTextChanged(s: Editable?) {
                    val strength = EncryptedBackupManager.evaluatePassword(s?.toString().orEmpty())
                    strengthView.text = getString(R.string.enc_backup_strength_fmt, strength.label)
                    val colorRes = when (strength) {
                        EncryptedBackupManager.PasswordStrength.STRONG -> R.color.proxy_fast
                        EncryptedBackupManager.PasswordStrength.GOOD -> R.color.tertiary
                        EncryptedBackupManager.PasswordStrength.FAIR -> R.color.proxy_medium
                        EncryptedBackupManager.PasswordStrength.WEAK -> R.color.error_red
                    }
                    strengthView.setTextColor(ContextCompat.getColor(ctx, colorRes))
                }
            })
        }
        wrap.addView(input)
        wrap.addView(strengthView)
        MaterialAlertDialogBuilder(ctx)
            .setTitle(if (isExport) R.string.enc_backup_export_title else R.string.enc_backup_import_title)
            .setMessage(R.string.enc_backup_dialog_msg)
            .setView(wrap)
            .setPositiveButton(R.string.done) { _, _ ->
                val pw = input.text?.toString().orEmpty()
                if (pw.length < 4) {
                    toast(R.string.vault_pin_too_short)
                    return@setPositiveButton
                }
                pendingEncryptedPassword = pw
                if (isExport) {
                    exportEncryptedLauncher.launch(EncryptedBackupManager.suggestedFileName())
                } else {
                    importEncryptedLauncher.launch(arrayOf("application/octet-stream", "*/*"))
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        private const val CONTACT_EMAIL = "support@lqstudio.uk"
        private const val LICENSES = "licenses"
    }
}
