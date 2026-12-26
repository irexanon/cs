package com.onebitmonochrome.blacksbbox.view.base

import android.content.Context
import android.content.res.Configuration
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.onebitmonochrome.blacksbbox.util.LanguageManager

open class BaseActivity : AppCompatActivity() {

    private var language: String? = null

    override fun attachBaseContext(newBase: Context) {
        val mode = LanguageManager.current(newBase)
        language = mode
        super.attachBaseContext(LanguageManager.wrap(newBase, mode))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableExpressiveEdgeToEdge()
    }

    override fun onResume() {
        super.onResume()
        // Screens left in the back stack pick up a language changed elsewhere.
        if (language != LanguageManager.current(this)) recreate()
    }

    private fun enableExpressiveEdgeToEdge() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val isNight = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = !isNight
            isAppearanceLightNavigationBars = !isNight
        }
    }

    protected fun initToolbar(
        toolbar: Toolbar,
        title: Int,
        showBack: Boolean = false,
        onBack: (() -> Unit)? = null
    ) {
        setSupportActionBar(toolbar)
        toolbar.setTitle(title)
        applyToolbarStatusBarInsets(toolbar)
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

    private fun applyToolbarStatusBarInsets(toolbar: Toolbar) {
        val initialTop = toolbar.paddingTop
        val initialLeft = toolbar.paddingLeft
        val initialRight = toolbar.paddingRight
        val initialBottom = toolbar.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(toolbar) { view, insets ->
            val sysBars = insets.getInsets(WindowInsetsCompat.Type.statusBars())
            view.setPadding(initialLeft, initialTop + sysBars.top, initialRight, initialBottom)
            insets
        }
        ViewCompat.requestApplyInsets(toolbar)
    }

    protected fun currentUserID(): Int {
        return intent.getIntExtra("userID", 0)
    }
}