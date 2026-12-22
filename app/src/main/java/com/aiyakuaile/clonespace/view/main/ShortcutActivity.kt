package com.aiyakuaile.clonespace.view.main

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import com.aiyakuaile.clonespace.engine.CloneSpaceCore
import com.aiyakuaile.clonespace.util.AppLockManager
import com.aiyakuaile.clonespace.view.lock.LockActivity


class ShortcutActivity:AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val pkg = intent.getStringExtra("pkg")
        val userID = intent.getIntExtra("userId",0)

        if (AppLockManager.shouldLock(this)) {
            startActivity(
                LockActivity.unlockIntent(this)
                    .putExtra(LockActivity.EXTRA_SHORTCUT_PKG, pkg)
                    .putExtra(LockActivity.EXTRA_SHORTCUT_USER_ID, userID)
            )
            finish()
            overridePendingTransition(0, 0)
            return
        }

        lifecycleScope.launch {
            CloneSpaceCore.get().launchApk(pkg,userID)
            finish()
            overridePendingTransition(0, 0)
        }
    }
}