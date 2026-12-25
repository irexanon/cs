package com.silospace.app.view.apps

import android.content.Intent
import android.content.pm.PackageManager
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
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.widget.SwitchCompat
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import androidx.preference.PreferenceManager
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.RecyclerView
import cbfg.rvadapter.RVAdapter
import com.afollestad.materialdialogs.MaterialDialog
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.silospace.engine.CloneSpaceCore
import com.silospace.engine.core.policy.AppPolicyManager
import com.silospace.engine.core.policy.VirtualPermissionManager
import com.silospace.engine.utils.compat.CloneDisplayName
import com.silospace.app.R
import com.silospace.app.bean.AppInfo
import com.silospace.app.databinding.FragmentAppsBinding
import com.silospace.app.util.CloneCustomization
import com.silospace.app.util.InjectionUtil
import com.silospace.app.util.ShortcutUtil
import com.silospace.app.util.independent.IndependentInstaller
import com.silospace.app.util.independent.IndependentStore
import com.silospace.app.util.inflate
import com.silospace.app.util.MemoryManager
import com.silospace.app.util.showContent
import com.silospace.app.util.showEmpty
import com.silospace.app.util.showLoading
import com.silospace.app.util.toast
import com.silospace.app.view.base.LoadingActivity
import com.silospace.app.view.log.LogCapture
import com.silospace.app.view.main.MainActivity
import com.silospace.app.view.setting.DeviceProfileEditorActivity
import java.util.*
import kotlin.concurrent.thread



class AppsFragment : Fragment() {

    var userID: Int = 0

    /** Real space user id, valid before onCreate (arguments are set at creation). */
    val spaceId: Int
        get() = arguments?.getInt("userID", userID) ?: userID

    private lateinit var viewModel: AppsViewModel

    private lateinit var mAdapter: RVAdapter<AppInfo>

    private lateinit var appsAdapter: AppsAdapter

    private lateinit var touchCallBack: AppsTouchCallBack

    private var allItems: List<AppInfo> = emptyList()

    private var searchQuery: String = ""

    // Green-dot running state: polled while this space is the
    // visible one, so a clone that dies (or is force-stopped) in
    // the background loses its dot without a list reload.
    private val runningHandler =
        android.os.Handler(android.os.Looper.getMainLooper())
    @Volatile
    private var runningCheckInFlight = false
    private val runningPoll = object : Runnable {
        override fun run() {
            if (isResumed) refreshRunningDots()
            runningHandler.postDelayed(this, RUNNING_POLL_MS)
        }
    }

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

    /** Independent instance whose uninstall is in the system UI. */
    private var pendingIndependentUninstall: IndependentStore.Instance? = null

