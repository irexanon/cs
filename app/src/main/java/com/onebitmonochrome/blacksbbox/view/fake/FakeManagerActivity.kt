package com.onebitmonochrome.blacksbbox.view.fake

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.Menu
import androidx.lifecycle.ViewModelProvider
import androidx.recyclerview.widget.LinearLayoutManager
import cbfg.rvadapter.RVAdapter
import com.afollestad.materialdialogs.MaterialDialog
import com.ferfalk.simplesearchview.SimpleSearchView
import com.onebitmonochrome.blacksbbox.R
import com.onebitmonochrome.blacksbbox.bean.FakeLocationBean
import com.onebitmonochrome.blacksbbox.databinding.ActivityListBinding
import com.onebitmonochrome.blacksbbox.util.InjectionUtil
import com.onebitmonochrome.blacksbbox.util.LocationMotionPrefs
import com.onebitmonochrome.blacksbbox.util.inflate
import com.onebitmonochrome.blacksbbox.util.toast
import com.onebitmonochrome.blacksbbox.view.base.BaseActivity
import top.niunaijun.blackbox.fake.frameworks.BLocationManager

class FakeManagerActivity : BaseActivity() {

    private val viewBinding: ActivityListBinding by inflate()

    private lateinit var mAdapter: RVAdapter<FakeLocationBean>
    private lateinit var viewModel: FakeLocationViewModel
    private var appList: List<FakeLocationBean> = ArrayList()
    private var targetUserId: Int = -1

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(viewBinding.root)

        targetUserId = intent.getIntExtra("userID", -1)
        initToolbar(viewBinding.toolbarLayout.toolbar, R.string.fake_location_title, true)

        mAdapter = RVAdapter<FakeLocationBean>(this, FakeLocationAdapter())
            .bind(viewBinding.recyclerView)
            .setItemClickListener { _, data, _ ->
                FollowMyLocationOverlay.startForClone(
                    this,
                    data.userID,
                    data.packageName,
                    data.name
                )
            }
            .setItemLongClickListener { _, item, position ->
                disableFakeLocation(item, position)
            }

        viewBinding.recyclerView.layoutManager = LinearLayoutManager(this)
        initSearchView()
        initViewModel()
    }

    override fun onResume() {
        super.onResume()
        loadAppList()
    }

    private fun disableFakeLocation(item: FakeLocationBean, position: Int) {
        MaterialDialog(this).show {
            title(R.string.close_fake_location)
            message(text = getString(R.string.close_app_fake_location, item.name))
            negativeButton(R.string.cancel)
            positiveButton(R.string.done) {
                BLocationManager.disableFakeLocation(item.userID, item.packageName)
                LocationMotionPrefs.clearClone(item.userID, item.packageName, this@FakeManagerActivity)
                toast(getString(R.string.close_fake_location_success, item.name))
                item.fakeLocationPattern = BLocationManager.CLOSE_MODE
                mAdapter.replaceAt(position, item)
            }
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
        viewModel = ViewModelProvider(this, InjectionUtil.getFakeLocationFactory())
            .get(FakeLocationViewModel::class.java)
        viewBinding.toolbarLayout.toolbar.setTitle(R.string.fake_location_title)

        viewModel.appsLiveData.observe(this) {
            if (it != null) {
                this.appList = it
                viewBinding.searchView.setQuery("", false)
                filterApp("")
                if (it.isNotEmpty()) {
                    viewBinding.stateView.showContent()
                } else {
                    viewBinding.stateView.showEmpty()
                }
            }
        }
    }

    private fun loadAppList() {
        viewBinding.stateView.showLoading()
        viewModel.getInstallAppList(targetUserId)
    }

    private fun filterApp(newText: String) {
        val newList = this.appList.filter {
            it.name.contains(newText, true) || it.packageName.contains(newText, true)
        }
        mAdapter.setItems(newList)
    }

    override fun onBackPressed() {
        if (viewBinding.searchView.isSearchOpen) {
            viewBinding.searchView.closeSearch()
        } else {
            super.onBackPressed()
        }
    }

    override fun onCreateOptionsMenu(menu: Menu?): Boolean {
        menuInflater.inflate(R.menu.menu_search, menu)
        val item = menu!!.findItem(R.id.list_search)
        viewBinding.searchView.setMenuItem(item)
        return true
    }

    companion object {
        fun start(context: Context, userId: Int = -1) {
            val intent = Intent(context, FakeManagerActivity::class.java)
                .putExtra("userID", userId)
            context.startActivity(intent)
        }
    }
}
