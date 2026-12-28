package com.silospace.app.view.main

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.ViewModelProvider
import com.silospace.engine.CloneSpaceCore
import com.silospace.app.util.AppLockManager
import com.silospace.app.util.InjectionUtil
import com.silospace.app.view.lock.LockActivity
import com.silospace.app.view.list.ListViewModel

class WelcomeActivity : AppCompatActivity() {

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        jump()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        previewInstalledAppList()
        jump()
    }

    private fun jump() {
        if (AppLockManager.shouldLock(this)) {
            startActivity(
                LockActivity.unlockIntent(this)
                    .putExtra(LockActivity.EXTRA_NEXT_MAIN, true)
            )
        } else {
            MainActivity.start(this)
        }
        finish()
        overridePendingTransition(0, 0)
    }

    private fun previewInstalledAppList(){
        val viewModel = ViewModelProvider(this,InjectionUtil.getListFactory()).get(ListViewModel::class.java)
        viewModel.previewInstalledList()
    }
}