    /**
     * System uninstall result codes are unreliable, so confirm via
     * PackageManager: only drop the IndependentStore record (and the
     * card) once the independent package is really gone. If the user
     * cancelled, the record and card stay.
     */
    private val independentUninstallResult =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            val pending = pendingIndependentUninstall
            pendingIndependentUninstall = null
            val ctx = context ?: return@registerForActivityResult
            if (pending != null && !isPackageInstalled(pending.packageName)) {
                try {
                    IndependentStore.remove(
                        ctx, pending.userId, pending.orig, pending.instance
                    )
                    com.silospace.engine.utils.compat.CloneDisplayName
                        .clear(ctx, pending.userId, pending.orig, pending.instance)
                } catch (e: Exception) {
                    Log.e(TAG, "IndependentStore.remove failed: ${e.message}")
                }
                refreshApps()
                (activity as? MainActivity)?.scanUser()
            }
        }

    companion object {
        private const val TAG = "AppsFragment"
        private const val RUNNING_POLL_MS = 3000L
        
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

            appsAdapter = AppsAdapter(
                spaceId,
                onMoreClick = { data -> showActionSheet(data) },
                onOpenClick = { data -> openCloneCard(data) }
            )
            mAdapter =
                RVAdapter<AppInfo>(
                    requireContext(),
                    appsAdapter
                ).bind(viewBinding.recyclerView)

            viewBinding.recyclerView.adapter = mAdapter
            
            
            val layoutManager = GridLayoutManager(requireContext(), 4)
            layoutManager.isItemPrefetchEnabled = true
            layoutManager.initialPrefetchItemCount = 12
            viewBinding.recyclerView.layoutManager = layoutManager
            
            
            viewBinding.recyclerView.setItemViewCacheSize(20)
            viewBinding.recyclerView.setHasFixedSize(true)
            val spacing = (8 * resources.displayMetrics.density).toInt()
            viewBinding.recyclerView.addItemDecoration(object : RecyclerView.ItemDecoration() {
                override fun getItemOffsets(
                    outRect: android.graphics.Rect,
                    view: View,
                    parent: RecyclerView,
                    state: RecyclerView.State
                ) {
                    val pos = parent.getChildAdapterPosition(view)
                    if (pos == RecyclerView.NO_POSITION) return
                    outRect.left = if (pos % 4 == 0) 0 else spacing / 2
                    outRect.right = if (pos % 4 == 3) 0 else spacing / 2
                    outRect.top = if (pos < 4) 0 else spacing * 2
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

            touchCallBack = AppsTouchCallBack { from, to ->
                try {
                    onItemMove(from, to)
                    viewModel.updateSortLiveData.postValue(true)
                } catch (e: Exception) {
                    Log.e(TAG, "Error in touch callback: ${e.message}")
                }
            }.also {
                it.dragEnabled = searchQuery.isBlank()
            }

            val itemTouchHelper = ItemTouchHelper(touchCallBack)
            itemTouchHelper.attachToRecyclerView(viewBinding.recyclerView)

            // Launcher-style tap: launch clone immediately (or open GMS services).
            // Long press on the item root opens the clone management sheet.
            mAdapter.setItemClickListener { _, data, _ ->
                openCloneCard(data)
            }

            return viewBinding.root
        } catch (e: Exception) {
            Log.e(TAG, "Error in onCreateView: ${e.message}")
            
            return View(requireContext())
        }
    }

    private fun openCloneCard(data: AppInfo) {
        try {
            if (data.packageName == AppsAdapter.GMS_GROUP_PACKAGE) {
                com.silospace.app.view.gms.GmsServicesActivity
                    .start(requireContext(), spaceId)
                return
            }
            if (isIndependent(data)) {
                launchIndependent(data)
                return
            }
            // No loading dialog: it flashed for a frame before the
            // clone task came forward, adding to the jump. The clone
            // window itself is the feedback, like other clone apps.
            viewModel.launchApk(data.packageName, userID)
        } catch (e: Exception) {
            Log.e(TAG, "Error launching app: ${e.message}")
            hideLoading()
        }
    }

    // ---- Independent installs (dual-mode design, docs/dual-mode-design.md) ----

    // Card identity, not a store lookup: a virtual card and an independent
    // card of the same app share the original package name, so keying off
    // the store would let the independent copy hijack the virtual card's
    // open/uninstall actions when both exist in one space.
    private fun isIndependent(data: AppInfo): Boolean = data.isIndependentInstall

    private fun independentPackageName(data: AppInfo): String =
        IndependentStore.independentPackageName(
            spaceId, data.packageName, data.independentInstance
        )

    private fun isPackageInstalled(packageName: String): Boolean {
        val ctx = context ?: return true
        return try {
            ctx.packageManager.getPackageInfo(packageName, 0)
            true
        } catch (e: PackageManager.NameNotFoundException) {
            false
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Cards for this space's independent installs, one per instance.
     * Icon/name come from the host PackageManager (original app first;
     * the independent package itself if the original was uninstalled
     * meanwhile). The card keeps the original package name plus its
     * instance number as identity, matching IndependentStore keys;
     * instances >= 2 carry the number in the card name so same-app
     * cards stay distinguishable (the shell's desktop label does the
     * same, so no suffix is added when the name already came from the
     * shell package).
     *
     * Listing reconciles against PackageManager: a shell uninstalled
     * from the desktop has its record pruned here, so its card
     * disappears on this home refresh instead of lingering.
     */
    private fun independentApps(): List<AppInfo> {
        val instances = try {
            IndependentStore.listInstances(requireContext(), spaceId)
        } catch (e: Exception) {
            Log.w(TAG, "listInstances failed: ${e.message}")
            emptyList()
        }
        if (instances.isEmpty()) return emptyList()
        val pm = requireContext().packageManager
        return instances.map { instance ->
            val origInfo = try {
                pm.getApplicationInfo(instance.orig, 0)
            } catch (e: Exception) {
                null
            }
            val info = origInfo ?: try {
                pm.getApplicationInfo(instance.packageName, 0)
            } catch (e: Exception) {
                null
            }
            val baseName = info?.let { pm.getApplicationLabel(it).toString() }
                ?: instance.orig
            // Name chosen at creation wins; legacy copies keep the
            // original label (+ instance number from the second copy).
            val cloneName = try {
                com.silospace.engine.utils.compat.CloneDisplayName
                    .get(requireContext(), spaceId, instance.orig, instance.instance)
            } catch (e: Exception) { null }
            AppInfo(
                name = cloneName ?: if (origInfo != null && instance.instance >= 2) {
                    getString(
                        R.string.independent_instance_name,
                        baseName, instance.instance
                    )
                } else {
                    baseName
                },
                icon = info?.let { pm.getApplicationIcon(it) },
                packageName = instance.orig,
                sourceDir = info?.sourceDir ?: "",
                isXpModule = false,
                isIndependentInstall = true,
                independentInstance = instance.instance
            )
        }
    }

    /** Independent clones are real system apps: launch them directly. */
    private fun launchIndependent(data: AppInfo) {
        try {
            val intent = requireContext().packageManager
                .getLaunchIntentForPackage(independentPackageName(data))
            if (intent == null) {
                toast(R.string.start_fail)
                return
            }
            // Direct task switch like virtual clones: without this the
            // host page slides out (in-app transition) over the shell.
            intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NO_ANIMATION)
            startActivity(intent)
            // Flag alone does not suppress the host theme's slide-out
            // on every ROM; kill the pending transition explicitly so
            // host -> shell -> clone is one direct switch.
            @Suppress("DEPRECATION")
            requireActivity().overridePendingTransition(0, 0)
        } catch (e: Exception) {
            Log.e(TAG, "Error launching independent app: ${e.message}")
            toast(R.string.start_fail)
        }
    }

    /** System uninstall for the independent package; record cleanup
     *  happens in independentUninstallResult once it is really gone. */
    private fun uninstallIndependent(data: AppInfo) {
        try {
            pendingIndependentUninstall = IndependentStore.Instance(
                spaceId, data.packageName, data.independentInstance
            )
            val intent = Intent(
                Intent.ACTION_DELETE,
                Uri.parse("package:${independentPackageName(data)}")
            )
            independentUninstallResult.launch(intent)
        } catch (e: Exception) {
            pendingIndependentUninstall = null
            Log.e(TAG, "Error starting system uninstall: ${e.message}")
            toast(R.string.uninstall_fail)
        }
    }

    private fun versionLabel(versionName: String?, versionCode: Long): String =
        versionName?.takeIf { it.isNotBlank() } ?: versionCode.toString()

    /**
     * Original app moved ahead of the independent copy: offer a repackage
     * update. Same package name + same signature, so the system installer
     * replaces the copy in place and its data is preserved.
     */
    private fun confirmUpdateIndependent(data: AppInfo) {
        val updateInfo = try {
            IndependentStore.updateInfo(
                requireContext(), spaceId, data.packageName, data.independentInstance
            )
        } catch (e: Exception) {
            Log.w(TAG, "updateInfo failed for ${data.packageName}: ${e.message}")
            null
        }
        if (updateInfo?.hasUpdate != true) {
            toast(R.string.independent_update_none)
            refreshApps()
            return
        }
        MaterialDialog(requireContext()).show {
            title(res = R.string.independent_update_title)
            message(
                text = getString(
                    R.string.independent_update_message,
                    data.name,
                    versionLabel(
                        updateInfo.independentVersionName,
                        updateInfo.independentVersionCode
                    ),
                    versionLabel(
                        updateInfo.originalVersionName,
                        updateInfo.originalVersionCode ?: 0L
                    )
                )
            )
            positiveButton(res = R.string.independent_update_action) {
                updateIndependent(data)
            }
            negativeButton(res = R.string.cancel)
        }
    }

    private fun updateIndependent(data: AppInfo) {
        val ctx = context ?: return
        if (IndependentInstaller.isRunning()) {
            toast(R.string.independent_install_in_progress)
            return
        }
        val appContext = ctx.applicationContext
        showShellProgress(
            5, IndependentInstaller.Stage.PREPARE
        )
        val started = IndependentInstaller.install(
            ctx, spaceId, data.packageName, data.independentInstance,
            successMessageRes = R.string.independent_update_done,
            onProgress = { percent, stage ->
                showShellProgress(percent, stage)
            }
        ) { ok, msg ->
            // Do not drop the result if this fragment was recreated
            // (rotation): MainActivity rebinds via attach() in
            // onResume, and this fallback still toasts through the
            // application context. Failure msg carries the reason.
            hideLoading()
            appContext.toast(
                if (ok) appContext.getString(R.string.independent_update_done)
                else msg.takeIf { it.isNotBlank() }
                    ?: appContext.getString(R.string.independent_install_failed)
            )
            if (ok && isAdded) {
                refreshApps()
                scanUser()
            }
        }
        if (!started) {
            hideLoading()
            toast(R.string.independent_install_in_progress)
        }
    }

    /** Reload this space's cards (virtual + independent). */
    fun refreshApps() {
        try {
            if (!this::viewModel.isInitialized) return
            viewModel.getInstalledApps(userID)
        } catch (e: Exception) {
            Log.e(TAG, "Error refreshing apps: ${e.message}")
        }
    }

    fun setSearchQuery(query: String) {
        val trimmed = query.trim()
        if (searchQuery == trimmed) return
        searchQuery = trimmed
        if (this::touchCallBack.isInitialized) {
            touchCallBack.dragEnabled = searchQuery.isBlank()
        }
        applyFilter()
    }

    private fun applyFilter() {
        if (!this::mAdapter.isInitialized || view == null) return
        val filtered = if (searchQuery.isBlank()) {
            allItems
        } else {
            allItems.filter { item ->
                item.packageName != AppsAdapter.GMS_GROUP_PACKAGE && (
                    item.name?.contains(searchQuery, ignoreCase = true) == true ||
                        item.packageName.contains(searchQuery, ignoreCase = true)
                    )
            }
        }
        mAdapter.setItems(filtered)
        refreshRunningDots()
        if (filtered.isEmpty()) {
            viewBinding.stateView.showEmpty()
        } else {
            viewBinding.stateView.showContent()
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
            runningHandler.removeCallbacks(runningPoll)
            runningHandler.post(runningPoll)
        } catch (e: Exception) {
            Log.e(TAG, "Error in onStart: ${e.message}")
        }
    }

    override fun onResume() {
        super.onResume()
        // Returning from a clone: it is background-running now, so
        // its green dot must show immediately, not at the next poll.
        refreshRunningDots()
    }

    /**
     * Recompute which clones are alive and toggle their green
     * dots in place. Virtual clones: the guest pid registry
     * (CloneLog) is the host-side truth -- CloneSpaceCore.
     * isRunningApplication reads the process map of whichever
     * process calls it, which is empty in the host main process.
     * Shells: non-waking provider probe (see ShellLogs). Runs off
     * the main thread (pid files + binder probe); only visible
     * rows are touched, no list rebind, so icons never flicker.
     */
    private fun refreshRunningDots() {
        if (!this::mAdapter.isInitialized ||
            !this::appsAdapter.isInitialized || runningCheckInFlight
        ) return
        val items = try {
            mAdapter.getItems().toList()
        } catch (e: Exception) {
            return
        }
        if (items.isEmpty()) return
        val ctx = context?.applicationContext ?: return
        val space = spaceId
        runningCheckInFlight = true
        Thread {
            val keys = mutableSetOf<String>()
            for (item in items) {
                if (item.packageName == AppsAdapter.GMS_GROUP_PACKAGE) continue
                val running = try {
                    if (item.isIndependentInstall) {
                        com.silospace.app.view.log.ShellLogs
                            .isShellProcessAlive(
                                ctx,
                                IndependentStore.independentPackageName(
                                    space, item.packageName,
                                    item.independentInstance
                                )
                            )
                    } else {
                        com.silospace.engine.core.log.CloneLog
                            .getLivePids(space, item.packageName)
                            .any { isGuestSlotPid(it) }
                    }
                } catch (e: Exception) {
                    false
                }
                if (running) keys += AppsAdapter.runningKey(item)
            }
            runningHandler.post {
                runningCheckInFlight = false
                if (!isAdded || view == null) return@post
                if (!appsAdapter.setRunningKeys(keys)) return@post
                // Re-read order: a drag-reorder or install during
                // the check must not land dots on the wrong entry.
                val current = try {
                    mAdapter.getItems()
                } catch (e: Exception) {
                    return@post
                }
                val recycler = viewBinding.recyclerView
                for (i in 0 until recycler.childCount) {
                    val child = recycler.getChildAt(i)
                    val pos = recycler.getChildAdapterPosition(child)
                    if (pos == RecyclerView.NO_POSITION ||
                        pos >= current.size
                    ) continue
                    child.findViewById<View>(R.id.runningDot)?.visibility =
                        if (appsAdapter.isRunning(current[pos])) {
                            View.VISIBLE
                        } else {
                            View.GONE
                        }
                }
            }
        }.start()
    }

    /**
     * A registered pid only counts while it is still a guest slot
     * process (host:p0..p49). /proc existence alone would keep the
     * dot green forever if the pid got reused by a long-lived
     * process after the clone died.
     */
    private fun isGuestSlotPid(pid: Int): Boolean = try {
        val cmdline = java.io.File("/proc/$pid/cmdline")
            .readBytes().takeWhile { it != 0.toByte() }
            .toByteArray().toString(Charsets.UTF_8)
        cmdline.matches(Regex(".*:p\\d+"))
    } catch (e: Exception) {
        false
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
            
            if (searchQuery.isBlank()) {
                allItems = items.toList()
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
        if (actionSheet?.isShowing == true) return
        val ctx = requireContext()
        val sheet = BottomSheetDialog(ctx)
        val content = layoutInflater.inflate(R.layout.layout_app_actions, null)
        content.findViewById<ImageView>(R.id.sheetIcon).also {
            AppsAdapter.bindUniformIcon(it, data.icon, 13f)
        }
        content.findViewById<TextView>(R.id.sheetName).text = data.name

        // Header status pills: mode + live running badge + app version
        val isShell = isIndependent(data)
        val modePill = content.findViewById<TextView>(R.id.sheetModePill)
        if (isShell) {
            modePill.setText(R.string.independent_badge)
            modePill.setBackgroundResource(R.drawable.bg_badge_shell)
            modePill.setTextColor(androidx.core.content.ContextCompat.getColor(ctx, R.color.white))
        } else {
            modePill.setText(R.string.virtual_badge)
            modePill.setBackgroundResource(R.drawable.bg_badge_virtual)
            modePill.setTextColor(androidx.core.content.ContextCompat.getColor(ctx, R.color.brand_indigo))
        }
        content.findViewById<View>(R.id.sheetRunningPill).visibility =
            if (appsAdapter.isRunning(data)) View.VISIBLE else View.GONE

        val versionText = try {
            val targetPkg = if (isShell) independentPackageName(data) else data.packageName
            ctx.packageManager.getPackageInfo(targetPkg, 0).versionName
        } catch (_: Throwable) {
            try {
                CloneSpaceCore.getPackageManager().getPackageInfo(data.packageName, 0).versionName
            } catch (_: Throwable) {
                null
            }
        }
        content.findViewById<TextView>(R.id.sheetVersion).apply {
            if (!versionText.isNullOrBlank()) {
                text = getString(R.string.sheet_version_fmt, versionText)
                visibility = View.VISIBLE
            } else {
                visibility = View.GONE
            }
        }

        // Log entry is developer-only: hidden unless the developer
        // options switch is on (default off).
        val logEntryEnabled = PreferenceManager
            .getDefaultSharedPreferences(ctx)
            .getBoolean("log_entry_enable", false)
        if (!logEntryEnabled) {
            content.findViewById<View>(R.id.actionLog).visibility = View.GONE
            content.findViewById<View>(R.id.dividerBeforeLog).visibility = View.GONE
        }

        if (isShell) {
            // Independent shells run the full engine under their own
            // uid; hide virtual-space-only groups cleanly so no empty
            // cards or orphan dividers remain.
            content.findViewById<View>(R.id.actionStop).visibility = View.GONE
            content.findViewById<View>(R.id.actionRestart).visibility = View.GONE
            content.findViewById<View>(R.id.cardRepair).visibility = View.GONE
            content.findViewById<View>(R.id.cardPrivacy).visibility = View.GONE
            content.findViewById<View>(R.id.actionCustomize).visibility = View.GONE
            content.findViewById<View>(R.id.dividerAfterCustomize).visibility = View.GONE
            content.findViewById<View>(R.id.actionShortcut).visibility = View.GONE
            content.findViewById<View>(R.id.dividerBeforeLog).visibility = View.GONE
            if (!logEntryEnabled) {
                content.findViewById<View>(R.id.cardTools).visibility = View.GONE
            }
            content.findViewById<View>(R.id.cardPolicies).visibility = View.GONE
            content.findViewById<View>(R.id.actionClear).visibility = View.GONE
            content.findViewById<View>(R.id.dividerClearRemove).visibility = View.GONE
            val updateInfo = try {
                IndependentStore.updateInfo(
                    ctx, spaceId, data.packageName, data.independentInstance
                )
            } catch (e: Exception) {
                Log.w(TAG, "updateInfo failed for ${data.packageName}: ${e.message}")
                null
            }
            if (updateInfo?.hasUpdate == true) {
                content.findViewById<View>(R.id.actionUpdateIndependent)
                    .visibility = View.VISIBLE
                content.findViewById<TextView>(R.id.actionUpdateLabel)
                    .text = getString(
                        R.string.independent_update_action_versions,
                        versionLabel(
                            updateInfo.independentVersionName,
                            updateInfo.independentVersionCode
                        ),
                        versionLabel(
                            updateInfo.originalVersionName,
                            updateInfo.originalVersionCode ?: 0L
                        )
                    )
            }
        }

        content.findViewById<View>(R.id.actionOpen).setOnClickListener {
            sheet.dismiss()
            openCloneCard(data)
        }
        content.findViewById<View>(R.id.actionUpdateIndependent).setOnClickListener {
            sheet.dismiss()
            confirmUpdateIndependent(data)
        }
        content.findViewById<View>(R.id.actionCustomize).setOnClickListener {
            sheet.dismiss()
            showCustomizeDialog(data)
        }

        val hasCustomProfile = try {
            CloneSpaceCore.get().hasAppDeviceProfile(userID, data.packageName)
        } catch (_: Throwable) {
            false
        }
        val activeModel = try {
            val p = CloneSpaceCore.get().getDeviceProfile(userID, data.packageName)
            listOfNotNull(p?.brand?.takeIf { it.isNotBlank() }, p?.model?.takeIf { it.isNotBlank() })
                .joinToString(" ")
        } catch (_: Throwable) {
            ""
        }
        val baseProfileBadge = getString(
            if (hasCustomProfile) R.string.device_profile_badge_custom
            else R.string.device_profile_badge_inherited
        )
        content.findViewById<TextView>(R.id.deviceProfileBadge).text =
            if (activeModel.isNotBlank()) "$baseProfileBadge · $activeModel" else baseProfileBadge
        content.findViewById<View>(R.id.actionDeviceProfile).setOnClickListener {
            sheet.dismiss()
            DeviceProfileEditorActivity.startForApp(ctx, userID, data.packageName, data.name)
        }

        content.findViewById<View>(R.id.actionLocation).setOnClickListener {
            sheet.dismiss()
            com.silospace.app.view.fake.FakeManagerActivity.start(
                ctx, userID, data.packageName, data.name
            )
        }

        if (!isShell) {
            val permBadge = content.findViewById<TextView>(R.id.permissionsBadge)
            val summary = try {
                VirtualPermissionManager.getPermissionSummary(userID, data.packageName)
            } catch (_: Throwable) {
                intArrayOf(0, 0)
            }
            val grantedCount = summary.getOrElse(0) { 0 }
            val totalCount = summary.getOrElse(1) { 0 }
            permBadge.text = when {
                totalCount <= 0 -> getString(R.string.app_permissions_badge_none)
                grantedCount == totalCount -> getString(R.string.app_permissions_badge_all, totalCount)
                else -> getString(
                    R.string.app_permissions_badge_partial,
                    grantedCount,
                    totalCount,
                    totalCount - grantedCount
                )
            }
            content.findViewById<View>(R.id.actionPermissions).setOnClickListener {
                sheet.dismiss()
                showPermissionsDialog(data)
            }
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
        content.findViewById<View>(R.id.actionRestart).setOnClickListener {
            sheet.dismiss()
            restartApk(data)
        }
        content.findViewById<View>(R.id.actionLog).setOnClickListener {
            sheet.dismiss()
            com.silospace.app.view.log.LogSessionsActivity.start(
                ctx, userID, data.packageName, data.name,
                if (isShell) independentPackageName(data) else ""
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

        val switchHideVpn = content.findViewById<SwitchCompat>(R.id.switchHideVpn)
        switchHideVpn.isChecked = AppPolicyManager.isHideVpnEnabled(userID, data.packageName)
        switchHideVpn.setOnCheckedChangeListener { _, isChecked ->
            AppPolicyManager.setHideVpnEnabled(userID, data.packageName, isChecked)
            toast(
                getString(
                    if (isChecked) R.string.policy_hide_vpn_on
                    else R.string.policy_hide_vpn_off,
                    data.name
                )
            )
        }
        content.findViewById<View>(R.id.rowHideVpn).setOnClickListener {
            switchHideVpn.isChecked = !switchHideVpn.isChecked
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

    private fun showPermissionsDialog(data: AppInfo) {
        val ctx = context ?: return
        val entries = try {
            VirtualPermissionManager.getAppDangerousPermissions(userID, data.packageName)
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to load virtual permissions: ${t.message}")
            emptyList()
        }
        if (entries.isEmpty()) {
            MaterialAlertDialogBuilder(ctx)
                .setTitle(getString(R.string.app_permissions_title, data.name))
                .setMessage(R.string.app_permissions_empty)
                .setPositiveButton(R.string.ok, null)
                .show()
            return
        }

        val density = resources.displayMetrics.density
        fun dp(v: Int): Int = (v * density).toInt()

        val primaryText = ContextCompat.getColor(ctx, R.color.primary_text)
        val secondaryText = ContextCompat.getColor(ctx, R.color.secondary_text)
        val accentColor = ContextCompat.getColor(ctx, R.color.brand_indigo)
        val strokeColor = ContextCompat.getColor(ctx, R.color.card_stroke)
        val hostPm = ctx.packageManager

        val container = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), dp(4))
        }

        val hintView = TextView(ctx).apply {
            text = getString(R.string.app_permissions_hint)
            setTextColor(secondaryText)
            textSize = 12.5f
            setPadding(0, 0, 0, dp(10))
        }
        container.addView(hintView)

        val switches = mutableListOf<Pair<String, SwitchCompat>>()
        var lastGroup: String? = null

        for (entry in entries) {
            if (entry.group != lastGroup) {
                lastGroup = entry.group
                val groupHeader = TextView(ctx).apply {
                    text = permissionGroupTitle(entry.group)
                    setTextColor(accentColor)
                    textSize = 12.5f
                    setTypeface(typeface, android.graphics.Typeface.BOLD)
                    setPadding(0, dp(10), 0, dp(4))
                }
                container.addView(groupHeader)
            } else {
                val divider = View(ctx).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        dp(1)
                    )
                    setBackgroundColor(strokeColor)
                }
                container.addView(divider)
            }

            val permTitle = try {
                val info = hostPm.getPermissionInfo(entry.permission, 0)
                val label = info.loadLabel(hostPm)?.toString()?.trim()
                if (!label.isNullOrEmpty() && !label.startsWith("android.permission.")) {
                    label.replaceFirstChar { ch ->
                        if (ch.isLowerCase()) ch.titlecase(Locale.getDefault()) else ch.toString()
                    }
                } else {
                    VirtualPermissionManager.formatPermissionShortName(entry.permission)
                }
            } catch (_: Throwable) {
                VirtualPermissionManager.formatPermissionShortName(entry.permission)
            }

            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = dp(52)
                setPadding(0, dp(6), 0, dp(6))
                isClickable = true
                isFocusable = true
            }

            val labelsCol = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = dp(12)
                }
            }
            val titleTv = TextView(ctx).apply {
                text = permTitle
                setTextColor(primaryText)
                textSize = 14f
            }
            val subTv = TextView(ctx).apply {
                text = entry.permission.removePrefix("android.permission.")
                setTextColor(secondaryText)
                textSize = 11.5f
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }
            labelsCol.addView(titleTv)
            labelsCol.addView(subTv)

            val toggle = SwitchCompat(ctx).apply {
                isChecked = entry.granted
                minWidth = dp(52)
                thumbTintList = ContextCompat.getColorStateList(ctx, R.color.switch_thumb_tint)
                trackTintList = ContextCompat.getColorStateList(ctx, R.color.switch_track_tint)
                setOnCheckedChangeListener { _, isChecked ->
                    VirtualPermissionManager.setPermissionGranted(
                        userID, data.packageName, entry.permission, isChecked
                    )
                }
            }

            row.setOnClickListener {
                toggle.isChecked = !toggle.isChecked
            }
            row.addView(labelsCol)
            row.addView(toggle)
            container.addView(row)
            switches.add(entry.permission to toggle)
        }

        val scrollView = ScrollView(ctx).apply {
            addView(container)
        }

        MaterialAlertDialogBuilder(ctx)
            .setTitle(getString(R.string.app_permissions_title, data.name))
            .setView(scrollView)
            .setNeutralButton(R.string.app_permissions_reset) { _, _ ->
                VirtualPermissionManager.resetApp(userID, data.packageName)
                switches.forEach { (_, sw) -> sw.isChecked = true }
                toast(getString(R.string.app_permissions_reset_done, data.name))
            }
            .setPositiveButton(R.string.done, null)
            .show()
    }

    private fun permissionGroupTitle(group: String): String = when (group) {
        VirtualPermissionManager.GROUP_CAMERA -> getString(R.string.perm_group_camera)
        VirtualPermissionManager.GROUP_MICROPHONE -> getString(R.string.perm_group_microphone)
        VirtualPermissionManager.GROUP_LOCATION -> getString(R.string.perm_group_location)
        VirtualPermissionManager.GROUP_STORAGE -> getString(R.string.perm_group_storage)
        VirtualPermissionManager.GROUP_NOTIFICATIONS -> getString(R.string.perm_group_notifications)
        VirtualPermissionManager.GROUP_CONTACTS -> getString(R.string.perm_group_contacts)
        VirtualPermissionManager.GROUP_PHONE -> getString(R.string.perm_group_phone)
        VirtualPermissionManager.GROUP_SMS -> getString(R.string.perm_group_sms)
        VirtualPermissionManager.GROUP_NEARBY -> getString(R.string.perm_group_nearby)
        VirtualPermissionManager.GROUP_SENSORS -> getString(R.string.perm_group_sensors)
        VirtualPermissionManager.GROUP_CALENDAR -> getString(R.string.perm_group_calendar)
        else -> group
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
                    com.silospace.engine.core.GmsCore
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
                        // Virtual clones first, then this space's
                        // independent installs, GMS group tile always
                        // last (only when GMS is installed in this
                        // space). Adding clones lives on the
                        // section-header button in MainActivity.
                        val independent = independentApps()
                        val items = mutableListOf<AppInfo>()
                        items.addAll(it)
                        items.addAll(independent)
                        gmsGroupTile()?.let { tile -> items.add(tile) }
                        allItems = items
                        (requireActivity() as? MainActivity)
                            ?.onSpaceCloneCount(spaceId, it.size + independent.size)
                        applyFilter()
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
                                // Independent cards are not part of the
                                // virtual clone order.
                                it.packageName != AppsAdapter.GMS_GROUP_PACKAGE &&
                                    !isIndependent(it)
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
            runningHandler.removeCallbacks(runningPoll)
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
                        if (isIndependent(info)) {
                            uninstallIndependent(info)
                        } else {
                            showLoading()
                            viewModel.unInstall(info.packageName, userID)
                        }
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
                        refreshRunningDots()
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

    private fun restartApk(info: AppInfo) {
        thread {
            try {
                CloneSpaceCore.get().stopPackage(info.packageName, userID)
                Thread.sleep(180L)
            } catch (e: Exception) {
                Log.e(TAG, "Error restarting app (stop phase): ${e.message}")
            }
            activity?.runOnUiThread {
                if (!isAdded || view == null) return@runOnUiThread
                refreshRunningDots()
                openCloneCard(info)
            }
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

    fun installApk(source: String, cloneName: String? = null) {
        try {
            if (!this::viewModel.isInitialized) {
                viewModel = ViewModelProvider(
                    this, InjectionUtil.getAppsFactory()
                ).get(AppsViewModel::class.java)
                userID = spaceId
            }
            showLoading()
            viewModel.install(source, spaceId, cloneName)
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

    private fun showShellProgress(
        percent: Int, stage: IndependentInstaller.Stage
    ) {
        try {
            (requireActivity() as? LoadingActivity)
                ?.showShellProgress(percent, stage)
        } catch (e: Exception) {
            Log.e(TAG, "Error showing progress: ${e.message}")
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
