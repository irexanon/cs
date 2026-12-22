package com.aiyakuaile.clonespace.view.main

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.ViewModelProvider
import com.aiyakuaile.clonespace.engine.CloneSpaceCore
import com.aiyakuaile.clonespace.util.AppLockManager
import com.aiyakuaile.clonespace.util.InjectionUtil
import com.aiyakuaile.clonespace.view.lock.LockActivity
import com.aiyakuaile.clonespace.view.list.ListViewModel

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