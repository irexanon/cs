package com.onebitmonochrome.blacksbbox.view.main

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.onebitmonochrome.blacksbbox.data.CloneStore
import com.onebitmonochrome.blacksbbox.util.AppLockManager
import com.onebitmonochrome.blacksbbox.view.lock.LockActivity
import kotlinx.coroutines.launch
import top.niunaijun.blackbox.BlackBoxCore

class ShortcutActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val pkg = intent.getStringExtra("pkg")
        val userID = intent.getIntExtra("userId", 0)
        if (pkg.isNullOrBlank()) {
            finish()
            return
        }

        val cloneKey = CloneStore.cloneKey(userID, pkg)
        val needsLock = AppLockManager.shouldLock(this) || AppLockManager.isCloneLocked(this, cloneKey)
        if (needsLock) {
            startActivity(
                LockActivity.unlockIntent(this)
                    .putExtra(LockActivity.EXTRA_SHORTCUT_PKG, pkg)
                    .putExtra(LockActivity.EXTRA_SHORTCUT_USER_ID, userID)
            )
            finish()
            return
        }

        lifecycleScope.launch {
            BlackBoxCore.get().launchApk(pkg, userID)
            finish()
        }
    }
}