package com.silospace.app.view.main

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.viewpager2.widget.ViewPager2
import com.afollestad.materialdialogs.MaterialDialog
import com.afollestad.materialdialogs.input.input
import com.silospace.engine.CloneSpaceCore
import com.silospace.app.R
import com.silospace.app.app.AppManager
import com.silospace.app.databinding.ActivityMainBinding
import com.silospace.app.util.CloneNaming
import com.silospace.app.util.ShortcutUtil
import com.silospace.app.util.UpdateChecker
import com.silospace.app.util.independent.IndependentInstaller
import com.silospace.app.util.independent.IndependentStore
import com.silospace.app.util.inflate
import com.silospace.app.util.toast
import com.silospace.app.view.apps.AppsFragment
import com.silospace.app.view.base.LoadingActivity
import com.silospace.app.view.list.ListActivity
import com.silospace.app.view.setting.SettingActivity
import com.silospace.app.view.switcher.FloatingSwitcherManager

class MainActivity : LoadingActivity() {

    private val viewBinding: ActivityMainBinding by inflate()

    private lateinit var mViewPagerAdapter: ViewPagerAdapter

    private val fragmentList = mutableListOf<AppsFragment>()

    private var currentUser = 0

    /** Real existing space user ids (trailing empty page is not in here). */
    private var existingUserIds: Set<Int> = emptySet()

    /** Clone count per space user id, refreshed asynchronously. */
    private val cloneCounts = mutableMapOf<Int, Int>()

    private var countRefreshGeneration = 0

    private var currentSearchQuery: String = ""

    private var searchBackCallback: OnBackPressedCallback? = null

