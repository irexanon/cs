package com.aiyakuaile.clonespace.view.apps

import androidx.lifecycle.MutableLiveData
import com.aiyakuaile.clonespace.bean.AppInfo
import com.aiyakuaile.clonespace.data.AppsRepository
import com.aiyakuaile.clonespace.view.base.BaseViewModel
import android.util.Log


class AppsViewModel(private val repo: AppsRepository) : BaseViewModel() {

    val appsLiveData = MutableLiveData<List<AppInfo>>()

    val resultLiveData = MutableLiveData<String>()

    val installProgressLiveData = MutableLiveData<String>()

    val launchLiveData = MutableLiveData<Boolean>()

    
    val updateSortLiveData = MutableLiveData<Boolean>()

    // Cold start fires the list load three times at once (initData,
    // onStart, service-available callback). Coalesce to one in-flight
    // load: parallel loads race on the same PackageManager-cached
    // icon drawables and post competing lists, which could leave
    // blank icons bound from a half-raced load.
    @Volatile
    private var loadJob: kotlinx.coroutines.Job? = null

    // A refresh requested while a load is in flight (e.g. right after
    // an install finishes) must not be dropped: remember it and run
    // one trailing load when the current one completes.
    @Volatile
    private var pendingReloadUserId: Int? = null

    fun getInstalledApps(userId: Int) {
        if (loadJob?.isActive == true) {
            pendingReloadUserId = userId
            return
        }
        loadJob = launchOnUI {
            repo.getVmInstallList(userId, appsLiveData)
        }
        loadJob?.invokeOnCompletion {
            val pending = pendingReloadUserId
            pendingReloadUserId = null
            if (pending != null) {
                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    getInstalledApps(pending)
                }
            }
        }
    }

    fun getInstalledAppsWithRetry(userId: Int, maxRetries: Int = 3) {
        var retryCount = 0

        fun attemptLoad() {
            if (loadJob?.isActive == true) {
                // Another load is running; re-check shortly instead
                // of dropping the retry (bounded so timers cannot
                // stack up forever).
                if (retryCount < maxRetries) {
                    retryCount++
                    android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                        attemptLoad()
                    }, 1000)
                }
                return
            }
            loadJob = launchOnUI {
                repo.getVmInstallList(userId, appsLiveData)

                val currentApps = appsLiveData.value
                if ((currentApps == null || currentApps.isEmpty()) && retryCount < maxRetries) {
                    retryCount++
                    Log.d("AppsViewModel", "No apps loaded, retrying... (${retryCount}/${maxRetries})")

                    android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                        attemptLoad()
                    }, 1000)
                }
            }
        }

        attemptLoad()
    }

    fun install(source: String, userID: Int, cloneName: String? = null) {
        launchOnUI {
            repo.installApk(source, userID, resultLiveData, cloneName)
        }
    }

    fun installBatch(sources: List<String>, userID: Int) {
        launchOnUI {
            repo.installBatch(sources, userID, installProgressLiveData, resultLiveData)
        }
    }

    fun unInstall(packageName: String, userID: Int) {
        launchOnUI {
            repo.unInstall(packageName, userID, resultLiveData)
        }
    }

    fun clearApkData(packageName: String,userID: Int){
        launchOnUI {
            repo.clearApkData(packageName,userID,resultLiveData)
        }
    }

    fun launchApk(packageName: String, userID: Int) {
        launchOnUI {
            repo.launchApk(packageName, userID, launchLiveData)
        }
    }

    fun updateApkOrder(userID: Int,dataList:List<AppInfo>){
        launchOnUI {
            repo.updateApkOrder(userID,dataList)
        }
    }
}