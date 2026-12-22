package com.aiyakuaile.clonespace.view.list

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
import com.aiyakuaile.clonespace.R
import com.aiyakuaile.clonespace.bean.InstalledAppBean
import com.aiyakuaile.clonespace.databinding.ActivityListBinding
import com.aiyakuaile.clonespace.util.InjectionUtil
import com.aiyakuaile.clonespace.util.inflate
import com.aiyakuaile.clonespace.util.showContent
import com.aiyakuaile.clonespace.util.showEmpty
import com.aiyakuaile.clonespace.util.showLoading
import com.aiyakuaile.clonespace.view.base.BaseActivity

class ListActivity : BaseActivity() {

    private val viewBinding: ActivityListBinding by inflate()

    private lateinit var mAdapter: RVAdapter<InstalledAppBean>

    private lateinit var viewModel: ListViewModel

    private var appList: List<InstalledAppBean> = ArrayList()

    private var batchMode: Boolean = false
    private val selectedPackages = LinkedHashSet<String>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(viewBinding.root)

        initToolbar(viewBinding.toolbarLayout.toolbar, R.string.installed_app, true)

        mAdapter =
                RVAdapter<InstalledAppBean>(this, ListAdapter(selectedPackages) { batchMode })
                        .bind(viewBinding.recyclerView)
                        .setItemClickListener { _, item, _ ->
                            if (batchMode) {
                                toggleSelection(item.packageName)
                            } else {
                                finishWithResult(item.packageName)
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
        viewBinding.toolbarLayout.toolbar.setTitle(R.string.installed_app)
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
                it?.run { finishWithResult(it.toString()) }
            }

    private fun finishWithResult(source: String) {
        intent.putExtra("source", source)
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

        fun start(context: Context) {
            val intent = Intent(context, ListActivity::class.java)
            context.startActivity(intent)
        }
    }
}
