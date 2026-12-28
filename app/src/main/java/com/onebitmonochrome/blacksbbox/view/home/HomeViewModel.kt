package com.onebitmonochrome.blacksbbox.view.home

import android.content.pm.ApplicationInfo
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.util.Log
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.MutableLiveData
import com.onebitmonochrome.blacksbbox.app.App
import com.onebitmonochrome.blacksbbox.data.AppsRepository
import com.onebitmonochrome.blacksbbox.data.CloneStore
import com.onebitmonochrome.blacksbbox.data.GmsRepository
import com.onebitmonochrome.blacksbbox.util.AppLockManager
import com.onebitmonochrome.blacksbbox.util.CloneCustomization
import com.onebitmonochrome.blacksbbox.util.LocationMotionPrefs
import com.onebitmonochrome.blacksbbox.view.base.BaseViewModel
import top.niunaijun.blackbox.BlackBoxCore
import android.net.Uri
import com.onebitmonochrome.blacksbbox.util.CloneCustomization
import top.niunaijun.blackbox.fake.device.DevicePresets
import top.niunaijun.blackbox.fake.device.DeviceSpoofManager
import top.niunaijun.blackbox.core.GmsCore
import top.niunaijun.blackbox.fake.device.DeviceSpoofManager
import top.niunaijun.blackbox.fake.frameworks.BLocationManager
import java.util.Locale

sealed class HomeItem {
    abstract val key: String

    data class CloneItem(
        val clone: CloneStore.Clone,
        val name: String,
        val icon: Drawable?,
        val baseIcon: Drawable? = null,
        val locationBadge: String? = null,
        val isLocked: Boolean = false
    ) : HomeItem() {
        override val key: String get() = clone.key
    }

    data class FolderItem(val folder: CloneStore.Folder, val clones: List<CloneItem>) : HomeItem() {
        override val key: String get() = folder.key
    }
}

class HomeViewModel(private val repo: AppsRepository) : BaseViewModel() {

    val groupLiveData = MutableLiveData<CloneStore.Group>()

    val itemsLiveData = MutableLiveData<List<HomeItem>>()

    val loadedLiveData = MutableLiveData<Boolean>(false)

    val resultLiveData = MutableLiveData<String>()

    val launchLiveData = MutableLiveData<Boolean>()

    /** Engine apps by clone key, from the last refresh. */
    @Volatile
    private var installed: Map<String, ApplicationInfo> = emptyMap()

    @Volatile
    private var hasLoadedFromEngine: Boolean = false

    @Volatile
    private var searchQuery: String = ""

    private val baseIconCache = mutableMapOf<String, Drawable?>()

    fun refresh() {
        launchOnUI { load() }
    }

    /** Re-reads the layout without asking the engine again; skipped until initial load finishes to prevent empty-screen flash. */
    fun refreshLayout() {
        if (!hasLoadedFromEngine) return
        launchOnUI { publish() }
    }

    fun setSearchQuery(query: String) {
        val trimmed = query.trim()
        if (searchQuery == trimmed) return
        searchQuery = trimmed
        if (hasLoadedFromEngine) {
            launchOnUI { publish() }
        }
    }

    fun currentSearchQuery(): String = searchQuery

    fun installWithOptions(
        source: String,
        groupId: Long,
        customName: String? = null,
        customIconUri: String? = null,
        devicePresetIndex: Int = -1,
        onInstalled: ((userId: Int, packageName: String, label: String) -> Unit)? = null
    ) {
        launchOnUI {
            val core = BlackBoxCore.get()
            val userId = CloneStore.allocateUserId(core.users.map { it.id })
            val result = repo.installApk(source, userId, resultLiveData)
            if (result != null && result.success && !result.packageName.isNullOrEmpty()) {
                val pkg = result.packageName
                val appInfo = core.getInstalledApplications(0, userId)?.firstOrNull { it.packageName == pkg }
                val baseName = appInfo?.let { repo.safeLoadAppLabel(it) } ?: pkg
                val finalLabel = customName?.trim()?.takeIf { it.isNotEmpty() } ?: numberedLabel(pkg, baseName)
                GmsRepository.addClone(userId, pkg, finalLabel, groupId)
                    ?.let { resultLiveData.postValue(it) }
                if (!customIconUri.isNullOrBlank()) {
                    runCatching {
                        CloneCustomization.saveCustomIcon(App.getContext(), userId, pkg, Uri.parse(customIconUri))
                    }
                }
                if (devicePresetIndex >= 0) {
                    runCatching {
                        val preset = DevicePresets.all().getOrNull(devicePresetIndex)
                        if (preset != null) {
                            val profile = DeviceSpoofManager.presetProfile(preset, DeviceSpoofManager.getProfile(userId))
                            DeviceSpoofManager.saveUserProfile(
                                userId,
                                profile.marketName,
                                profile.manufacturer,
                                profile.model,
                                profile.serial,
                                profile.androidId,
                                profile.oaid
                            )
                        }
                    }
                }
                load()
                onInstalled?.invoke(userId, pkg, finalLabel)
            } else {
                load()
            }
        }
    }

