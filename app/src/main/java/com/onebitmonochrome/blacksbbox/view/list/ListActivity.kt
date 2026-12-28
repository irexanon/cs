package com.onebitmonochrome.blacksbbox.view.list

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updateLayoutParams
import androidx.lifecycle.ViewModelProvider
import androidx.recyclerview.widget.LinearLayoutManager
import cbfg.rvadapter.RVAdapter
import com.ferfalk.simplesearchview.SimpleSearchView
import com.onebitmonochrome.blacksbbox.R
import com.onebitmonochrome.blacksbbox.bean.InstalledAppBean
import com.onebitmonochrome.blacksbbox.databinding.ActivityListBinding
import com.onebitmonochrome.blacksbbox.util.ExpressiveMotion
import com.onebitmonochrome.blacksbbox.util.InjectionUtil
import com.onebitmonochrome.blacksbbox.util.inflate
import com.onebitmonochrome.blacksbbox.view.base.BaseActivity
import com.onebitmonochrome.blacksbbox.view.clone.CloneSetupActivity

class ListActivity : BaseActivity() {

    private val viewBinding: ActivityListBinding by inflate()
    private lateinit var mAdapter: RVAdapter<InstalledAppBean>
    private lateinit var viewModel: ListViewModel
    private var appList: List<InstalledAppBean> = ArrayList()
    private val selectedPackages = LinkedHashSet<String>()
    private var includeSystem = false

    private val hotOrder = listOf(
        "com.whatsapp.w4b",
        "org.telegram.messenger",
        "com.whatsapp",
        "jp.naver.line.android",
        "com.discord",
        "com.instagram.android",
        "com.snapchat.android",
        "com.twitter.android",
        "com.android.chrome",
        "com.zhiliaoapp.musically",
        "com.ss.android.ugc.trill",
        "com.facebook.katana",
        "com.facebook.orca",
        "com.noyesrun.meeff.kr",
        "com.vkontakte.android"
    )

