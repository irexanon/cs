package com.silospace.app.view.main

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import com.silospace.engine.CloneSpaceCore
import com.silospace.app.util.AppLockManager
import com.silospace.app.view.lock.LockActivity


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