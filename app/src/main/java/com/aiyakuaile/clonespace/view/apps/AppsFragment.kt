package com.aiyakuaile.clonespace.view.apps

import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.util.Log
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.widget.SwitchCompat
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.RecyclerView
import cbfg.rvadapter.RVAdapter
import com.afollestad.materialdialogs.MaterialDialog
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.aiyakuaile.clonespace.engine.CloneSpaceCore
import com.aiyakuaile.clonespace.engine.core.policy.AppPolicyManager
import com.aiyakuaile.clonespace.engine.utils.compat.CloneDisplayName
import com.aiyakuaile.clonespace.R
import com.aiyakuaile.clonespace.bean.AppInfo
import com.aiyakuaile.clonespace.databinding.FragmentAppsBinding
import com.aiyakuaile.clonespace.util.CloneCustomization
import com.aiyakuaile.clonespace.util.InjectionUtil
import com.aiyakuaile.clonespace.util.ShortcutUtil
import com.aiyakuaile.clonespace.util.inflate
import com.aiyakuaile.clonespace.util.MemoryManager
import com.aiyakuaile.clonespace.util.showContent
import com.aiyakuaile.clonespace.util.showEmpty
import com.aiyakuaile.clonespace.util.showLoading
import com.aiyakuaile.clonespace.util.toast
import com.aiyakuaile.clonespace.view.base.LoadingActivity
import com.aiyakuaile.clonespace.view.log.LogCapture
import com.aiyakuaile.clonespace.view.main.MainActivity
import com.aiyakuaile.clonespace.view.setting.DeviceProfileEditorActivity
import java.util.*
import kotlin.concurrent.thread



class AppsFragment : Fragment() {

    var userID: Int = 0

    /** Real space user id, valid before onCreate (arguments are set at creation). */
    val spaceId: Int
        get() = arguments?.getInt("userID", userID) ?: userID

    private lateinit var viewModel: AppsViewModel

    private lateinit var mAdapter: RVAdapter<AppInfo>

    private val viewBinding: FragmentAppsBinding by inflate()

    private var actionSheet: BottomSheetDialog? = null

    private var progressToast: Toast? = null

    private var onCustomIconPicked: ((Uri) -> Unit)? = null

