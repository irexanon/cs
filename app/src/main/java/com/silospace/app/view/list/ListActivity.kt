package com.silospace.app.view.list

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.text.Editable
import android.text.TextWatcher
import android.view.inputmethod.InputMethodManager
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.ViewModelProvider
import androidx.recyclerview.widget.LinearLayoutManager
import cbfg.rvadapter.RVAdapter
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.silospace.app.R
import com.silospace.app.bean.InstalledAppBean
import com.silospace.app.databinding.ActivityListBinding
import com.silospace.app.util.InjectionUtil
import com.silospace.app.util.inflate
import com.silospace.app.util.showContent
import com.silospace.engine.CloneSpaceCore
import com.silospace.app.util.VirtualCloneStore
import com.silospace.app.util.independent.IndependentInstaller
import com.silospace.app.util.independent.IndependentStore
import com.silospace.app.util.showEmpty
import com.silospace.app.util.showLoading
import com.silospace.app.util.toast
import com.silospace.app.view.base.BaseActivity

class ListActivity : BaseActivity() {

    private val viewBinding: ActivityListBinding by inflate()

    private lateinit var mAdapter: RVAdapter<InstalledAppBean>

    private lateinit var viewModel: ListViewModel

    private var appList: List<InstalledAppBean> = ArrayList()

    private var batchMode: Boolean = false
    private val selectedPackages = LinkedHashSet<String>()
    private var createSheet: BottomSheetDialog? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(viewBinding.root)

        initToolbar(viewBinding.toolbarLayout.toolbar, R.string.clone_add, true)

        mAdapter =
                RVAdapter<InstalledAppBean>(this, ListAdapter(selectedPackages) { batchMode })
                        .bind(viewBinding.recyclerView)
                        .setItemClickListener { _, item, _ ->
                            if (batchMode) {
                                toggleSelection(item.packageName)
                            } else {
                                showCreateCloneDialog(item.packageName, item.name, item.icon, allowIndependent = true)
                            }
                        }
                        .setItemLongClickListener { _, item, _ ->
                            if (!batchMode) {
                                setBatchMode(true)
                            }
                            toggleSelection(item.packageName)
                            true
                        }

        viewBinding.recyclerView.layoutManager = LinearLayoutManager(this)

        viewBinding.batchClearBtn.setOnClickListener {
            selectedPackages.clear()
            updateBatchBar()
            mAdapter.notifyDataSetChanged()
        }
        viewBinding.batchCloneBtn.setOnClickListener {
            if (selectedPackages.isNotEmpty()) {
                finishWithBatchResult(ArrayList(selectedPackages))
            }
        }

