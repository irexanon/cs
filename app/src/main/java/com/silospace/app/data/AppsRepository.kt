package com.silospace.app.data

import android.content.pm.ApplicationInfo
import android.net.Uri
import android.util.Log
import android.webkit.URLUtil
import androidx.lifecycle.MutableLiveData
import java.io.File
import com.silospace.app.app.App
import com.silospace.engine.CloneSpaceCore
import com.silospace.engine.utils.AbiUtils
import com.silospace.engine.utils.compat.CloneDisplayName
import com.silospace.app.R
import com.silospace.app.app.AppManager
import com.silospace.app.bean.AppInfo
import com.silospace.app.bean.InstalledAppBean
import com.silospace.app.util.CloneCustomization
import com.silospace.app.util.CloneNaming
import com.silospace.app.util.MemoryManager
import com.silospace.app.util.VirtualCloneStore
import com.silospace.app.util.getString
import com.silospace.app.util.independent.IndependentStore


class AppsRepository {
    val TAG: String = "AppsRepository"
    private var mInstalledList = mutableListOf<AppInfo>()

    
    private fun safeLoadAppLabel(applicationInfo: ApplicationInfo): String {
        return try {
            CloneSpaceCore.getPackageManager().getApplicationLabel(applicationInfo).toString()
        } catch (e: Exception) {
            Log.w(TAG, "Failed to load label for ${applicationInfo.packageName}: ${e.message}")
            applicationInfo.packageName 
        }
    }

    
    private fun safeLoadAppIcon(
            applicationInfo: ApplicationInfo
    ): android.graphics.drawable.Drawable? {
        return try {
            // Never skip icon loading under memory pressure: a null
            // icon is baked into the posted list, and the home retry
            // only fires when the whole list is empty, so a cold
            // start under transient heap pressure showed blank icons
            // until the next manual refresh. Icons are scaled to
            // 96px below; loading them is not the memory risk.
            val icon = loadIconWithFallback(applicationInfo)

            
            if (icon is android.graphics.drawable.BitmapDrawable) {
                val bitmap = icon.bitmap
                
                if (bitmap.width > 96 || bitmap.height > 96) {
                    try {
                        val scaledBitmap =
                                android.graphics.Bitmap.createScaledBitmap(bitmap, 96, 96, true)
                        // Host resources, not
                        // getResourcesForApplication(packageName): that
                        // throws NameNotFoundException for a virtual
                        // clone whose original is not installed on the
                        // host, and the outer catch then discarded the
                        // whole icon. A BitmapDrawable only needs
                        // display metrics from resources.
                        android.graphics.drawable.BitmapDrawable(
                                App.getContext().resources,
                                scaledBitmap
                        )
                    } catch (e: Exception) {
                        Log.w(
                                TAG,
                                "Failed to scale icon for ${applicationInfo.packageName}: ${e.message}"
                        )
                        icon
                    }
                } else {
                    icon
                }
            } else {
                icon
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to load icon for ${applicationInfo.packageName}: ${e.message}")
            null 
        }
    }

    /**
     * Host PackageManager first; if that fails (virtual clone whose
     * original app is not installed on the host, so the host PM has
     * no resources for the package), load the icon straight from the
     * clone's own APK copy at sourceDir.
     */
    private fun loadIconWithFallback(
            applicationInfo: ApplicationInfo
    ): android.graphics.drawable.Drawable? {
        val pm = CloneSpaceCore.getPackageManager()
        try {
            pm.getApplicationIcon(applicationInfo)?.let { return it }
        } catch (e: Exception) {
            Log.w(TAG, "Host icon load failed for ${applicationInfo.packageName}: ${e.message}")
        }
        val sourceDir = applicationInfo.sourceDir
        if (!sourceDir.isNullOrBlank()) {
            try {
                val archiveInfo = pm.getPackageArchiveInfo(sourceDir, 0)
                val archiveApp = archiveInfo?.applicationInfo
                if (archiveApp != null) {
                    archiveApp.sourceDir = sourceDir
                    archiveApp.publicSourceDir = sourceDir
                    archiveApp.splitSourceDirs = applicationInfo.splitSourceDirs
                    archiveApp.splitPublicSourceDirs = applicationInfo.splitPublicSourceDirs
                    return archiveApp.loadIcon(pm)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Archive icon load failed for ${applicationInfo.packageName}: ${e.message}")
            }
        }
        return null
    }

    fun previewInstallList() {
        try {
            synchronized(mInstalledList) {
                val installedApplications: List<ApplicationInfo> =
                        CloneSpaceCore.getPackageManager().getInstalledApplications(0)
                val installedList = mutableListOf<AppInfo>()

                for (installedApplication in installedApplications) {
                    try {
                        val file = File(installedApplication.sourceDir)

                        if ((installedApplication.flags and ApplicationInfo.FLAG_SYSTEM) != 0)
                                continue

                        if (!AbiUtils.isSupport(file)) continue

                        
                        if (CloneSpaceCore.get().isCloneSpaceApp(installedApplication.packageName)) {
                            Log.d(
                                    TAG,
                                    "Filtering out SiloSpace app: ${installedApplication.packageName}"
                            )
                            continue
                        }

                        val isXpModule = false

                        val info =
                                AppInfo(
                                        safeLoadAppLabel(installedApplication),
                                        safeLoadAppIcon(
                                                installedApplication
                                        ), 
                                        installedApplication.packageName,
                                        installedApplication.sourceDir,
                                        isXpModule
                                )
                        installedList.add(info)
                    } catch (e: Exception) {
                        Log.e(
                                TAG,
                                "Error processing app ${installedApplication.packageName}: ${e.message}"
                        )
                    }
                }
                this.mInstalledList.clear()
                this.mInstalledList.addAll(installedList)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error in previewInstallList: ${e.message}")
        }
    }

    private fun postInstalledAppList(
            userID: Int,
            appsLiveData: MutableLiveData<List<InstalledAppBean>>
    ) {
        // Snapshot under lock; map outside it so a concurrent refresh
        // (previewInstallList) is not blocked by isInstalled() calls.
        val snapshot = synchronized(mInstalledList) { mInstalledList.toList() }
        val ctx = App.getContext()
        val independentCounts = try {
            IndependentStore.listInstances(ctx, userID).groupingBy { it.orig }.eachCount()
        } catch (_: Exception) {
            emptyMap()
        }
        val newInstalledList =
                snapshot.map {
                    val virtualCount = VirtualCloneStore.countVirtualClones(ctx, userID, it.packageName)
                    val totalCount = virtualCount + (independentCounts[it.packageName] ?: 0)
                    InstalledAppBean(
                            it.name,
                            it.icon,
                            it.packageName,
                            it.sourceDir,
                            totalCount > 0,
                            totalCount
                    )
                }
        appsLiveData.postValue(newInstalledList)
    }

    fun getInstalledAppList(
            userID: Int,
            loadingLiveData: MutableLiveData<Boolean>,
            appsLiveData: MutableLiveData<List<InstalledAppBean>>
    ) {
        try {
            // Refresh on every entry so host apps installed since the last
            // visit show up without killing the process. If a cache exists,
            // post it first so the page is usable instantly, then re-query
            // the package manager and post the fresh list. On first open
            // (empty cache) show loading and fill before mapping — the UI
            // used to call previewInstallList() only after a non-empty
            // result, so the first open always posted an empty list.
            val hadCache = synchronized(mInstalledList) { mInstalledList.isNotEmpty() }
            if (hadCache) {
                postInstalledAppList(userID, appsLiveData)
                loadingLiveData.postValue(false)
            } else {
                loadingLiveData.postValue(true)
            }
            previewInstallList()
            postInstalledAppList(userID, appsLiveData)
            loadingLiveData.postValue(false)
        } catch (e: Exception) {
            Log.e(TAG, "Error in getInstalledAppList: ${e.message}")
            loadingLiveData.postValue(false)
            // Keep whatever is already on screen if a refresh failed;
            // only report empty when there is nothing cached to show.
            val hasCache = synchronized(mInstalledList) { mInstalledList.isNotEmpty() }
            if (!hasCache) {
                appsLiveData.postValue(emptyList())
            }
        }
    }

    fun getVmInstallList(userId: Int, appsLiveData: MutableLiveData<List<AppInfo>>) {
        try {
            
            if (MemoryManager.isMemoryCritical()) {
                Log.w(
                        TAG,
                        "Memory critical (${MemoryManager.getMemoryUsagePercentage()}%), forcing garbage collection"
                )
                MemoryManager.forceGarbageCollectionIfNeeded()
            }

            val cloneSpaceCore = CloneSpaceCore.get()

            
            val users = cloneSpaceCore.users
            Log.d(TAG, "getVmInstallList: userId=$userId, total users=${users.size}")
            users.forEach { user -> Log.d(TAG, "User: id=${user.id}, name=${user.name}") }

            val sortListData = AppManager.mRemarkSharedPreferences.getString("AppList$userId", "")
            val sortList = sortListData?.split(",")

            
            var applicationList: List<ApplicationInfo>? = null
            var retryCount = 0
            val maxRetries = 3

            while (applicationList == null && retryCount < maxRetries) {
                try {
                    applicationList = cloneSpaceCore.getInstalledApplications(0, userId)
                    if (applicationList == null) {
                        Log.w(
                                TAG,
                                "getVmInstallList: Attempt ${retryCount + 1} returned null, retrying..."
                        )
                        retryCount++
                        Thread.sleep(100) 
                    }
                } catch (e: Exception) {
                    Log.e(
                            TAG,
                            "getVmInstallList: Error getting applications on attempt ${retryCount + 1}: ${e.message}"
                    )
                    retryCount++
                    if (retryCount < maxRetries) {
                        Thread.sleep(200) 
                    }
                }
            }

            
            if (applicationList == null) {
                Log.e(
                        TAG,
                        "getVmInstallList: applicationList is null for userId=$userId after $maxRetries attempts"
                )
                appsLiveData.postValue(emptyList())
                return
            }

            
            Log.d(
                    TAG,
                    "getVmInstallList: userId=$userId, applicationList.size=${applicationList.size}"
            )
            if (applicationList.isNotEmpty()) {
                Log.d(TAG, "First app: ${applicationList.first().packageName}")
            } else {
                Log.w(TAG, "getVmInstallList: No applications found for userId=$userId")
            }

            val ctx = App.getContext()
            val appInfoList = mutableListOf<AppInfo>()

            fun addVirtualAppsForUser(targetUid: Int, list: List<ApplicationInfo>, onlyPkg: String? = null) {
                list.forEachIndexed { index, applicationInfo ->
                    try {
                        if (index > 0 && index % 25 == 0 && MemoryManager.isMemoryCritical()) {
                            MemoryManager.forceGarbageCollectionIfNeeded()
                        }
                        if (applicationInfo == null) return@forEachIndexed
                        val pkg = applicationInfo.packageName
                        if (pkg.isNullOrBlank()) return@forEachIndexed
                        if (onlyPkg != null && pkg != onlyPkg) return@forEachIndexed
                        if (com.silospace.engine.core.GmsCore.isGoogleAppOrService(pkg)) {
                            return@forEachIndexed
                        }
                        val resolvedIcon = CloneCustomization.resolveIcon(
                                ctx,
                                targetUid,
                                pkg,
                                safeLoadAppIcon(applicationInfo)
                        )
                        val info = AppInfo(
                                name = CloneDisplayName.get(ctx, targetUid, pkg)
                                        ?: safeLoadAppLabel(applicationInfo),
                                icon = resolvedIcon,
                                packageName = pkg,
                                sourceDir = applicationInfo.sourceDir ?: "",
                                isXpModule = false,
                                targetUserId = targetUid
                        )
                        appInfoList.add(info)
                    } catch (e: Exception) {
                        Log.e(TAG, "getVmInstallList: Error processing app ${applicationInfo?.packageName}: ${e.message}")
                    }
                }
            }

            addVirtualAppsForUser(userId, applicationList)

            // Also load unlimited same-app virtual clone sub-slots belonging to this space.
            val slots = VirtualCloneStore.listSlots(ctx, userId)
            for (slot in slots) {
                try {
                    val slotApps = cloneSpaceCore.getInstalledApplications(0, slot.slotUserId)
                    if (slotApps != null && slotApps.any { it.packageName == slot.packageName }) {
                        addVirtualAppsForUser(slot.slotUserId, slotApps, onlyPkg = slot.packageName)
                    } else if (users.isNotEmpty() && users.none { it.id == slot.slotUserId }) {
                        VirtualCloneStore.removeSlot(ctx, userId, slot.slotUserId)
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to load sub-slot ${slot.slotUserId} (${slot.packageName}): ${e.message}")
                }
            }

            if (!sortList.isNullOrEmpty()) {
                try {
                    appInfoList.sortWith { a, b ->
                        val keyA = "${a.packageName}#${a.effectiveUserId(userId)}"
                        val keyB = "${b.packageName}#${b.effectiveUserId(userId)}"
                        var idxA = sortList.indexOf(keyA)
                        if (idxA < 0) idxA = sortList.indexOf(a.packageName)
                        var idxB = sortList.indexOf(keyB)
                        if (idxB < 0) idxB = sortList.indexOf(b.packageName)
                        val normA = if (idxA < 0) Int.MAX_VALUE else idxA
                        val normB = if (idxB < 0) Int.MAX_VALUE else idxB
                        normA.compareTo(normB)
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "getVmInstallList: Error sorting applications: ${e.message}")
                }
            }

            Log.d(
                    TAG,
                    "getVmInstallList: processed ${appInfoList.size} apps - ${MemoryManager.getMemoryInfo()}"
            )

            
            try {
                appsLiveData.postValue(appInfoList)
            } catch (e: Exception) {
                Log.e(TAG, "getVmInstallList: Error posting to LiveData: ${e.message}")
                
                try {
                    android.os.Handler(android.os.Looper.getMainLooper()).post {
                        try {
                            appsLiveData.postValue(appInfoList)
                        } catch (e2: Exception) {
                            Log.e(
                                    TAG,
                                    "getVmInstallList: Fallback posting also failed: ${e2.message}"
                            )
                        }
                    }
                } catch (e3: Exception) {
                    Log.e(
                            TAG,
                            "getVmInstallList: Could not schedule fallback posting: ${e3.message}"
                    )
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error in getVmInstallList: ${e.message}")
            try {
                appsLiveData.postValue(emptyList())
            } catch (e2: Exception) {
                Log.e(TAG, "getVmInstallList: Error posting empty list: ${e2.message}")
            }
        }
    }

    private fun resolveSourcePackageName(source: String): String? {
        if (URLUtil.isValidUrl(source) || source.startsWith("content://") || source.startsWith("file://")) {
            return null
        }
        if (source.contains("/")) {
            return try {
                CloneSpaceCore.getPackageManager().getPackageArchiveInfo(source, 0)?.packageName
            } catch (_: Exception) {
                null
            }
        }
        return source
    }

    private fun installSingleVirtualClone(
            source: String,
            spaceId: Int,
            desiredBaseName: String?
    ): com.silospace.engine.entity.pm.InstallResult {
        val ctx = App.getContext()
        val cloneSpaceCore = CloneSpaceCore.get()
        val knownPkg = resolveSourcePackageName(source)
        val alreadyInPrimary = if (knownPkg != null) {
            try {
                cloneSpaceCore.isInstalled(knownPkg, spaceId)
            } catch (_: Exception) {
                false
            }
        } else {
            false
        }

        // First clone goes straight into spaceId; every subsequent clone of
        // the same app allocates an isolated sub-slot userId >= 1000 so
        // unlimited clones coexist on the same home grid with separate data
        // and separate DeviceProfiles.
        var targetUid = spaceId
        var allocatedSlot = false
        if (alreadyInPrimary) {
            targetUid = VirtualCloneStore.allocateSlot(ctx, spaceId, knownPkg ?: source)
            allocatedSlot = true
            try {
                cloneSpaceCore.createUser(targetUid)
                if (cloneSpaceCore.isInstallGms(spaceId)) {
                    try {
                        cloneSpaceCore.installGms(targetUid)
                    } catch (e: Exception) {
                        Log.w(TAG, "Optional GMS sync for sub-slot $targetUid failed: ${e.message}")
                    }
                }
            } catch (e: Exception) {
                VirtualCloneStore.removeSlot(ctx, spaceId, targetUid)
                throw e
            }
        }

        val installResult =
                if (URLUtil.isValidUrl(source) || source.startsWith("content://")) {
                    cloneSpaceCore.installPackageAsUser(Uri.parse(source), targetUid)
                } else {
                    cloneSpaceCore.installPackageAsUser(source, targetUid)
                }

        if (installResult.success) {
            val installedPkg = installResult.packageName
            if (allocatedSlot) {
                VirtualCloneStore.updateSlotPackage(ctx, spaceId, targetUid, installedPkg)
            }
            val labelFallback = desiredBaseName?.takeIf { it.isNotBlank() } ?: try {
                val info = cloneSpaceCore.getInstalledApplications(0, targetUid)
                        ?.firstOrNull { it.packageName == installedPkg }
                if (info != null) safeLoadAppLabel(info) else installedPkg
            } catch (_: Exception) {
                installedPkg
            }
            val shouldSetName = !desiredBaseName.isNullOrBlank() || allocatedSlot
            if (shouldSetName) {
                val unique = CloneNaming.uniqueName(
                        ctx,
                        spaceId,
                        labelFallback,
                        excludePackage = if (allocatedSlot) null else installedPkg
                )
                if (!unique.isNullOrBlank()) {
                    CloneDisplayName.set(ctx, targetUid, installedPkg, unique)
                }
            }
            updateAppSortList(spaceId, "$installedPkg#$targetUid", true)
        } else if (allocatedSlot) {
            VirtualCloneStore.removeSlot(ctx, spaceId, targetUid)
            try {
                cloneSpaceCore.deleteUser(targetUid)
            } catch (_: Exception) {
            }
        }
        return installResult
    }

    fun installApk(
            source: String,
            userId: Int,
            resultLiveData: MutableLiveData<String>,
            cloneName: String? = null,
            count: Int = 1,
            progressLiveData: MutableLiveData<String>? = null
    ) {
        try {
            if (source.contains("clonespace") ||
                            source.contains("silospace") ||
                            source.contains("vspace") ||
                            source.contains("virtual")
            ) {
                try {
                    val hostPackageName = CloneSpaceCore.getHostPkg()
                    if (!URLUtil.isValidUrl(source) && !source.startsWith("content://")) {
                        val file = File(source)
                        if (file.exists()) {
                            val packageInfo =
                                    CloneSpaceCore.getPackageManager()
                                            .getPackageArchiveInfo(source, 0)
                            if (packageInfo != null && packageInfo.packageName == hostPackageName) {
                                resultLiveData.postValue(
                                        "Cannot install SiloSpace app from within CloneSpace. This would create infinite recursion and is not allowed for security reasons."
                                )
                                return
                            }
                        }
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Could not verify if this is SiloSpace app: ${e.message}")
                }
            }

            val total = count.coerceIn(1, 20)
            var successCount = 0
            var lastError: String? = null
            for (i in 1..total) {
                if (total > 1) {
                    progressLiveData?.postValue(
                            App.getContext().getString(R.string.batch_installing_progress, i, total)
                    )
                }
                val result = installSingleVirtualClone(source, userId, cloneName)
                if (result.success) {
                    successCount++
                } else {
                    lastError = result.msg
                }
            }

            scanUser()
            if (total == 1) {
                if (successCount == 1) {
                    resultLiveData.postValue(getString(R.string.install_success))
                } else {
                    resultLiveData.postValue(getString(R.string.install_fail, lastError ?: ""))
                }
            } else {
                val failCount = total - successCount
                val summary = if (failCount == 0) {
                    App.getContext().getString(R.string.batch_install_done, successCount)
                } else {
                    App.getContext().getString(R.string.batch_install_partial, successCount, total, failCount)
                }
                resultLiveData.postValue(summary)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error installing APK: ${e.message}")
            resultLiveData.postValue("Installation failed: ${e.message}")
        }
    }

    fun installBatch(
            sources: List<String>,
            userId: Int,
            progressLiveData: MutableLiveData<String>,
            resultLiveData: MutableLiveData<String>
    ) {
        var successCount = 0
        var failCount = 0
        sources.forEachIndexed { index, source ->
            try {
                progressLiveData.postValue(
                        App.getContext().getString(
                                R.string.batch_installing_progress,
                                index + 1,
                                sources.size
                        )
                )
                val installResult = installSingleVirtualClone(source, userId, null)
                if (installResult.success) {
                    successCount++
                } else {
                    failCount++
                }
            } catch (e: Exception) {
                Log.e(TAG, "Batch install failed for $source: ${e.message}")
                failCount++
            }
        }
        scanUser()
        val summary = if (failCount == 0) {
            App.getContext().getString(R.string.batch_install_done, successCount)
        } else {
            App.getContext().getString(
                    R.string.batch_install_partial,
                    successCount,
                    sources.size,
                    failCount
            )
        }
        resultLiveData.postValue(summary)
    }

    fun unInstall(
            packageName: String,
            targetUserId: Int,
            resultLiveData: MutableLiveData<String>,
            spaceId: Int = targetUserId
    ) {
        try {
            val ctx = App.getContext()
            val core = CloneSpaceCore.get()
            core.uninstallPackageAsUser(packageName, targetUserId)
            CloneDisplayName.clear(ctx, targetUserId, packageName)
            CloneCustomization.clear(ctx, targetUserId, packageName)
            if (VirtualCloneStore.isSlotUserId(targetUserId)) {
                VirtualCloneStore.removeSlotByUserId(ctx, targetUserId)
                try {
                    core.deleteUser(targetUserId)
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to delete sub-slot user $targetUserId: ${e.message}")
                }
            }
            updateAppSortList(spaceId, "$packageName#$targetUserId", false)
            if (targetUserId == spaceId) {
                updateAppSortList(spaceId, packageName, false)
            }
            scanUser()
            resultLiveData.postValue(getString(R.string.uninstall_success))
        } catch (e: Exception) {
            Log.e(TAG, "Error uninstalling APK: ${e.message}")
            resultLiveData.postValue("Uninstallation failed: ${e.message}")
        }
    }

    fun launchApk(packageName: String, userId: Int, launchLiveData: MutableLiveData<Boolean>) {
        try {
            val result = CloneSpaceCore.get().launchApk(packageName, userId)
            launchLiveData.postValue(result)
        } catch (e: Exception) {
            Log.e(TAG, "Error launching APK: ${e.message}")
            launchLiveData.postValue(false)
        }
    }

    fun clearApkData(packageName: String, userID: Int, resultLiveData: MutableLiveData<String>) {
        try {
            CloneSpaceCore.get().clearPackage(packageName, userID)
            resultLiveData.postValue(getString(R.string.clear_success))
        } catch (e: Exception) {
            Log.e(TAG, "Error clearing APK data: ${e.message}")
            resultLiveData.postValue("Clear failed: ${e.message}")
        }
    }

    private fun scanUser() {
        try {
            val cloneSpaceCore = CloneSpaceCore.get()
            val userList = cloneSpaceCore.users
                    .filter { !VirtualCloneStore.isSlotUserId(it.id) }
                    .sortedBy { it.id }

            if (userList.isEmpty()) {
                return
            }

            val id = userList.last().id
            val ctx = App.getContext()

            val hasIndependent = try {
                IndependentStore.listInstances(ctx, id).isNotEmpty()
            } catch (e: Exception) {
                false
            }
            val hasSubSlots = try {
                VirtualCloneStore.listSlots(ctx, id).isNotEmpty()
            } catch (e: Exception) {
                false
            }
            if (!hasIndependent && !hasSubSlots &&
                cloneSpaceCore.getInstalledApplications(0, id).isEmpty()
            ) {
                cloneSpaceCore.deleteUser(id)
                CloneDisplayName.clearSpace(ctx, id)
                CloneCustomization.clearSpace(ctx, id)
                AppManager.mRemarkSharedPreferences.edit().apply {
                    remove("Remark$id")
                    remove("AppList$id")
                    apply()
                }
                scanUser()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error in scanUser: ${e.message}")
        }
    }

    private fun updateAppSortList(userID: Int, key: String, isAdd: Boolean) {
        try {
            val savedSortList = AppManager.mRemarkSharedPreferences.getString("AppList$userID", "")

            val sortList = linkedSetOf<String>()
            if (!savedSortList.isNullOrBlank()) {
                sortList.addAll(savedSortList.split(",").filter { it.isNotBlank() })
            }

            if (isAdd) {
                sortList.add(key)
            } else {
                sortList.remove(key)
            }

            AppManager.mRemarkSharedPreferences.edit().apply {
                putString("AppList$userID", sortList.joinToString(","))
                apply()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error updating app sort list: ${e.message}")
        }
    }

    fun updateApkOrder(userID: Int, dataList: List<AppInfo>) {
        try {
            AppManager.mRemarkSharedPreferences.edit().apply {
                putString(
                        "AppList$userID",
                        dataList.joinToString(",") { "${it.packageName}#${it.effectiveUserId(userID)}" }
                )
                apply()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error updating APK order: ${e.message}")
        }
    }
}
