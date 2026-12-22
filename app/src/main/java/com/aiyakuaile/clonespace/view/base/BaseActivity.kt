package com.aiyakuaile.clonespace.view.base

import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import com.aiyakuaile.clonespace.R


open class BaseActivity : AppCompatActivity() {

    protected fun initToolbar(toolbar: Toolbar,title:Int, showBack: Boolean = false, onBack: (() -> Unit)? = null) {
        setSupportActionBar(toolbar)
        setNavTitle(toolbar, title)
        if (showBack) {
            supportActionBar?.let {
                it.setDisplayHomeAsUpEnabled(true)
                toolbar.setNavigationOnClickListener {
                    if (onBack != null) {
                        onBack()
                    }
                    finish()
                }
            }
        }
    }

    protected fun initToolbar(toolbar: Toolbar, title: String, showBack: Boolean = false) {
        setSupportActionBar(toolbar)
        setNavTitle(toolbar, title)
        if (showBack) {
            supportActionBar?.setDisplayHomeAsUpEnabled(true)
            toolbar.setNavigationOnClickListener { finish() }
        }
    }

    /** Nav title is a centered TextView inside the toolbar (no logo,
     *  short name); the toolbar's own left-aligned title stays empty. */
    protected fun setNavTitle(toolbar: Toolbar, titleRes: Int) {
        setNavTitle(toolbar, getString(titleRes))
    }

    protected fun setNavTitle(toolbar: Toolbar, title: String) {
        toolbar.title = null
        toolbar.subtitle = null
        supportActionBar?.title = null
        supportActionBar?.subtitle = null
        toolbar.findViewById<TextView>(R.id.toolbarTitle)?.text = title
    }

    protected fun currentUserID():Int{
        return intent.getIntExtra("userID", 0)
    }
}
