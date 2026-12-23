package com.aiyakuaile.clonespace.view.setting

import android.content.Context
import android.content.Intent
import android.os.Bundle
import com.aiyakuaile.clonespace.R
import com.aiyakuaile.clonespace.databinding.ActivitySettingBinding
import com.aiyakuaile.clonespace.util.inflate
import com.aiyakuaile.clonespace.view.base.BaseActivity

class SettingActivity : BaseActivity() {

    private val viewBinding: ActivitySettingBinding by inflate()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(viewBinding.root)
        initToolbar(viewBinding.toolbarLayout.toolbar, R.string.setting, true)
        // Toolbar back pops the developer-options sub-page first.
        viewBinding.toolbarLayout.toolbar.setNavigationOnClickListener {
            if (supportFragmentManager.backStackEntryCount > 0) {
                supportFragmentManager.popBackStack()
            } else {
                finish()
            }
        }
        supportFragmentManager.addOnBackStackChangedListener {
            updateTitle()
        }
        // Rotation restores the back stack without firing the
        // listener, so sync the title with the restored state.
        updateTitle()
        if (savedInstanceState == null) {
            supportFragmentManager.beginTransaction()
                    .replace(R.id.fragment, newFragment(developer = false))
                    .commit()
        }
    }

    private fun newFragment(developer: Boolean): SettingFragment =
        SettingFragment().apply {
            arguments = Bundle().apply {
                putInt(EXTRA_USER_ID, intent.getIntExtra(EXTRA_USER_ID, 0))
                putBoolean(SettingFragment.ARG_DEVELOPER, developer)
            }
        }

    private fun updateTitle() {
        setNavTitle(
            viewBinding.toolbarLayout.toolbar,
            if (supportFragmentManager.backStackEntryCount > 0) {
                R.string.nav_developer
            } else {
                R.string.setting
            }
        )
    }

    fun openDeveloperOptions() {
        // Flush a pending commit first so a double tap cannot stack
        // two developer pages before the back stack grows.
        supportFragmentManager.executePendingTransactions()
        if (supportFragmentManager.backStackEntryCount > 0) return
        supportFragmentManager.beginTransaction()
                .replace(R.id.fragment, newFragment(developer = true))
                .addToBackStack(null)
                .commit()
    }

    companion object{
        const val EXTRA_USER_ID = "userID"

        fun start(context: Context, userId: Int = 0){
            val intent = Intent(context,SettingActivity::class.java)
            intent.putExtra(EXTRA_USER_ID, userId)
            context.startActivity(intent)
        }
    }

}
