package com.aiyakuaile.clonespace.data

import android.content.pm.ApplicationInfo
import android.net.Uri
import android.util.Log
import android.webkit.URLUtil
import androidx.lifecycle.MutableLiveData
import java.io.File
import com.aiyakuaile.clonespace.app.App
import com.aiyakuaile.clonespace.engine.CloneSpaceCore
import com.aiyakuaile.clonespace.engine.utils.AbiUtils
import com.aiyakuaile.clonespace.engine.utils.compat.CloneDisplayName
import com.aiyakuaile.clonespace.R
import com.aiyakuaile.clonespace.app.AppManager
import com.aiyakuaile.clonespace.bean.AppInfo
import com.aiyakuaile.clonespace.bean.InstalledAppBean
import com.aiyakuaile.clonespace.util.CloneCustomization
import com.aiyakuaile.clonespace.util.MemoryManager
import com.aiyakuaile.clonespace.util.getString
import com.aiyakuaile.clonespace.util.independent.IndependentStore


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
                                    "Filtering out CloneSpace app: ${installedApplication.packageName}"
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
        val cloneSpaceCore = CloneSpaceCore.get()
        val newInstalledList =
                snapshot.map {
                    InstalledAppBean(
                            it.name,
                            it.icon,
                            it.packageName,
                            it.sourceDir,
                            cloneSpaceCore.isInstalled(it.packageName, userID)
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

            val appInfoList = mutableListOf<AppInfo>()

            
            val sortedApplicationList =
                    if (!sortList.isNullOrEmpty()) {
                        try {
                            applicationList.sortedWith(AppsSortComparator(sortList))
                        } catch (e: Exception) {
                            Log.e(TAG, "getVmInstallList: Error sorting applications: ${e.message}")
                            applicationList 
                        }
                    } else {
                        applicationList
                    }

            
            sortedApplicationList.forEachIndexed { index, applicationInfo ->
                try {
                    
                    if (index > 0 && index % 25 == 0) {
                        if (MemoryManager.isMemoryCritical()) {
                            Log.w(TAG, "Memory critical during processing, forcing GC")
                            MemoryManager.forceGarbageCollectionIfNeeded()
                        }
                    }

                    
                    if (applicationInfo == null) {
                        Log.w(
                                TAG,
                                "getVmInstallList: Skipping null applicationInfo at index $index"
                        )
                        return@forEachIndexed
                    }

                    
                    // GMS environment packages live behind the single
                    // "GMS services" group tile at the end of the grid;
                    // listing ~16 Google packages here buried the add
                    // entry and every real clone.
                    if (com.aiyakuaile.clonespace.engine.core.GmsCore
                            .isGoogleAppOrService(applicationInfo.packageName)) {
                        return@forEachIndexed
                    }

                    if (applicationInfo.packageName.isNullOrBlank()) {
                        Log.w(
                                TAG,
                                "getVmInstallList: Skipping app with null/blank package name at index $index"
                        )
                        return@forEachIndexed
                    }

                    val resolvedIcon = CloneCustomization.resolveIcon(
                            App.getContext(),
                            userId,
                            applicationInfo.packageName,
                            safeLoadAppIcon(applicationInfo)
                    )
                    val info =
                            AppInfo(
                                    // Desktop display name first (same name as
                                    // shortcut + recents card), original label
                                    // only when no desktop name was set.
                                    CloneDisplayName.get(
                                            App.getContext(), userId,
                                            applicationInfo.packageName
                                    ) ?: safeLoadAppLabel(applicationInfo),
                                    resolvedIcon,
                                    applicationInfo.packageName,
                                    applicationInfo.sourceDir ?: "",
                                    false
                            )

                    appInfoList.add(info)

                    
                    if (index > 0 && index % 50 == 0) {
                        Log.d(
                                TAG,
                                "getVmInstallList: Processed $index/${sortedApplicationList.size} apps - ${MemoryManager.getMemoryInfo()}"
                        )
                    }
                } catch (e: Exception) {
                    Log.e(
                            TAG,
                            "getVmInstallList: Error processing app at index $index (${applicationInfo?.packageName}): ${e.message}"
                    )
                    
                }
            }

            Log.d(
                    TAG,
                    "getVmInstallList: processed ${appInfoList.size} apps - ${MemoryManager.getMemoryInfo()}"
            )

            
            
            if (appInfoList.isEmpty()) {
                Log.d(
                        TAG,
                        "getVmInstallList: No virtual apps found for userId=$userId, showing empty list (correct for new users)"
                )
            } else {
                Log.d(
                        TAG,
                        "getVmInstallList: Showing ${appInfoList.size} virtual apps for userId=$userId"
                )
            }

            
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

    fun installApk(
            source: String, userId: Int, resultLiveData: MutableLiveData<String>,
            cloneName: String? = null
    ) {
        try {
            
            if (source.contains("clonespace") ||
                            source.contains("aiyakuaile") ||
                            source.contains("vspace") ||
                            source.contains("virtual")
            ) {
                
                try {
                    val cloneSpaceCore = CloneSpaceCore.get()
                    val hostPackageName = CloneSpaceCore.getHostPkg()

                    
                    if (!URLUtil.isValidUrl(source)) {
                        val file = File(source)
                        if (file.exists()) {
                            val packageInfo =
                                    CloneSpaceCore.getPackageManager()
                                            .getPackageArchiveInfo(source, 0)
                            if (packageInfo != null && packageInfo.packageName == hostPackageName) {
                                resultLiveData.postValue(
                                        "Cannot install CloneSpace app from within CloneSpace. This would create infinite recursion and is not allowed for security reasons."
                                )
                                return
                            }
                        }
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Could not verify if this is CloneSpace app: ${e.message}")
                }
            }

            val cloneSpaceCore = CloneSpaceCore.get()
            val installResult =
                    if (URLUtil.isValidUrl(source)) {
                        val uri = Uri.parse(source)
                        cloneSpaceCore.installPackageAsUser(uri, userId)
                    } else {
                        cloneSpaceCore.installPackageAsUser(source, userId)
                    }

            if (installResult.success) {
                // Persist the name chosen at creation: home card, desktop
                // shortcut and recents card all read it from here.
                if (!cloneName.isNullOrBlank()) {
                    CloneDisplayName.set(
                        App.getContext(), userId,
                        installResult.packageName, cloneName
                    )
                }
                updateAppSortList(userId, installResult.packageName, true)
                resultLiveData.postValue(getString(R.string.install_success))
            } else {
                resultLiveData.postValue(getString(R.string.install_fail, installResult.msg))
            }
            scanUser()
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
        val cloneSpaceCore = CloneSpaceCore.get()
        sources.forEachIndexed { index, source ->
            try {
                progressLiveData.postValue(
                        App.getContext().getString(
                                R.string.batch_installing_progress,
                                index + 1,
                                sources.size
                        )
                )
                val installResult =
                        if (URLUtil.isValidUrl(source)) {
                            cloneSpaceCore.installPackageAsUser(Uri.parse(source), userId)
                        } else {
                            cloneSpaceCore.installPackageAsUser(source, userId)
                        }
                if (installResult.success) {
                    updateAppSortList(userId, installResult.packageName, true)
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

    fun unInstall(packageName: String, userID: Int, resultLiveData: MutableLiveData<String>) {
        try {
            CloneSpaceCore.get().uninstallPackageAsUser(packageName, userID)
            CloneDisplayName.clear(App.getContext(), userID, packageName)
            CloneCustomization.clear(App.getContext(), userID, packageName)
            updateAppSortList(userID, packageName, false)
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

            if (userList.isEmpty()) {
                return
            }

            val id = userList.last().id

            // A space holding only independent installs has no virtual
            // clones but is not empty: deleting it would orphan those
            // cards (their shells keep running with no home entry).
            val hasIndependent = try {
                IndependentStore.listInstances(App.getContext(), id).isNotEmpty()
            } catch (e: Exception) {
                false
            }
            if (!hasIndependent &&
                cloneSpaceCore.getInstalledApplications(0, id).isEmpty()
            ) {
                cloneSpaceCore.deleteUser(id)
                CloneDisplayName.clearSpace(App.getContext(), id)
                CloneCustomization.clearSpace(App.getContext(), id)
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

    
    private fun updateAppSortList(userID: Int, pkg: String, isAdd: Boolean) {
        try {
            val savedSortList = AppManager.mRemarkSharedPreferences.getString("AppList$userID", "")

            val sortList = linkedSetOf<String>()
            if (savedSortList != null) {
                sortList.addAll(savedSortList.split(","))
            }

            if (isAdd) {
                sortList.add(pkg)
            } else {
                sortList.remove(pkg)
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
                putString("AppList$userID", dataList.joinToString(",") { it.packageName })
                apply()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error updating APK order: ${e.message}")
        }
    }
}