    fun install(source: String, groupId: Long) {
        installBatch(listOf(source), groupId)
    }

    fun installBatch(sources: List<String>, groupId: Long) {
        if (sources.isEmpty()) return
        launchOnUI {
            val core = BlackBoxCore.get()
            var successCount = 0
            for (source in sources) {
                val userId = CloneStore.allocateUserId(core.users.map { it.id })
                val batchFeedback = if (sources.size == 1) resultLiveData else MutableLiveData<String>()
                val result = repo.installApk(source, userId, batchFeedback)
                if (result != null && result.success && !result.packageName.isNullOrEmpty()) {
                    val pkg = result.packageName
                    val appInfo = core.getInstalledApplications(0, userId)?.firstOrNull { it.packageName == pkg }
                    val baseName = appInfo?.let { repo.safeLoadAppLabel(it) } ?: pkg
                    GmsRepository.addClone(userId, pkg, numberedLabel(pkg, baseName), groupId)
                        ?.let { if (sources.size == 1) resultLiveData.postValue(it) }
                    successCount++
                }
            }
            if (sources.size > 1) {
                resultLiveData.postValue(
                    App.getContext().getString(
                        com.onebitmonochrome.blacksbbox.R.string.batch_clone_done,
                        successCount,
                        sources.size
                    )
                )
            }
            load()
        }
    }

