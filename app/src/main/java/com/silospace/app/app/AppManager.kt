package com.silospace.app.app

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import com.silospace.app.view.main.CloneSpaceLoader


object AppManager {
    private const val TAG = "AppManager"

    @JvmStatic
    val mCloneSpaceLoader by lazy {
        try {
            CloneSpaceLoader()
        } catch (e: Exception) {
            Log.e(TAG, "Error creating CloneSpaceLoader: ${e.message}")

            CloneSpaceLoader() 
        }
    }

    @JvmStatic
    val mCloneSpaceCore by lazy {
        try {
            mCloneSpaceLoader.getCloneSpaceCore()
        } catch (e: Exception) {
            Log.e(TAG, "Error getting CloneSpaceCore: ${e.message}")
            throw e 
        }
    }

    @JvmStatic
    val mRemarkSharedPreferences: SharedPreferences by lazy {
        try {
            App.getContext().getSharedPreferences("UserRemark", Context.MODE_PRIVATE)
        } catch (e: Exception) {
            Log.e(TAG, "Error creating SharedPreferences: ${e.message}")
            throw e 
        }
    }

    fun doAttachBaseContext(context: Context) {
        try {
            mCloneSpaceLoader.attachBaseContext(context)
            mCloneSpaceLoader.addLifecycleCallback()
        } catch (e: Exception) {
            Log.e(TAG, "Error in doAttachBaseContext: ${e.message}")
            
        }
    }

    fun doOnCreate(context: Context) {
        try {
            mCloneSpaceLoader.doOnCreate(context)
            initThirdService(context)
        } catch (e: Exception) {
            Log.e(TAG, "Error in doOnCreate: ${e.message}")
            
        }
    }

    private fun initThirdService(context: Context) {
        try {
            
            
        } catch (e: Exception) {
            Log.e(TAG, "Error in initThirdService: ${e.message}")
        }
    }
}
