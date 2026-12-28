package com.onebitmonochrome.blacksbbox.view.main

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updateLayoutParams
import androidx.core.view.updatePadding
import com.afollestad.materialdialogs.MaterialDialog
import com.onebitmonochrome.blacksbbox.R
import com.onebitmonochrome.blacksbbox.app.App
import com.onebitmonochrome.blacksbbox.databinding.ActivityMainBinding
import com.onebitmonochrome.blacksbbox.util.ExpressiveMotion
import com.onebitmonochrome.blacksbbox.util.Resolution
import com.onebitmonochrome.blacksbbox.util.UpdateChecker
import com.onebitmonochrome.blacksbbox.util.inflate
import com.onebitmonochrome.blacksbbox.view.base.LoadingActivity
import com.onebitmonochrome.blacksbbox.view.home.HomeFragment
import com.onebitmonochrome.blacksbbox.view.list.ListActivity
import com.onebitmonochrome.blacksbbox.view.clone.CloneSetupActivity
import androidx.core.view.WindowInsetsControllerCompat
import com.onebitmonochrome.blacksbbox.view.setting.SettingActivity
import top.niunaijun.blackbox.BlackBoxCore

class MainActivity : LoadingActivity() {

    private val viewBinding: ActivityMainBinding by inflate()
    private lateinit var homeFragment: HomeFragment
    private var searchOpen = false

    private val searchBackCallback = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            closeSearch()
        }
    }

    companion object {
        private const val TAG = "MainActivity"
        private const val HOME_TAG = "home"

        fun start(context: Context) {
            context.startActivity(Intent(context, MainActivity::class.java))
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        try {
            super.onCreate(savedInstanceState)

            try {
                BlackBoxCore.get().onBeforeMainActivityOnCreate(this)
            } catch (e: Exception) {
                Log.e(TAG, "Error in onBeforeMainActivityOnCreate: ${e.message}")
            }

            setContentView(viewBinding.root)
            WindowInsetsControllerCompat(window, window.decorView).isAppearanceLightStatusBars = false
            applySystemBarInsets()
            initHeader()
            initHome()
            initFab()
            onBackPressedDispatcher.addCallback(this, searchBackCallback)

            if (savedInstanceState == null) {
                UpdateChecker.checkQuietly(this)
            }

            try {
                BlackBoxCore.get().onAfterMainActivityOnCreate(this)
            } catch (e: Exception) {
                Log.e(TAG, "Error in onAfterMainActivityOnCreate: ${e.message}")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Critical error in MainActivity onCreate: ${e.message}", e)
            showErrorDialog("Failed to initialize application: ${e.message}")
        }
    }

    private fun applySystemBarInsets() {
        val headerBaseTop = viewBinding.headerBar.paddingTop
        val fabBaseBottom = (viewBinding.fab.layoutParams as ViewGroup.MarginLayoutParams).bottomMargin
        ViewCompat.setOnApplyWindowInsetsListener(viewBinding.mainRoot) { _, insets ->
            val status = insets.getInsets(WindowInsetsCompat.Type.statusBars())
            val nav = insets.getInsets(WindowInsetsCompat.Type.navigationBars())
            viewBinding.headerBar.updatePadding(top = headerBaseTop + status.top)
            viewBinding.headerBar.updateLayoutParams<ViewGroup.LayoutParams> {
                height = (60 * resources.displayMetrics.density).toInt() + status.top
            }
            viewBinding.fab.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                bottomMargin = fabBaseBottom + nav.bottom
            }
            insets
        }
        ViewCompat.requestApplyInsets(viewBinding.mainRoot)
    }

    private fun initHeader() {
        viewBinding.btnSearch.setOnClickListener {
            if (searchOpen) closeSearch() else openSearch()
        }
        viewBinding.btnSettings.setOnClickListener {
            SettingActivity.start(this)
        }
        viewBinding.headerSearchInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                if (::homeFragment.isInitialized) {
                    homeFragment.setSearchQuery(s?.toString().orEmpty())
                }
            }
        })
    }

    private fun openSearch() {
        searchOpen = true
        searchBackCallback.isEnabled = true
        viewBinding.headerTitle.visibility = View.GONE
        viewBinding.headerSearchInput.visibility = View.VISIBLE
        viewBinding.headerSearchInput.requestFocus()
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.showSoftInput(viewBinding.headerSearchInput, InputMethodManager.SHOW_IMPLICIT)
    }

    private fun closeSearch() {
        searchOpen = false
        searchBackCallback.isEnabled = false
        viewBinding.headerSearchInput.setText("")
        viewBinding.headerSearchInput.clearFocus()
        viewBinding.headerSearchInput.visibility = View.GONE
        viewBinding.headerTitle.visibility = View.VISIBLE
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.hideSoftInputFromWindow(viewBinding.headerSearchInput.windowToken, 0)
        if (::homeFragment.isInitialized) {
            homeFragment.setSearchQuery("")
        }
    }

    private fun initHome() {
        val existing = supportFragmentManager.findFragmentByTag(HOME_TAG) as? HomeFragment
        if (existing != null) {
            homeFragment = existing
            return
        }
        homeFragment = HomeFragment()
        supportFragmentManager.beginTransaction()
            .replace(R.id.home_container, homeFragment, HOME_TAG)
            .commitNow()
    }

    private fun initFab() {
        viewBinding.fab.setOnClickListener { fab ->
            ExpressiveMotion.springPop(fab, downScale = 0.90f) {
                openAppPicker()
            }
        }
    }

    fun openAppPicker() {
        try {
            val intent = Intent(this, ListActivity::class.java)
            intent.putExtra("userID", -1)
            apkPathResult.launch(intent)
        } catch (e: Exception) {
            Log.e(TAG, "Error launching ListActivity: ${e.message}")
        }
    }

    fun showFloatButton(show: Boolean) {
        try {
            val tranY: Float = Resolution.convertDpToPixel(140F, App.getContext())
            ExpressiveMotion.springSlideY(viewBinding.fab, if (show) 0f else tranY, if (show) 1f else 0f)
        } catch (e: Exception) {
            Log.e(TAG, "Error in showFloatButton: ${e.message}")
        }
    }

    private val apkPathResult =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            try {
                if (it.resultCode == RESULT_OK) {
                    val batch = it.data?.getStringArrayListExtra(ListActivity.EXTRA_SOURCES)
                    if (!batch.isNullOrEmpty()) {
                        homeFragment.installBatch(batch)
                    } else {
                        val data = it.data
                        val source = data?.getStringExtra("source")
                        if (!source.isNullOrEmpty()) {
                            val customName = data.getStringExtra(CloneSetupActivity.EXTRA_CUSTOM_NAME)
                            val customIcon = data.getStringExtra(CloneSetupActivity.EXTRA_CUSTOM_ICON_URI)
                            val presetIdx = data.getIntExtra(CloneSetupActivity.EXTRA_DEVICE_PRESET_INDEX, -1)
                            val openLoc = data.getBooleanExtra(CloneSetupActivity.EXTRA_OPEN_LOCATION_AFTER, false)
                            if (customName != null || customIcon != null || presetIdx >= 0 || openLoc) {
                                homeFragment.installWithOptions(source, customName, customIcon, presetIdx, openLoc)
                            } else {
                                homeFragment.install(source)
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error handling APK path result: ${e.message}")
            }
        }

    private fun showErrorDialog(message: String) {
        try {
            MaterialDialog(this).show {
                title(text = "Error")
                message(text = message)
                positiveButton(text = "OK") { finish() }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error showing error dialog: ${e.message}")
            finish()
        }
    }
}