    private val pickIconLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            onCustomIconPicked?.invoke(uri)
        }
    }

    companion object {
        private const val TAG = "AppsFragment"
        
        fun newInstance(userID:Int): AppsFragment {
            val fragment = AppsFragment()
            val bundle = bundleOf("userID" to userID)
            fragment.arguments = bundle
            fragment.userID = userID
            return fragment
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        try {
            super.onCreate(savedInstanceState)
            viewModel =
                ViewModelProvider(this, InjectionUtil.getAppsFactory()).get(AppsViewModel::class.java)
            userID = requireArguments().getInt("userID", 0)
        } catch (e: Exception) {
            Log.e(TAG, "Error in onCreate: ${e.message}")
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        try {
            viewBinding.stateView.showLoading()

            mAdapter =
                RVAdapter<AppInfo>(
                    requireContext(),
                    AppsAdapter(
                        spaceId,
                        onMoreClick = { data -> showActionSheet(data) },
                        onOpenClick = { data -> openCloneCard(data) }
                    )
                ).bind(viewBinding.recyclerView)

            viewBinding.recyclerView.adapter = mAdapter
            
            
            val layoutManager = GridLayoutManager(requireContext(), 3)
            layoutManager.isItemPrefetchEnabled = true
            layoutManager.initialPrefetchItemCount = 12
            viewBinding.recyclerView.layoutManager = layoutManager
            
            
            viewBinding.recyclerView.setItemViewCacheSize(20)
            viewBinding.recyclerView.setHasFixedSize(true)
            val spacing = (10 * resources.displayMetrics.density).toInt()
            viewBinding.recyclerView.addItemDecoration(object : RecyclerView.ItemDecoration() {
                override fun getItemOffsets(
                    outRect: android.graphics.Rect,
                    view: View,
                    parent: RecyclerView,
                    state: RecyclerView.State
                ) {
                    val pos = parent.getChildAdapterPosition(view)
                    if (pos == RecyclerView.NO_POSITION) return
                    outRect.left = if (pos % 3 == 0) 0 else spacing / 2
                    outRect.right = if (pos % 3 == 2) 0 else spacing / 2
                    outRect.top = if (pos < 3) 0 else spacing
                }
            })
            
            
            viewBinding.recyclerView.addOnScrollListener(object : RecyclerView.OnScrollListener() {
                override fun onScrollStateChanged(recyclerView: RecyclerView, newState: Int) {
                    try {
                        super.onScrollStateChanged(recyclerView, newState)
                        when (newState) {
                            RecyclerView.SCROLL_STATE_IDLE -> {
                                
                                MemoryManager.optimizeMemoryForRecyclerView()
                            }
                            RecyclerView.SCROLL_STATE_DRAGGING -> {
                                
                                
                            }
                            RecyclerView.SCROLL_STATE_SETTLING -> {
                                
                                
                            }
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "Error in scroll state change: ${e.message}")
                    }
                }
                
                override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                    try {
                        super.onScrolled(recyclerView, dx, dy)
                        
                        if (Math.abs(dy) > 100) {
                            
                            
                            
                            if (MemoryManager.isMemoryCritical()) {
                                Log.w(TAG, "Memory critical during fast scrolling, forcing GC")
                                MemoryManager.forceGarbageCollectionIfNeeded()
                            }
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "Error in scroll: ${e.message}")
                    }
                }
            })

            val touchCallBack = AppsTouchCallBack { from, to ->
                try {
                    onItemMove(from, to)
                    viewModel.updateSortLiveData.postValue(true)
                } catch (e: Exception) {
                    Log.e(TAG, "Error in touch callback: ${e.message}")
                }
            }

            val itemTouchHelper = ItemTouchHelper(touchCallBack)
            itemTouchHelper.attachToRecyclerView(viewBinding.recyclerView)

            // Card body tap opens too (icon = more menu, button = open;
            // child clicks consume, so no double trigger).
            mAdapter.setItemClickListener { _, data, _ -> openCloneCard(data) }

            return viewBinding.root
        } catch (e: Exception) {
            Log.e(TAG, "Error in onCreateView: ${e.message}")
            
            return View(requireContext())
        }
    }

    private fun openCloneCard(data: AppInfo) {
        try {
            if (data.packageName == AppsAdapter.GMS_GROUP_PACKAGE) {
                com.aiyakuaile.clonespace.view.gms.GmsServicesActivity
                    .start(requireContext(), spaceId)
                return
            }
            showLoading()
            viewModel.launchApk(data.packageName, userID)
        } catch (e: Exception) {
            Log.e(TAG, "Error launching app: ${e.message}")
            hideLoading()
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        try {
            super.onViewCreated(view, savedInstanceState)
            initData()
        } catch (e: Exception) {
            Log.e(TAG, "Error in onViewCreated: ${e.message}")
        }
    }

    override fun onStart() {
        try {
            super.onStart()
            
            
            try {
                CloneSpaceCore.get().addServiceAvailableCallback {
                    Log.d(TAG, "Services became available, refreshing app list")
                    
                    viewModel.getInstalledAppsWithRetry(userID)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error registering service available callback: ${e.message}")
            }
            
            viewModel.getInstalledAppsWithRetry(userID)
        } catch (e: Exception) {
            Log.e(TAG, "Error in onStart: ${e.message}")
        }
    }

    
    private fun onItemMove(fromPosition: Int, toPosition: Int) {
        try {
            
            val items = mAdapter.getItems()
            if (fromPosition < 0 || toPosition < 0 ||
                fromPosition >= items.size || toPosition >= items.size ||
                items[fromPosition].packageName == AppsAdapter.GMS_GROUP_PACKAGE ||
                items[toPosition].packageName == AppsAdapter.GMS_GROUP_PACKAGE) {
                Log.w(TAG, "Invalid positions for move: from=$fromPosition, to=$toPosition, size=${items.size}")
                return
            }
            
            if (fromPosition < toPosition) {
                for (i in fromPosition until toPosition) {
                    try {
                        Collections.swap(items, i, i + 1)
                    } catch (e: Exception) {
                        Log.e(TAG, "Error swapping items at position $i: ${e.message}")
                        return
                    }
                }
            } else {
                for (i in fromPosition downTo toPosition + 1) {
                    try {
                        Collections.swap(items, i, i - 1)
                    } catch (e: Exception) {
                        Log.e(TAG, "Error swapping items at position $i: ${e.message}")
                        return
                    }
                }
            }
            
            try {
                mAdapter.notifyItemMoved(fromPosition, toPosition)
            } catch (e: Exception) {
                Log.e(TAG, "Error notifying item moved: ${e.message}")
                
                mAdapter.notifyDataSetChanged()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error in onItemMove: ${e.message}")
        }
    }

    private fun showActionSheet(data: AppInfo) {
        val ctx = requireContext()
        val sheet = BottomSheetDialog(ctx)
        val content = layoutInflater.inflate(R.layout.layout_app_actions, null)
        content.findViewById<ImageView>(R.id.sheetIcon).setImageDrawable(data.icon)
        content.findViewById<TextView>(R.id.sheetName).text = data.name

        content.findViewById<View>(R.id.actionCustomize).setOnClickListener {
            sheet.dismiss()
            showCustomizeDialog(data)
        }

        val hasCustomProfile = try {
            CloneSpaceCore.get().hasAppDeviceProfile(userID, data.packageName)
        } catch (_: Throwable) {
            false
        }
        content.findViewById<TextView>(R.id.deviceProfileBadge).text = getString(
            if (hasCustomProfile) R.string.device_profile_badge_custom
            else R.string.device_profile_badge_inherited
        )
        content.findViewById<View>(R.id.actionDeviceProfile).setOnClickListener {
            sheet.dismiss()
            DeviceProfileEditorActivity.startForApp(ctx, userID, data.packageName, data.name)
        }

        content.findViewById<View>(R.id.actionLocation).setOnClickListener {
            sheet.dismiss()
            com.aiyakuaile.clonespace.view.fake.FakeManagerActivity.start(
                ctx, userID, data.packageName, data.name
            )
        }
        content.findViewById<View>(R.id.actionShortcut).setOnClickListener {
            sheet.dismiss()
            ShortcutUtil.createShortcut(ctx, userID, data)
        }
        content.findViewById<View>(R.id.actionRepair).setOnClickListener {
            sheet.dismiss()
            repairApk(data)
        }
        content.findViewById<View>(R.id.actionClear).setOnClickListener {
            sheet.dismiss()
            clearApk(data)
        }
        content.findViewById<View>(R.id.actionStop).setOnClickListener {
            sheet.dismiss()
            stopApk(data)
        }
        content.findViewById<View>(R.id.actionLog).setOnClickListener {
            sheet.dismiss()
            com.aiyakuaile.clonespace.view.log.LogSessionsActivity.start(
                ctx, userID, data.packageName, data.name
            )
        }

        // Per-app policy switches (#11 Notification Mute, #21 Virtual SD & Background Run)
        val switchMute = content.findViewById<SwitchCompat>(R.id.switchMuteNotif)
        switchMute.isChecked = AppPolicyManager.isNotificationMuted(userID, data.packageName)
        switchMute.setOnCheckedChangeListener { _, isChecked ->
            AppPolicyManager.setNotificationMuted(userID, data.packageName, isChecked)
            if (isChecked) {
                thread {
                    try {
                        CloneSpaceCore.get().cancelPackageNotifications(data.packageName, userID)
                    } catch (_: Throwable) {
                    }
                }
            }
            toast(
                getString(
                    if (isChecked) R.string.policy_notif_muted_on
                    else R.string.policy_notif_muted_off,
                    data.name
                )
            )
        }
        content.findViewById<View>(R.id.rowMuteNotif).setOnClickListener {
            switchMute.isChecked = !switchMute.isChecked
        }

        val switchVirtualSd = content.findViewById<SwitchCompat>(R.id.switchVirtualSd)
        switchVirtualSd.isChecked = AppPolicyManager.isVirtualSdcardEnabled(userID, data.packageName)
        switchVirtualSd.setOnCheckedChangeListener { _, isChecked ->
            AppPolicyManager.setVirtualSdcardEnabled(userID, data.packageName, isChecked)
            toast(R.string.restart_module)
        }
        content.findViewById<View>(R.id.rowVirtualSd).setOnClickListener {
            switchVirtualSd.isChecked = !switchVirtualSd.isChecked
        }

        val switchBgRun = content.findViewById<SwitchCompat>(R.id.switchBgRun)
        switchBgRun.isChecked = AppPolicyManager.isBackgroundRunAllowed(userID, data.packageName)
        switchBgRun.setOnCheckedChangeListener { _, isChecked ->
            AppPolicyManager.setBackgroundRunAllowed(userID, data.packageName, isChecked)
            toast(
                getString(
                    if (isChecked) R.string.policy_bg_run_on
                    else R.string.policy_bg_run_off,
                    data.name
                )
            )
        }
        content.findViewById<View>(R.id.rowBgRun).setOnClickListener {
            switchBgRun.isChecked = !switchBgRun.isChecked
        }

        content.findViewById<View>(R.id.actionRemove).setOnClickListener {
            sheet.dismiss()
            if (data.isXpModule) {
                toast(R.string.uninstall_module_toast)
            } else {
                unInstallApk(data)
            }
        }
        sheet.setContentView(content)
        sheet.setOnShowListener {
            (content.parent as? View)?.setBackgroundColor(Color.TRANSPARENT)
        }
        sheet.setOnDismissListener { if (actionSheet === sheet) actionSheet = null }
        actionSheet = sheet
        sheet.show()
    }

    private fun loadOriginalAppIcon(packageName: String, fallback: Drawable?): Drawable? {
        return try {
            val pm = CloneSpaceCore.getPackageManager()
            val appInfo = CloneSpaceCore.get()
                .getInstalledApplications(0, userID)
                ?.firstOrNull { it.packageName == packageName }
            if (appInfo != null) {
                pm.getApplicationIcon(appInfo)
            } else {
                pm.getApplicationIcon(packageName)
            }
        } catch (_: Throwable) {
            fallback
        }
    }

    private fun showCustomizeDialog(data: AppInfo) {
        val ctx = requireContext()
        val dialogView = layoutInflater.inflate(R.layout.dialog_customize_clone, null)
        val previewIcon = dialogView.findViewById<ImageView>(R.id.previewIcon)
        val btnPickIcon = dialogView.findViewById<View>(R.id.btnPickIcon)
        val btnResetIcon = dialogView.findViewById<View>(R.id.btnResetIcon)
        val inputName = dialogView.findViewById<EditText>(R.id.inputCloneName)
        val inputBadge = dialogView.findViewById<EditText>(R.id.inputBadgeText)
        val colorRow = dialogView.findViewById<LinearLayout>(R.id.badgeColorRow)

        val originalIcon = loadOriginalAppIcon(data.packageName, data.icon)
        var pendingImageUri: Uri? = null
        var resetIconRequested = false
        var selectedColor = CloneCustomization.getBadgeColor(ctx, userID, data.packageName)

        inputName.setText(CloneDisplayName.get(ctx, userID, data.packageName) ?: data.name)
        inputBadge.setText(CloneCustomization.getBadgeText(ctx, userID, data.packageName))

        fun updatePreview() {
            val composed = CloneCustomization.previewIcon(
                ctx,
                userID,
                data.packageName,
                originalIcon,
                pendingImageUri,
                resetIconRequested,
                inputBadge.text?.toString(),
                selectedColor
            )
            previewIcon.setImageDrawable(composed)
        }

        val density = resources.displayMetrics.density
        val swatchViews = mutableListOf<Pair<Int, View>>()

        fun refreshSwatches() {
            val selectedStroke = (3 * density).toInt()
            val normalStroke = (1 * density).toInt()
            swatchViews.forEach { (color, dot) ->
                val bg = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(color)
                    if (color == selectedColor) {
                        setStroke(selectedStroke, Color.WHITE)
                    } else {
                        setStroke(normalStroke, 0x33000000)
                    }
                }
                dot.background = bg
                val scale = if (color == selectedColor) 1.15f else 1.0f
                dot.scaleX = scale
                dot.scaleY = scale
            }
        }

        val targetSize = (44 * density).toInt()
        val dotSize = (28 * density).toInt()
        CloneCustomization.BADGE_COLORS.forEach { color ->
            val container = FrameLayout(ctx).apply {
                layoutParams = LinearLayout.LayoutParams(targetSize, targetSize)
                isClickable = true
                isFocusable = true
            }
            val dot = View(ctx).apply {
                layoutParams = FrameLayout.LayoutParams(dotSize, dotSize, Gravity.CENTER)
            }
            container.addView(dot)
            container.setOnClickListener {
                selectedColor = color
                refreshSwatches()
                updatePreview()
            }
            colorRow.addView(container)
            swatchViews.add(color to dot)
        }
        refreshSwatches()
        updatePreview()

        inputBadge.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                updatePreview()
            }
        })

        btnPickIcon.setOnClickListener {
            onCustomIconPicked = { uri ->
                pendingImageUri = uri
                resetIconRequested = false
                updatePreview()
            }
            pickIconLauncher.launch("image/*")
        }

        btnResetIcon.setOnClickListener {
            pendingImageUri = null
            resetIconRequested = true
            updatePreview()
        }

        val dialog = MaterialAlertDialogBuilder(ctx)
            .setTitle(R.string.customize_clone_title)
            .setView(dialogView)
            .setPositiveButton(R.string.done) { _, _ ->
                val newName = inputName.text?.toString()?.trim().orEmpty()
                if (newName.isEmpty()) {
                    CloneDisplayName.clear(ctx, userID, data.packageName)
                } else {
                    CloneDisplayName.set(ctx, userID, data.packageName, newName)
                }

                var iconError = false
                if (pendingImageUri != null) {
                    val saved = CloneCustomization.saveCustomIcon(
                        ctx, userID, data.packageName, pendingImageUri!!
                    )
                    if (!saved) iconError = true
                } else if (resetIconRequested) {
                    CloneCustomization.clearCustomIcon(ctx, userID, data.packageName)
                }

                CloneCustomization.setBadge(
                    ctx,
                    userID,
                    data.packageName,
                    inputBadge.text?.toString(),
                    selectedColor
                )

                toast(if (iconError) R.string.customize_icon_failed else R.string.customize_saved)
                viewModel.getInstalledApps(userID)
            }
            .setNegativeButton(R.string.cancel, null)
            .create()
        dialog.setOnDismissListener { onCustomIconPicked = null }
        dialog.show()
    }

    private fun repairApk(info: AppInfo) {
        try {
            MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.action_repair)
                .setMessage(getString(R.string.one_key_repair_app_confirm, info.name))
                .setPositiveButton(R.string.done) { _, _ ->
                    showLoading()
                    thread {
                        val report = CloneSpaceCore.get().repairApp(info.packageName, userID)
                        activity?.runOnUiThread {
                            if (!isAdded) return@runOnUiThread
                            hideLoading()
                            toast(
                                getString(
                                    R.string.one_key_repair_app_done,
                                    info.name,
                                    LogCapture.formatSize(report.bytesCleared),
                                    report.apksFixed,
                                    report.libsExtracted
                                )
                            )
                            viewModel.getInstalledApps(userID)
                        }
                    }
                }
                .setNegativeButton(R.string.cancel, null)
                .show()
        } catch (e: Exception) {
            Log.e(TAG, "Error showing repair dialog: ${e.message}")
        }
    }

    private fun gmsGroupTile(): AppInfo? {
        return try {
            if (!CloneSpaceCore.get().isInstallGms(spaceId)) return null
            val count = CloneSpaceCore.get()
                .getInstalledApplications(0, spaceId)
                .count {
                    com.aiyakuaile.clonespace.engine.core.GmsCore
                        .isGoogleAppOrService(it.packageName)
                }
            AppInfo(
                getString(R.string.gms_group_title), null,
                AppsAdapter.GMS_GROUP_PACKAGE,
                getString(R.string.gms_group_count, count), false
            )
        } catch (e: Exception) {
            Log.e(TAG, "Error building GMS group tile: ${e.message}")
            null
        }
    }

    private fun initData() {
        try {
            viewBinding.stateView.showLoading()
            viewModel.getInstalledApps(userID)
            viewModel.appsLiveData.observe(viewLifecycleOwner) {
                try {
                    if (it != null) {
                        // GMS group tile always last (only when GMS is
                        // installed in this space). Adding clones lives
                        // on the section-header button in MainActivity.
                        val items = mutableListOf<AppInfo>()
                        items.addAll(it)
                        gmsGroupTile()?.let { tile -> items.add(tile) }
                        mAdapter.setItems(items)
                        (requireActivity() as? MainActivity)
                            ?.onSpaceCloneCount(spaceId, it.size)
                        if (items.isEmpty()) {
                            viewBinding.stateView.showEmpty()
                        } else {
                            viewBinding.stateView.showContent()
                        }
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Error observing apps data: ${e.message}")
                }
            }

            viewModel.installProgressLiveData.observe(viewLifecycleOwner) { msg ->
                try {
                    if (!TextUtils.isEmpty(msg)) {
                        progressToast?.cancel()
                        progressToast = Toast.makeText(requireContext(), msg, Toast.LENGTH_SHORT)
                        progressToast?.show()
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Error observing install progress: ${e.message}")
                }
            }

            viewModel.resultLiveData.observe(viewLifecycleOwner) {
                try {
                    if (!TextUtils.isEmpty(it)) {
                        progressToast?.cancel()
                        progressToast = null
                        hideLoading()
                        requireContext().toast(it)
                        viewModel.getInstalledApps(userID)
                        scanUser()
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Error observing result data: ${e.message}")
                }
            }

            viewModel.launchLiveData.observe(viewLifecycleOwner) {
                try {
                    it?.run {
                        hideLoading()
                        if (!it) {
                            toast(R.string.start_fail)
                        }
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Error observing launch data: ${e.message}")
                }
            }

            viewModel.updateSortLiveData.observe(viewLifecycleOwner) {
                try {
                    if (this::mAdapter.isInitialized) {
                        viewModel.updateApkOrder(
                            userID,
                            mAdapter.getItems().filter {
                                it.packageName != AppsAdapter.GMS_GROUP_PACKAGE
                            }
                        )
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Error observing sort data: ${e.message}")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error in initData: ${e.message}")
        }
    }

    override fun onStop() {
        try {
            super.onStop()
            progressToast?.cancel()
            progressToast = null
            viewModel.installProgressLiveData.value = null
            viewModel.resultLiveData.value = null
            viewModel.launchLiveData.value = null
        } catch (e: Exception) {
            Log.e(TAG, "Error in onStop: ${e.message}")
        }
    }

    private fun unInstallApk(info: AppInfo) {
        try {
            MaterialDialog(requireContext()).show {
                title(R.string.uninstall_app)
                message(text = getString(R.string.uninstall_app_hint, info.name))
                positiveButton(R.string.done) {
                    try {
                        showLoading()
                        viewModel.unInstall(info.packageName, userID)
                    } catch (e: Exception) {
                        Log.e(TAG, "Error uninstalling app: ${e.message}")
                        hideLoading()
                    }
                }
                negativeButton(R.string.cancel)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error showing uninstall dialog: ${e.message}")
        }
    }

    
    private fun stopApk(info: AppInfo) {
        try {
            MaterialDialog(requireContext()).show {
                title(R.string.app_stop)
                message(text = getString(R.string.app_stop_hint,info.name))
                positiveButton(R.string.done) {
                    try {
                        CloneSpaceCore.get().stopPackage(info.packageName, userID)
                        toast(getString(R.string.is_stop,info.name))
                        viewModel.getInstalledApps(userID)
                    } catch (e: Exception) {
                        Log.e(TAG, "Error stopping app: ${e.message}")
                    }
                }
                negativeButton(R.string.cancel)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error showing stop dialog: ${e.message}")
        }
    }

    
    private fun clearApk(info: AppInfo) {
        try {
            MaterialDialog(requireContext()).show {
                title(R.string.app_clear)
                message(text = getString(R.string.app_clear_hint,info.name))
                positiveButton(R.string.done) {
                    try {
                        showLoading()
                        viewModel.clearApkData(info.packageName, userID)
                    } catch (e: Exception) {
                        Log.e(TAG, "Error clearing app data: ${e.message}")
                        hideLoading()
                    }
                }
                negativeButton(R.string.cancel)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error showing clear dialog: ${e.message}")
        }
    }

    fun installApk(source: String) {
        try {
            if (!this::viewModel.isInitialized) {
                viewModel = ViewModelProvider(
                    this, InjectionUtil.getAppsFactory()
                ).get(AppsViewModel::class.java)
                userID = spaceId
            }
            showLoading()
            viewModel.install(source, spaceId)
        } catch (e: Exception) {
            Log.e(TAG, "Error installing APK: ${e.message}")
            hideLoading()
        }
    }

    fun installBatch(sources: List<String>) {
        if (sources.isEmpty()) return
        try {
            if (!this::viewModel.isInitialized) {
                viewModel = ViewModelProvider(
                    this, InjectionUtil.getAppsFactory()
                ).get(AppsViewModel::class.java)
                userID = spaceId
            }
            showLoading()
            viewModel.installBatch(sources, spaceId)
        } catch (e: Exception) {
            Log.e(TAG, "Error batch installing APKs: ${e.message}")
            hideLoading()
        }
    }

    private fun scanUser() {
        try {
            (requireActivity() as? MainActivity)?.scanUser()
        } catch (e: Exception) {
            Log.e(TAG, "Error scanning user: ${e.message}")
        }
    }

    private fun showLoading() {
        try {
            if(requireActivity() is LoadingActivity){
                (requireActivity() as LoadingActivity).showLoading()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error showing loading: ${e.message}")
        }
    }

    private fun hideLoading() {
        try {
            if(requireActivity() is LoadingActivity){
                (requireActivity() as LoadingActivity).hideLoading()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error hiding loading: ${e.message}")
        }
    }
}
