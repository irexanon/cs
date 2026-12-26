package com.onebitmonochrome.blacksbbox.data

import android.content.pm.ApplicationInfo
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.util.Log
import androidx.lifecycle.MutableLiveData
import com.onebitmonochrome.blacksbbox.app.App
import com.onebitmonochrome.blacksbbox.bean.FakeLocationBean
import top.niunaijun.blackbox.BlackBoxCore
import top.niunaijun.blackbox.entity.location.BLocation
import top.niunaijun.blackbox.fake.frameworks.BLocationManager

class FakeLocationRepository {
    val TAG: String = "FakeLocationRepository"

    fun setPattern(userId: Int, pkg: String, pattern: Int) {
        BLocationManager.get().setPattern(userId, pkg, pattern)
    }

    private fun getPattern(userId: Int, pkg: String): Int {
        return BLocationManager.get().getPattern(userId, pkg)
    }

    private fun getLocation(userId: Int, pkg: String): BLocation? {
        return BLocationManager.get().getLocation(userId, pkg)
    }

    fun setLocation(userId: Int, pkg: String, location: BLocation) {
        BLocationManager.get().setLocation(userId, pkg, location)
    }

    fun getInstalledAppList(
        userID: Int,
        appsFakeLiveData: MutableLiveData<List<FakeLocationBean>>
    ) {
        val installedList = mutableListOf<FakeLocationBean>()
        val core = BlackBoxCore.get()
        val pm = BlackBoxCore.getPackageManager()

        if (userID < 0) {
            // Load ALL clones across all spaces in CloneStore
            val allClones = CloneStore.groups().flatMap { g ->
                CloneStore.groupClones(g.id).map { it to g.name }
            }
            for ((clone, groupName) in allClones) {
                val appInfo: ApplicationInfo = core.getInstalledApplications(0, clone.userId)
                    ?.firstOrNull { it.packageName == clone.packageName } ?: continue
                val baseLabel = clone.label ?: runCatching { appInfo.loadLabel(pm).toString() }.getOrDefault(clone.packageName)
                val displayName = if (CloneStore.groups().size > 1) "$baseLabel · $groupName" else baseLabel
                val icon = runCatching { appInfo.loadIcon(pm) }.getOrNull() ?: ColorDrawable(Color.LTGRAY)
                installedList.add(
                    FakeLocationBean(
                        clone.userId,
                        displayName,
                        icon,
                        clone.packageName,
                        getPattern(clone.userId, clone.packageName),
                        getLocation(clone.userId, clone.packageName)
                    )
                )
            }
        } else {
            val installedApplications: List<ApplicationInfo> =
                core.getInstalledApplications(0, userID) ?: emptyList()
            for (installedApplication in installedApplications) {
                val clone = CloneStore.clone(CloneStore.cloneKey(userID, installedApplication.packageName))
                val label = clone?.label ?: runCatching { installedApplication.loadLabel(pm).toString() }.getOrDefault(installedApplication.packageName)
                val icon = runCatching { installedApplication.loadIcon(pm) }.getOrNull() ?: ColorDrawable(Color.LTGRAY)
                installedList.add(
                    FakeLocationBean(
                        userID,
                        label,
                        icon,
                        installedApplication.packageName,
                        getPattern(userID, installedApplication.packageName),
                        getLocation(userID, installedApplication.packageName)
                    )
                )
            }
        }

        // Put clones with active fake GPS first for instant scanning
        installedList.sortByDescending { it.fakeLocationPattern != BLocationManager.CLOSE_MODE && it.fakeLocation != null }
        Log.d(TAG, "Loaded ${installedList.size} clones for fake location manager")
        appsFakeLiveData.postValue(installedList)
    }
}