    private val customCloneLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == Activity.RESULT_OK && result.data != null) {
                val d = result.data!!
                val pkg = d.getStringExtra(CloneSetupActivity.EXTRA_PACKAGE_NAME) ?: return@registerForActivityResult
                val out = Intent().apply {
                    putExtra("source", pkg)
                    putExtra(CloneSetupActivity.EXTRA_CUSTOM_NAME, d.getStringExtra(CloneSetupActivity.EXTRA_CUSTOM_NAME))
                    putExtra(CloneSetupActivity.EXTRA_CUSTOM_ICON_URI, d.getStringExtra(CloneSetupActivity.EXTRA_CUSTOM_ICON_URI))
                    putExtra(CloneSetupActivity.EXTRA_DEVICE_PRESET_INDEX, d.getIntExtra(CloneSetupActivity.EXTRA_DEVICE_PRESET_INDEX, -1))
                    putExtra(CloneSetupActivity.EXTRA_OPEN_LOCATION_AFTER, d.getBooleanExtra(CloneSetupActivity.EXTRA_OPEN_LOCATION_AFTER, false))
                }
                setResult(Activity.RESULT_OK, out)
                hideKeyboard()
                finish()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(viewBinding.root)
        initToolbar(viewBinding.toolbarLayout.toolbar, R.string.clone_picker_title, true)
        applyBottomInsets()

        mAdapter = RVAdapter<InstalledAppBean>(
            this,
            ListAdapter(selectedPackages) { item ->
                if (selectedPackages.isNotEmpty()) {
                    toggleSelection(item.packageName)
                } else {
                    openCustomSetup(item)
                }
            }
        )
            .bind(viewBinding.recyclerView)
            .setItemClickListener { _, item, _ ->
                if (selectedPackages.isNotEmpty()) {
                    toggleSelection(item.packageName)
                } else {
                    openCustomSetup(item)
                }
            }
            .setItemLongClickListener { _, item, _ ->
                toggleSelection(item.packageName)
            }

        viewBinding.recyclerView.layoutManager = LinearLayoutManager(this)
        viewBinding.batchCloneFab.setOnClickListener { fab ->
            ExpressiveMotion.springPop(fab, downScale = 0.92f) {
                finishWithBatch(ArrayList(selectedPackages))
            }
        }

        viewBinding.switchShowAll.setOnCheckedChangeListener { _, isChecked ->
            if (includeSystem != isChecked) {
                includeSystem = isChecked
                val userID = intent.getIntExtra("userID", 0)
                viewModel.getInstallAppList(userID, includeSystem)
            }
        }

        initSearchView()
        initViewModel()
    }

    private fun openCustomSetup(item: InstalledAppBean) {
        customCloneLauncher.launch(CloneSetupActivity.intent(this, item.packageName, item.name))
    }

    private fun applyBottomInsets() {
        val baseBottom = (viewBinding.batchCloneFab.layoutParams as ViewGroup.MarginLayoutParams).bottomMargin
        ViewCompat.setOnApplyWindowInsetsListener(viewBinding.listRoot) { _, insets ->
            val nav = insets.getInsets(WindowInsetsCompat.Type.navigationBars())
            viewBinding.batchCloneFab.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                bottomMargin = baseBottom + nav.bottom
            }
            insets
        }
        ViewCompat.requestApplyInsets(viewBinding.listRoot)
    }

    private fun toggleSelection(packageName: String) {
        if (!selectedPackages.add(packageName)) {
            selectedPackages.remove(packageName)
        }
        mAdapter.notifyDataSetChanged()
        updateBatchFab()
    }

    private fun updateBatchFab() {
        val count = selectedPackages.size
        if (count > 0) {
            if (viewBinding.batchCloneFab.visibility != View.VISIBLE) {
                viewBinding.batchCloneFab.visibility = View.VISIBLE
                ExpressiveMotion.springPop(viewBinding.batchCloneFab, downScale = 0.85f)
            }
            viewBinding.batchCloneFab.text = getString(R.string.batch_clone_count, count)
        } else {
            viewBinding.batchCloneFab.visibility = View.GONE
        }
    }

    private fun initSearchView() {
        viewBinding.searchView.setOnQueryTextListener(object : SimpleSearchView.OnQueryTextListener {
            override fun onQueryTextChange(newText: String): Boolean {
                filterApp(newText)
                return true
            }

            override fun onQueryTextCleared(): Boolean = true
            override fun onQueryTextSubmit(query: String): Boolean = true
        })
    }

    private fun initViewModel() {
        viewModel = ViewModelProvider(this, InjectionUtil.getListFactory())
            .get(ListViewModel::class.java)
        val userID = intent.getIntExtra("userID", 0)
        viewModel.getInstallAppList(userID, includeSystem)

        viewModel.loadingLiveData.observe(this) {
            if (it) viewBinding.stateView.showLoading() else viewBinding.stateView.showContent()
        }

        viewModel.appsLiveData.observe(this) { list ->
            if (list != null) {
                // Sort HOT popular apps first, then clean alphabetical order (Exact Clone App Pro UX)
                this.appList = list.sortedWith(
                    compareBy<InstalledAppBean> {
                        val idx = hotOrder.indexOf(it.packageName)
                        if (idx >= 0) idx else Int.MAX_VALUE
                    }.thenBy { it.name.lowercase() }
                )
                viewBinding.searchView.setQuery("", false)
                filterApp("")
                if (list.isNotEmpty()) {
                    viewBinding.stateView.showContent()
                } else {
                    viewBinding.stateView.showEmpty()
                }
            }
        }
    }

    private fun filterApp(newText: String) {
        val q = newText.trim()
        val newList = if (q.isEmpty()) {
            this.appList
        } else {
            this.appList.filter { it.name.contains(q, true) || it.packageName.contains(q, true) }
        }
        viewBinding.hotHeader.visibility = if (q.isEmpty() && newList.isNotEmpty()) View.VISIBLE else View.GONE
        mAdapter.setItems(newList)
    }

    private val openDocumentedResult =
        registerForActivityResult(ActivityResultContracts.GetContent()) {
            it?.run {
                val raw = it.toString()
                val fixed = when {
                    raw.startsWith("/content:/") -> "content://" + raw.removePrefix("/content:/")
                    raw.startsWith("content:/") && !raw.startsWith("content://") -> "content://" + raw.removePrefix("content:/")
                    raw.startsWith("/file:/") -> "file://" + raw.removePrefix("/file:/")
                    raw.startsWith("file:/") && !raw.startsWith("file://") -> "file://" + raw.removePrefix("file:/")
                    else -> raw
                }
                finishWithResult(fixed)
            }
        }

    private fun finishWithResult(source: String) {
        intent.putExtra("source", source)
        setResult(Activity.RESULT_OK, intent)
        hideKeyboard()
        finish()
    }

    private fun finishWithBatch(sources: ArrayList<String>) {
        intent.putStringArrayListExtra(EXTRA_SOURCES, sources)
        setResult(Activity.RESULT_OK, intent)
        hideKeyboard()
        finish()
    }

    private fun hideKeyboard() {
        val imm: InputMethodManager = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
        window.peekDecorView()?.run { imm.hideSoftInputFromWindow(windowToken, 0) }
    }

    override fun onBackPressed() {
        when {
            viewBinding.searchView.isSearchOpen -> viewBinding.searchView.closeSearch()
            selectedPackages.isNotEmpty() -> {
                selectedPackages.clear()
                mAdapter.notifyDataSetChanged()
                updateBatchFab()
            }
            else -> super.onBackPressed()
        }
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_search, menu)
        val item = menu.findItem(R.id.list_search)
        viewBinding.searchView.setMenuItem(item)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == R.id.list_choose_local) {
            openDocumentedResult.launch("application/vnd.android.package-archive")
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    companion object {
        const val EXTRA_SOURCES = "sources"

        fun start(context: Context, userID: Int) {
            val intent = Intent(context, ListActivity::class.java)
            intent.putExtra("userID", userID)
            context.startActivity(intent)
        }
    }
}