    fun delete(clone: CloneStore.Clone) {
        launchOnUI {
            val core = BlackBoxCore.get()
            if (!CloneStore.preserveGalleryBeforeUninstall(clone.userId)) {
                resultLiveData.postValue(App.getContext().getString(com.onebitmonochrome.blacksbbox.R.string.gallery_preserve_failed))
                return@launchOnUI
            }
            GmsRepository.rememberBeforeRemoval(clone.userId)
            repo.unInstall(clone.packageName, clone.userId, resultLiveData)
            try {
                if (core.users.any { it.id == clone.userId }) {
                    val remaining = core.getInstalledApplications(0, clone.userId)?.map { it.packageName }
                    if (remaining == null || clone.packageName in remaining) {
                        load()
                        return@launchOnUI
                    }
                    val onlyCompanions = remaining.isNotEmpty() && remaining.all {
                        GmsCore.isGoogleAppOrService(it) &&
                            CloneStore.clone(CloneStore.cloneKey(clone.userId, it)) == null
                    }
                    if (remaining.isEmpty() || (onlyCompanions && core.uninstallGms(clone.userId))) {
                        core.deleteUser(clone.userId)
                        DeviceSpoofManager.resetToDefaults(clone.userId)
                    }
                } else {
                    DeviceSpoofManager.resetToDefaults(clone.userId)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error removing user ${clone.userId}: ${e.message}")
            }
            val ctx = App.getContext()
            runCatching { top.niunaijun.blackbox.fake.network.ProxyConfig.forget(clone.userId, clone.packageName) }
            runCatching { BLocationManager.disableFakeLocation(clone.userId, clone.packageName) }
            runCatching { LocationMotionPrefs.clearClone(clone.userId, clone.packageName, ctx) }
            runCatching { CloneCustomization.clear(ctx, clone.userId, clone.packageName) }
            runCatching { AppLockManager.setCloneLocked(ctx, clone.key, false) }
            CloneStore.removeClone(clone.key)
            load()
        }
    }

    fun moveToGroup(key: String, groupId: Long) {
        launchOnUI {
            GmsRepository.move(key, groupId)?.let(resultLiveData::postValue)
            load()
        }
    }

    fun clearData(clone: CloneStore.Clone) {
        launchOnUI { repo.clearApkData(clone.packageName, clone.userId, resultLiveData) }
    }

    fun launch(clone: CloneStore.Clone) {
        launchOnUI { repo.launchApk(clone.packageName, clone.userId, launchLiveData) }
    }

    private fun load() {
        try {
            DeviceSpoofManager.ensureInstallSalt()
            val core = BlackBoxCore.get()
            val byUser = mutableMapOf<Int, List<ApplicationInfo>>()
            for (user in core.users) {
                byUser[user.id] = core.getInstalledApplications(0, user.id) ?: emptyList()
            }
            CloneStore.reconcile(byUser.mapValues { (_, apps) -> apps.map { it.packageName } })
            installed = byUser.flatMap { (userId, apps) ->
                apps.map { CloneStore.cloneKey(userId, it.packageName) to it }
            }.toMap()
            hasLoadedFromEngine = true
        } catch (e: Exception) {
            Log.e(TAG, "Error reading installed clones: ${e.message}")
            hasLoadedFromEngine = true
        }
        loadedLiveData.postValue(true)
        publish()
    }

    private fun publish() {
        val group = CloneStore.currentGroup()
        val q = searchQuery
        val allItems = group.items.mapNotNull { key ->
            if (CloneStore.isFolderKey(key)) {
                val folder = CloneStore.folder(key.drop(2).toLong()) ?: return@mapNotNull null
                val clones = folder.items.mapNotNull { cloneItem(it) }
                if (clones.isEmpty()) null else HomeItem.FolderItem(folder, clones)
            } else {
                cloneItem(key)
            }
        }
        val items = if (q.isEmpty()) {
            allItems
        } else {
            val matches = mutableListOf<HomeItem>()
            for (item in allItems) {
                when (item) {
                    is HomeItem.CloneItem -> {
                        if (item.name.contains(q, ignoreCase = true) ||
                            item.clone.packageName.contains(q, ignoreCase = true)
                        ) {
                            matches += item
                        }
                    }
                    is HomeItem.FolderItem -> {
                        for (c in item.clones) {
                            if (c.name.contains(q, ignoreCase = true) ||
                                c.clone.packageName.contains(q, ignoreCase = true)
                            ) {
                                matches += c
                            }
                        }
                    }
                }
            }
            matches
        }
        groupLiveData.postValue(group)
        itemsLiveData.postValue(items)
    }

    private fun cloneItem(key: String): HomeItem.CloneItem? {
        val clone = CloneStore.clone(key) ?: return null
        val appInfo = installed[key] ?: return null
        val ctx = App.getContext()
        val name = clone.label ?: repo.safeLoadAppLabel(appInfo)
        val baseIcon = synchronized(baseIconCache) {
            baseIconCache.getOrPut(clone.packageName) { repo.safeLoadAppIcon(appInfo)?.let(::rasterize) }
        }
        val effectiveIcon = CloneCustomization.resolveIcon(ctx, clone.userId, clone.packageName, baseIcon)
        val locBadge = resolveLocationBadge(ctx, clone.userId, clone.packageName)
        val locked = AppLockManager.isCloneLocked(ctx, clone.key)
        return HomeItem.CloneItem(clone, name, effectiveIcon, baseIcon, locBadge, locked)
    }

    private fun resolveLocationBadge(ctx: android.content.Context, userId: Int, pkg: String): String? {
        return try {
            val pattern = BLocationManager.get().getPattern(userId, pkg)
            if (pattern == BLocationManager.CLOSE_MODE) return null
            val loc = BLocationManager.get().getLocation(userId, pkg) ?: return null
            val place = LocationMotionPrefs.getConfig(userId, pkg, ctx).placeLabel
            if (place.isNotBlank()) place.take(12)
            else String.format(Locale.US, "%.2f,%.2f", loc.latitude, loc.longitude)
        } catch (_: Exception) {
            null
        }
    }

    private fun rasterize(icon: Drawable): Drawable {
        if (icon is BitmapDrawable) return icon
        val res = App.getContext().resources
        val px = (ICON_DP * res.displayMetrics.density).toInt().coerceAtLeast(1)
        return BitmapDrawable(res, icon.toBitmap(px, px))
    }

    private fun numberedLabel(pkg: String, baseName: String): String? {
        val others = CloneStore.clonesOf(pkg)
        if (others.isEmpty()) return null
        val used = others.map { it.label ?: baseName }.toSet()
        var n = others.size + 1
        while ("$baseName $n" in used) n++
        return "$baseName $n"
    }

    companion object {
        private const val TAG = "HomeViewModel"
        private const val ICON_DP = 56
    }
}