    companion object {
        private const val TAG = "MainActivity"
        private const val STORAGE_PERMISSION_REQUEST_CODE = 1001

        fun start(context: Context) {
            val intent = Intent(context, MainActivity::class.java)
            context.startActivity(intent)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        try {
            super.onCreate(savedInstanceState)

            try {
                CloneSpaceCore.get().onBeforeMainActivityOnCreate(this)
            } catch (e: Exception) {
                Log.e(TAG, "Error in onBeforeMainActivityOnCreate: ${e.message}")
            }

            setContentView(viewBinding.root)
            initHeader()
            initSearch()
            initViewPager()

            
            checkStoragePermission()
            UpdateChecker.check(this, manual = false)
            // Pinned desktop shortcuts keep their creation-time icon;
            // refresh them to original icon + badge / current name.
            Thread {
                ShortcutUtil.refreshPinnedShortcuts(applicationContext)
            }.start()

            

            try {
                CloneSpaceCore.get().onAfterMainActivityOnCreate(this)
            } catch (e: Exception) {
                Log.e(TAG, "Error in onAfterMainActivityOnCreate: ${e.message}")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Critical error in onCreate: ${e.message}")
            
            showErrorDialog("Failed to initialize app: ${e.message}")
        }
    }

    private fun checkStoragePermission() {
        try {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                
                if (!android.os.Environment.isExternalStorageManager()) {
                    Log.w(TAG, "MANAGE_EXTERNAL_STORAGE permission not granted")
                    showStoragePermissionDialog()
                }
            } else {
                
                if (androidx.core.content.ContextCompat.checkSelfPermission(
                                this,
                                android.Manifest.permission.WRITE_EXTERNAL_STORAGE
                        ) != android.content.pm.PackageManager.PERMISSION_GRANTED ||
                                androidx.core.content.ContextCompat.checkSelfPermission(
                                        this,
                                        android.Manifest.permission.READ_EXTERNAL_STORAGE
                                ) != android.content.pm.PackageManager.PERMISSION_GRANTED
                ) {
                    Log.w(
                            TAG,
                            "Storage permissions not granted on Android ${android.os.Build.VERSION.SDK_INT}"
                    )
                    requestLegacyStoragePermission()
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error checking storage permission: ${e.message}")
        }
    }

    private fun requestLegacyStoragePermission() {
        try {
            androidx.core.app.ActivityCompat.requestPermissions(
                    this,
                    arrayOf(
                            android.Manifest.permission.READ_EXTERNAL_STORAGE,
                            android.Manifest.permission.WRITE_EXTERNAL_STORAGE
                    ),
                    STORAGE_PERMISSION_REQUEST_CODE
            )
        } catch (e: Exception) {
            Log.e(TAG, "Error requesting storage permission: ${e.message}")
        }
    }

    override fun onRequestPermissionsResult(
            requestCode: Int,
            permissions: Array<out String>,
            grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == STORAGE_PERMISSION_REQUEST_CODE) {
            if (grantResults.isNotEmpty() &&
                            grantResults.all {
                                it == android.content.pm.PackageManager.PERMISSION_GRANTED
                            }
            ) {
                Log.d(TAG, "Storage permissions granted")
            } else {
                Log.w(TAG, "Storage permissions denied")
            }
        }
    }

    private fun showStoragePermissionDialog() {
        try {
            MaterialDialog(this).show {
                title(res = R.string.storage_permission_title)
                message(res = R.string.storage_permission_message)
                positiveButton(res = R.string.grant_permission) { openAllFilesAccessSettings() }
                negativeButton(res = R.string.later) { Log.w(TAG, "User postponed storage permission") }
                cancelable(false)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error showing storage permission dialog: ${e.message}")
        }
    }

    private fun openAllFilesAccessSettings() {
        try {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                val intent =
                        Intent(
                                android.provider.Settings
                                        .ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION
                        )
                intent.data = Uri.parse("package:$packageName")
                storagePermissionResult.launch(intent)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error opening storage settings: ${e.message}")
            
            try {
                val intent =
                        Intent(android.provider.Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
                storagePermissionResult.launch(intent)
            } catch (e2: Exception) {
                Log.e(TAG, "Error opening fallback storage settings: ${e2.message}")
            }
        }
    }

    private val storagePermissionResult =
            registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
                try {
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                        if (android.os.Environment.isExternalStorageManager()) {
                            Log.d(TAG, "Storage permission granted!")
                        } else {
                            Log.w(TAG, "Storage permission still not granted")
                        }
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Error handling storage permission result: ${e.message}")
                }
            }

    
    private fun showErrorDialog(message: String) {
        try {
            MaterialDialog(this).show {
                title(res = R.string.error)
                message(text = message)
                positiveButton(res = R.string.ok) { finish() }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error showing error dialog: ${e.message}")
            finish()
        }
    }

    private fun initHeader() {
        try {
            viewBinding.btnSettings.setOnClickListener { SettingActivity.start(this, currentUser) }
            viewBinding.btnAddClone.setOnClickListener { openAddApp(currentUser) }
            // + at the right end of the space tab row: jump to the trailing
            // new-space page (created on first clone add).
            viewBinding.btnAddSpace.setOnClickListener {
                if (fragmentList.isNotEmpty()) {
                    viewBinding.viewPager.setCurrentItem(fragmentList.lastIndex, true)
                }
            }
            // Space remark editing: banner subtitle tap, or long-press a
            // space tab (banner collapses away when scrolling).
            viewBinding.headerSubtitle.setOnClickListener { showRemarkDialog(currentUser) }
            updateHeaderCounts()
        } catch (e: Exception) {
            Log.e(TAG, "Error in initHeader: ${e.message}")
        }
    }

    private fun initSearch() {
        val callback = object : OnBackPressedCallback(false) {
            override fun handleOnBackPressed() {
                hideSearchBar()
            }
        }
        searchBackCallback = callback
        onBackPressedDispatcher.addCallback(this, callback)

        viewBinding.btnSearch.setOnClickListener {
            if (viewBinding.searchBarCard.visibility == View.VISIBLE) {
                hideSearchBar()
            } else {
                showSearchBar()
            }
        }

        viewBinding.btnCloseSearch.setOnClickListener {
            val existing = viewBinding.inputSearch.text?.toString().orEmpty()
            if (existing.isNotEmpty()) {
                viewBinding.inputSearch.setText("")
            } else {
                hideSearchBar()
            }
        }

        viewBinding.inputSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                currentSearchQuery = s?.toString().orEmpty()
                fragmentList.forEach { it.setSearchQuery(currentSearchQuery) }
            }
        })
    }

    private fun showSearchBar() {
        viewBinding.searchBarCard.visibility = View.VISIBLE
        searchBackCallback?.isEnabled = true
        viewBinding.inputSearch.requestFocus()
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        viewBinding.inputSearch.post {
            imm?.showSoftInput(viewBinding.inputSearch, InputMethodManager.SHOW_IMPLICIT)
        }
    }

    private fun hideSearchBar() {
        searchBackCallback?.isEnabled = false
        viewBinding.inputSearch.setText("")
        currentSearchQuery = ""
        fragmentList.forEach { it.setSearchQuery("") }
        viewBinding.inputSearch.clearFocus()
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.hideSoftInputFromWindow(viewBinding.inputSearch.windowToken, 0)
        viewBinding.searchBarCard.visibility = View.GONE
    }

    private fun showRemarkDialog(userId: Int) {
        try {
            val saved = AppManager.mRemarkSharedPreferences
                .getString("Remark$userId", "")
            MaterialDialog(this).show {
                title(res = R.string.userRemark)
                input(
                    hintRes = R.string.userRemark,
                    prefill = saved ?: ""
                ) { _, input ->
                    try {
                        AppManager.mRemarkSharedPreferences.edit {
                            putString("Remark$userId", input.toString())
                        }
                        updateUserRemark(currentUser)
                        buildSpaceTabs()
                    } catch (e: Exception) {
                        Log.e(TAG, "Error saving user remark: ${e.message}")
                    }
                }
                positiveButton(res = R.string.done)
                negativeButton(res = R.string.cancel)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error showing remark dialog: ${e.message}")
        }
    }

    override fun onResume() {
        super.onResume()
        // Reconcile spaces/cards with reality (e.g. a shell whose
        // install finished after the user cancelled waiting, or was
        // uninstalled outside the host) and rebind to an independent
        // install still in flight across a rotation, so its progress
        // dialog and result land on this live instance.
        scanUser()
        IndependentInstaller.attach(
            onProgress = { percent, stage ->
                if (!isFinishing && !isDestroyed) {
                    showShellProgress(percent, stage)
                }
            },
            onResult = { ok, msg -> handleIndependentResult(ok, msg, null) }
        )
        refreshCloneCounts()
        FloatingSwitcherManager.syncService(this)
    }

    /** Called by AppsFragment when its clone list loads. */
    fun onSpaceCloneCount(userId: Int, count: Int) {
        if (cloneCounts[userId] == count) return
        cloneCounts[userId] = count
        updateHeaderCounts()
        buildSpaceTabs()
    }

    private fun refreshCloneCounts() {
        val generation = ++countRefreshGeneration
        Thread {
            try {
                val users = CloneSpaceCore.get().users
                val counts = mutableMapOf<Int, Int>()
                users.forEach { user ->
                    counts[user.id] = try {
                        (CloneSpaceCore.get()
                            .getInstalledApplications(0, user.id)?.size ?: 0) +
                            IndependentStore.listInstances(this, user.id).size
                    } catch (e: Exception) {
                        0
                    }
                }
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    if (generation != countRefreshGeneration) return@runOnUiThread
                    existingUserIds = counts.keys.toSet()
                    cloneCounts.clear()
                    cloneCounts.putAll(counts)
                    buildSpaceTabs()
                    updateHeaderCounts()
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error refreshing clone counts: ${e.message}")
            }
        }.start()
    }

    private fun updateHeaderCounts() {
        try {
            viewBinding.headerCount.text =
                getString(R.string.created_clones, cloneCounts.values.sum())
            viewBinding.cloneCountText.text =
                getString(R.string.total_clones, cloneCounts[currentUser] ?: 0)
        } catch (e: Exception) {
            Log.e(TAG, "Error updating header counts: ${e.message}")
        }
    }

    private fun initViewPager() {
        try {
            val userList = CloneSpaceCore.get().users
            existingUserIds = userList.map { it.id }.toSet()
            userList.forEach { fragmentList.add(AppsFragment.newInstance(it.id)) }

            currentUser = userList.firstOrNull()?.id ?: 0
            // Trailing empty page: next user id, created on first clone add.
            val nextUserId = (userList.maxOfOrNull { it.id } ?: -1) + 1
            fragmentList.add(AppsFragment.newInstance(nextUserId))

            mViewPagerAdapter = ViewPagerAdapter(this)
            mViewPagerAdapter.replaceData(fragmentList)
            viewBinding.viewPager.adapter = mViewPagerAdapter
            buildSpaceTabs()
            updateUserRemark(currentUser)
            viewBinding.viewPager.registerOnPageChangeCallback(
                    object : ViewPager2.OnPageChangeCallback() {
                        override fun onPageSelected(position: Int) {
                            try {
                                super.onPageSelected(position)
                                currentUser = fragmentList[position].spaceId
                                fragmentList[position].setSearchQuery(currentSearchQuery)
                                selectSpaceTab(position)
                                updateUserRemark(currentUser)
                                updateHeaderCounts()
                            } catch (e: Exception) {
                                Log.e(TAG, "Error in onPageSelected: ${e.message}")
                            }
                        }
                    }
            )
        } catch (e: Exception) {
            Log.e(TAG, "Error in initViewPager: ${e.message}")
        }
    }

    private fun buildSpaceTabs() {
        try {
            val container = viewBinding.spaceTabs
            val savedScrollX = viewBinding.spaceTabsScroll.scrollX
            container.removeAllViews()
            val density = resources.displayMetrics.density
            val selectedIndex = viewBinding.viewPager.currentItem
            fragmentList.forEachIndexed { index, fragment ->
                val userId = fragment.spaceId
                val isNewSpace = userId !in existingUserIds
                val selected = index == selectedIndex
                // Trailing new space has no tab; the + button at the row's
                // right end is its entry. Only show its chip while selected
                // so the current page still has a visible tab.
                if (isNewSpace && !selected) return@forEachIndexed
                val chip = LayoutInflater.from(this)
                    .inflate(R.layout.item_space_tab, container, false)
                val title = chip.findViewById<TextView>(R.id.spaceTitle)
                val sub = chip.findViewById<TextView>(R.id.spaceSub)
                if (isNewSpace) {
                    title.text = getString(R.string.new_space)
                    sub.visibility = View.GONE
                } else {
                    val remark = AppManager.mRemarkSharedPreferences
                        .getString("Remark$userId", "")
                    title.text = if (!remark.isNullOrEmpty() && remark != "User $userId") {
                        remark
                    } else {
                        getString(R.string.space_name, userId + 1)
                    }
                    sub.text = getString(
                        R.string.space_clone_count, cloneCounts[userId] ?: 0
                    )
                }
                if (selected) {
                    chip.setBackgroundResource(R.drawable.bg_space_selected)
                    title.setTextColor(ContextCompat.getColor(this, R.color.white))
                    sub.setTextColor(ContextCompat.getColor(this, R.color.brand_cream))
                } else {
                    chip.setBackgroundResource(R.drawable.bg_space_card)
                    title.setTextColor(ContextCompat.getColor(this, R.color.primary))
                    sub.setTextColor(
                        ContextCompat.getColor(this, R.color.secondary_text)
                    )
                }
                val lp = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, (40 * density).toInt()
                )
                if (container.childCount > 0) lp.marginStart = (10 * density).toInt()
                chip.layoutParams = lp
                chip.setOnClickListener {
                    viewBinding.viewPager.setCurrentItem(index, true)
                }
                if (!isNewSpace) {
                    chip.setOnLongClickListener {
                        showRemarkDialog(userId)
                        true
                    }
                }
                container.addView(chip)
            }
            if (savedScrollX > 0) {
                viewBinding.spaceTabsScroll.post {
                    viewBinding.spaceTabsScroll.scrollTo(savedScrollX, 0)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error in buildSpaceTabs: ${e.message}")
        }
    }

    private fun selectSpaceTab(position: Int) {
        try {
            buildSpaceTabs()
            val container = viewBinding.spaceTabs
            container.getChildAt(position)?.let { tab ->
                viewBinding.spaceTabsScroll.post {
                    viewBinding.spaceTabsScroll.smoothScrollTo(
                        tab.left - (viewBinding.spaceTabsScroll.width - tab.width) / 2, 0
                    )
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error in selectSpaceTab: ${e.message}")
        }
    }


    /** Add-app flow for a real space user id (not pager position). */
    fun openAddApp(userId: Int) {
        try {
            val intent = Intent(this, ListActivity::class.java)
            intent.putExtra("userID", userId)
            apkPathResult.launch(intent)
        } catch (e: Exception) {
            Log.e(TAG, "Error launching ListActivity: ${e.message}")
        }
    }


    fun scanUser() {
        try {
            val userList = CloneSpaceCore.get().users
            existingUserIds = userList.map { it.id }.toSet()

            // Keep exactly one trailing empty page after the real spaces.
            while (fragmentList.size < userList.size + 1) {
                val usedIds = fragmentList.map { it.spaceId }.toSet()
                var nextUserId = (userList.maxOfOrNull { it.id } ?: -1) + 1
                while (nextUserId in usedIds) nextUserId++
                fragmentList.add(AppsFragment.newInstance(nextUserId))
            }
            while (fragmentList.size > userList.size + 1) {
                fragmentList.removeLast()
            }

            mViewPagerAdapter.notifyDataSetChanged()
            if (currentSearchQuery.isNotEmpty()) {
                fragmentList.forEach { it.setSearchQuery(currentSearchQuery) }
            }
            val current = viewBinding.viewPager.currentItem
                .coerceIn(0, fragmentList.lastIndex)
            currentUser = fragmentList[current].spaceId
            updateUserRemark(currentUser)
            updateHeaderCounts()
            buildSpaceTabs()
            refreshCloneCounts()
        } catch (e: Exception) {
            Log.e(TAG, "Error scanning user: ${e.message}")
        }
    }

    private fun updateUserRemark(userId: Int) {
        try {
            val remark =
                AppManager.mRemarkSharedPreferences.getString("Remark$userId", "")
            viewBinding.headerSubtitle.text =
                if (remark.isNullOrEmpty() || remark == "User $userId") {
                    getString(R.string.home_slogan)
                } else {
                    remark
                }
        } catch (e: Exception) {
            Log.e(TAG, "Error updating user remark: ${e.message}")
        }
    }

    private val apkPathResult =
            registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
                try {
                    if (it.resultCode == RESULT_OK) {
                        it.data?.let { data ->
                            val userId = data.getIntExtra("userID", 0)
                            val target = fragmentList
                                .firstOrNull { it.spaceId == userId }
                                ?: fragmentList.getOrNull(
                                    viewBinding.viewPager.currentItem
                                )
                            val sources = data.getStringArrayListExtra(ListActivity.EXTRA_SOURCES)
                            if (!sources.isNullOrEmpty()) {
                                target?.installBatch(sources)
                            } else {
                                val source = data.getStringExtra("source")
                                val mode = data.getStringExtra(ListActivity.EXTRA_MODE)
                                val desiredName =
                                    data.getStringExtra(ListActivity.EXTRA_NAME)
                                if (source != null) {
                                    // One mode per app per space: adding the
                                    // other mode while one exists would leave
                                    // same-named cards fighting over
                                    // open/uninstall, so block that. Adding
                                    // another independent copy while copies
                                    // exist is allowed: each add allocates a
                                    // new instance (own package/uid/data).
                                    val hasIndependent = try {
                                        com.silospace.app.util.independent
                                            .IndependentStore.isIndependent(this, userId, source)
                                    } catch (e: Exception) { false }
                                    val hasVirtual = try {
                                        CloneSpaceCore.get()
                                            .getInstalledApplications(0, userId)
                                            .any { it.packageName == source }
                                    } catch (e: Exception) { false }
                                    when {
                                        mode == ListActivity.MODE_INDEPENDENT && hasVirtual ->
                                            toast(R.string.clone_mode_conflict_virtual)
                                        mode != ListActivity.MODE_INDEPENDENT && hasIndependent ->
                                            toast(R.string.clone_mode_conflict_independent)
                                        else -> {
                                            val cloneName = CloneNaming.uniqueName(
                                                this, userId, desiredName,
                                                excludePackage =
                                                    if (mode == ListActivity
                                                            .MODE_INDEPENDENT
                                                    ) null else source
                                            )
                                            if (cloneName != null &&
                                                cloneName != desiredName?.trim()
                                            ) {
                                                toast(getString(
                                                    R.string.clone_name_adjusted,
                                                    cloneName
                                                ))
                                            }
                                            if (mode == ListActivity.MODE_INDEPENDENT) {
                                                installIndependent(
                                                    userId, source, target, cloneName
                                                )
                                            } else {
                                                target?.installApk(source, cloneName)
                                            }
                                        }
                                    }
                                }
                            }
                            Unit
                        }
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Error handling APK path result: ${e.message}")
                }
            }

    /**
     * Independent install: repackage + system install happens in
     * IndependentInstaller (heavy IO, so off the main thread); the result
     * message is toasted and the space page refreshed so the new card
     * shows up. A brand-new space may have been created by the install,
     * hence scanUser() as well.
     */
    private fun installIndependent(
        userId: Int, origPackage: String, target: AppsFragment?,
        cloneName: String?
    ) {
        if (IndependentInstaller.isRunning()) {
            toast(R.string.independent_install_in_progress)
            return
        }
        showProgress(5, R.string.shell_progress_prepare)
        val started = IndependentInstaller.install(
            this, userId, origPackage, label = cloneName,
            onProgress = { percent, stage ->
                if (!isFinishing && !isDestroyed) {
                    showShellProgress(percent, stage)
                }
            }
        ) { ok, msg -> handleIndependentResult(ok, msg, target) }
        if (!started) {
            hideLoading()
            toast(R.string.independent_install_in_progress)
        }
    }

    /**
     * Result of an independent install/update. Must not depend on the
     * Activity instance that started it surviving: after a rotation
     * [IndependentInstaller.attach] rebinds to the live instance, and
     * even if this instance is gone the toast goes through the
     * application context and the next onResume reconciles the list.
     * Failure messages from the installer already carry the reason.
     */
    private fun handleIndependentResult(
        ok: Boolean, msg: String, target: AppsFragment?
    ) {
        if (!isFinishing && !isDestroyed) hideLoading()
        val successRes = IndependentInstaller.successMessageRes
        applicationContext.toast(
            when {
                ok && successRes != null ->
                    applicationContext.getString(successRes)
                msg.isNotBlank() -> msg
                else -> applicationContext.getString(
                    if (ok) R.string.independent_install_done
                    else R.string.independent_install_failed
                )
            }
        )
        if (ok && !isFinishing && !isDestroyed) {
            scanUser()
            if (target != null) {
                target.refreshApps()
            } else {
                fragmentList.forEach { it.refreshApps() }
            }
            refreshCloneCounts()
        }
    }

}