        initSearchView()
        initViewModel()
    }

    private fun setBatchMode(enabled: Boolean) {
        batchMode = enabled
        if (!enabled) {
            selectedPackages.clear()
        }
        invalidateOptionsMenu()
        updateBatchBar()
        mAdapter.notifyDataSetChanged()
    }

    private fun toggleSelection(packageName: String) {
        if (!selectedPackages.add(packageName)) {
            selectedPackages.remove(packageName)
        }
        updateBatchBar()
        mAdapter.notifyDataSetChanged()
    }

    private fun updateBatchBar() {
        viewBinding.batchBar.visibility = if (batchMode) android.view.View.VISIBLE else android.view.View.GONE
        val count = selectedPackages.size
        viewBinding.batchCountText.text = getString(R.string.batch_selected_count, count)
        viewBinding.batchCloneBtn.isEnabled = count > 0
        viewBinding.batchCloneBtn.alpha = if (count > 0) 1f else 0.45f
    }

    private fun initSearchView() {
        viewBinding.searchView.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                filterApp(s?.toString().orEmpty())
            }
            override fun afterTextChanged(s: Editable?) {}
        })
    }

    private fun initViewModel() {
        viewModel =
                ViewModelProvider(this, InjectionUtil.getListFactory())
                        .get(ListViewModel::class.java)
        val userID = intent.getIntExtra("userID", 0)
        setNavTitle(viewBinding.toolbarLayout.toolbar, R.string.clone_add)
        viewBinding.stateView.showLoading()

        viewModel.loadingLiveData.observe(this) {
            // Only the apps observer decides the final state; hiding the
            // overlay here would also hide the empty state on empty results.
            if (it) {
                viewBinding.stateView.showLoading()
            }
        }

        viewModel.appsLiveData.observe(this) {
            if (it != null) {
                this.appList = it
                // The repository posts the cache first, then the refreshed
                // list; keep the current query instead of clearing it.
                filterApp(viewBinding.searchView.text?.toString().orEmpty())
                if (it.isNotEmpty()) {
                    viewBinding.stateView.showContent()
                } else {
                    viewBinding.stateView.showEmpty()
                }
            }
        }
        viewModel.getInstallAppList(userID)
    }

    private fun filterApp(newText: String) {
        // No early return on empty: a refreshed empty list must clear
        // stale rows instead of leaving them on screen.
        val newList =
                this.appList.filter {
                    it.name.contains(newText, true) or it.packageName.contains(newText, true)
                }
        mAdapter.setItems(newList)
    }

    private val openDocumentedResult =
            registerForActivityResult(ActivityResultContracts.GetContent()) {
                // Picking an APK file has no original package to repackage,
                // so it always stays on the virtualized path. Its label is
                // unknown here, so the name field starts empty (optional).
                it?.run { showCreateCloneDialog(it.toString(), "", null, allowIndependent = false) }
            }

    /**
     * Create-clone sheet: custom name and mode choice in one place.
     * Tapping an app goes straight here — no intermediate prompt.
     * Virtualized is preselected; independent is the fallback for
     * apps that need a real shell install. APK files have no
     * original package to shell, so independent is disabled there.
     * Name uniqueness inside the space is enforced by the caller
     * (same name gets an automatic number suffix).
     */
    private fun showCreateCloneDialog(
        source: String,
        defaultName: String,
        icon: android.graphics.drawable.Drawable?,
        allowIndependent: Boolean
    ) {
        if (createSheet?.isShowing == true) return
        val sheet = BottomSheetDialog(this)
        val content = layoutInflater.inflate(R.layout.dialog_create_clone, null)
        content.findViewById<android.widget.ImageView>(R.id.createIcon).also {
            com.silospace.app.view.apps.AppsAdapter
                .bindUniformIcon(it, icon, 11f)
        }
        content.findViewById<android.widget.TextView>(R.id.createTitle).text =
            if (defaultName.isNotEmpty()) {
                getString(R.string.clone_mode_title, defaultName)
            } else {
                getString(R.string.clone_name_title)
            }
        val nameInput =
            content.findViewById<android.widget.EditText>(R.id.createNameInput)
        nameInput.setText(defaultName)
        nameInput.setSelection(nameInput.text.length)

        var mode = MODE_VIRTUAL
        var cloneCount = 1
        val virtualCard = content.findViewById<android.view.View>(R.id.modeVirtualCard)
        val independentCard =
            content.findViewById<android.view.View>(R.id.modeIndependentCard)
        val virtualCheck =
            content.findViewById<android.view.View>(R.id.modeVirtualCheck)
        val independentCheck =
            content.findViewById<android.view.View>(R.id.modeIndependentCheck)
        val countRow = content.findViewById<android.view.View>(R.id.cloneCountRow)
        val btnMinus = content.findViewById<android.view.View>(R.id.btnCountMinus)
        val btnPlus = content.findViewById<android.view.View>(R.id.btnCountPlus)
        val countText = content.findViewById<android.widget.TextView>(R.id.cloneCountValue)

        fun renderCount() {
            countText.text = cloneCount.toString()
            btnMinus.alpha = if (cloneCount > 1) 1f else 0.4f
            btnPlus.alpha = if (cloneCount < MAX_CLONE_COUNT) 1f else 0.4f
        }
        btnMinus.setOnClickListener {
            if (cloneCount > 1) {
                cloneCount--
                renderCount()
            }
        }
        btnPlus.setOnClickListener {
            if (cloneCount < MAX_CLONE_COUNT) {
                cloneCount++
                renderCount()
            }
        }

        fun renderMode() {
            val virtual = mode == MODE_VIRTUAL
            virtualCard.setBackgroundResource(
                if (virtual) R.drawable.bg_mode_card_selected
                else R.drawable.bg_mode_card
            )
            independentCard.setBackgroundResource(
                if (virtual) R.drawable.bg_mode_card
                else R.drawable.bg_mode_card_selected
            )
            virtualCheck.visibility =
                if (virtual) android.view.View.VISIBLE else android.view.View.INVISIBLE
            independentCheck.visibility =
                if (virtual) android.view.View.INVISIBLE else android.view.View.VISIBLE
            countRow.visibility =
                if (virtual) android.view.View.VISIBLE else android.view.View.GONE
            if (!virtual) {
                cloneCount = 1
                renderCount()
            }
        }
        virtualCard.setOnClickListener { mode = MODE_VIRTUAL; renderMode() }
        if (allowIndependent) {
            independentCard.setOnClickListener {
                mode = MODE_INDEPENDENT; renderMode()
            }
        } else {
            independentCard.alpha = 0.45f
            independentCard.isClickable = false
            independentCard.isFocusable = false
            // Say why it is greyed out instead of leaving a dead card.
            content.findViewById<android.widget.TextView>(
                R.id.modeIndependentDesc
            ).setText(R.string.clone_mode_independent_apk_unavailable)
        }
        renderCount()
        renderMode()

        content.findViewById<android.view.View>(R.id.createCancel)
            .setOnClickListener { sheet.dismiss() }
        content.findViewById<android.view.View>(R.id.createConfirm)
            .setOnClickListener {
                // Check mode conflicts / a running independent install
                // here, while the sheet (and the typed name) is still
                // up, instead of after this activity finishes.
                if (allowIndependent && modeConflict(source, mode)) {
                    return@setOnClickListener
                }
                if (mode == MODE_INDEPENDENT &&
                    IndependentInstaller.isRunning()
                ) {
                    toast(R.string.independent_install_in_progress)
                    return@setOnClickListener
                }
                val name = nameInput.text.toString().trim()
                    .ifEmpty { defaultName }
                val finalCount = if (mode == MODE_VIRTUAL) cloneCount else 1
                sheet.dismiss()
                finishWithResult(source, mode, name, finalCount)
            }
        sheet.setContentView(content)
        sheet.setOnShowListener {
            (content.parent as? android.view.View)
                ?.setBackgroundColor(android.graphics.Color.TRANSPARENT)
        }
        sheet.setOnDismissListener {
            if (createSheet === sheet) createSheet = null
        }
        createSheet = sheet
        sheet.show()
    }

    /**
     * One mode per app per space (same rule MainActivity enforces on
     * the result, kept there as a backstop). Toasts and returns true
     * when the picked mode conflicts with an existing clone.
     */
    private fun modeConflict(source: String, mode: String): Boolean {
        val userId = intent.getIntExtra("userID", 0)
        val hasIndependent = try {
            IndependentStore.isIndependent(this, userId, source)
        } catch (e: Exception) { false }
        val hasVirtual = try {
            VirtualCloneStore.countVirtualClones(this, userId, source) > 0
        } catch (e: Exception) { false }
        return when {
            mode == MODE_INDEPENDENT && hasVirtual -> {
                toast(R.string.clone_mode_conflict_virtual); true
            }
            mode != MODE_INDEPENDENT && hasIndependent -> {
                toast(R.string.clone_mode_conflict_independent); true
            }
            else -> false
        }
    }

    private fun finishWithResult(source: String, mode: String, cloneName: String, count: Int = 1) {
        intent.putExtra("source", source)
        intent.putExtra(EXTRA_MODE, mode)
        intent.putExtra(EXTRA_NAME, cloneName)
        intent.putExtra(EXTRA_COUNT, count)
        setResult(Activity.RESULT_OK, intent)
        hideKeyboard()
        finish()
    }

    private fun finishWithBatchResult(sources: ArrayList<String>) {
        intent.putStringArrayListExtra(EXTRA_SOURCES, sources)
        setResult(Activity.RESULT_OK, intent)
        hideKeyboard()
        finish()
    }

    private fun hideKeyboard() {
        val imm: InputMethodManager = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
        window.peekDecorView()?.run { imm.hideSoftInputFromWindow(windowToken, 0) }
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            R.id.list_multi_select -> {
                setBatchMode(!batchMode)
                return true
            }
            R.id.list_choose -> {
                openDocumentedResult.launch("application/vnd.android.package-archive")
                return true
            }
            android.R.id.home -> {
                if (batchMode) {
                    setBatchMode(false)
                } else {
                    finish()
                }
                return true
            }
        }
        return super.onOptionsItemSelected(item)
    }

    override fun onCreateOptionsMenu(menu: Menu?): Boolean {
        menuInflater.inflate(R.menu.menu_list, menu)
        menu?.findItem(R.id.list_multi_select)?.setTitle(
            if (batchMode) R.string.cancel else R.string.batch_select
        )
        return true
    }


    companion object {
        const val EXTRA_SOURCES = "sources"
        /** Result extra: which clone mode the user picked. */
        const val EXTRA_MODE = "mode"
        /** Result extra: user-chosen clone name (may be blank for APK files). */
        const val EXTRA_NAME = "cloneName"
        /** Result extra: how many virtual clones to create (1..20). */
        const val EXTRA_COUNT = "cloneCount"
        const val MAX_CLONE_COUNT = 20
        const val MODE_VIRTUAL = "virtual"
        const val MODE_INDEPENDENT = "independent"

        fun start(context: Context) {
            val intent = Intent(context, ListActivity::class.java)
            context.startActivity(intent)
        }
    }
}
