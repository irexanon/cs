package com.silospace.app.view.gms

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import androidx.preference.PreferenceManager
import androidx.recyclerview.widget.LinearLayoutManager
import cbfg.rvadapter.RVAdapter
import cbfg.rvadapter.RVHolder
import cbfg.rvadapter.RVHolderFactory
import com.silospace.app.R
import com.silospace.app.bean.AppInfo
import com.silospace.app.databinding.ActivityGmsBinding
import com.silospace.app.databinding.ItemPackageBinding
import com.silospace.engine.CloneSpaceCore
import com.silospace.engine.core.GmsCore
import com.silospace.app.util.inflate
import com.silospace.app.util.toast
import com.silospace.app.view.base.LoadingActivity
import kotlin.concurrent.thread

/**
 * Lists the Google services installed in one space (the packages behind
 * the home-grid "GMS services" group tile). Enabling/disabling GMS is a
 * per-space switch in Settings > current space, not here.
 */
class GmsServicesActivity : LoadingActivity() {

    private val viewBinding: ActivityGmsBinding by inflate()
    private lateinit var mAdapter: RVAdapter<AppInfo>
    private var userId: Int = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(viewBinding.root)
        userId = intent.getIntExtra(EXTRA_USER_ID, 0)
        initToolbar(viewBinding.toolbarLayout.toolbar, R.string.nav_gms, true)

        mAdapter = RVAdapter<AppInfo>(this, GmsServiceAdapter(userId))
            .bind(viewBinding.recyclerView)
            .setItemClickListener { _, item, _ ->
                thread {
                    val ok = try {
                        CloneSpaceCore.get().launchApk(item.packageName, userId)
                    } catch (e: Exception) {
                        false
                    }
                    if (!ok) {
                        runOnUiThread { toast(R.string.start_fail) }
                    }
                }
            }
        viewBinding.recyclerView.layoutManager = LinearLayoutManager(this)
        loadServices()
    }

    override fun onResume() {
        super.onResume()
        // Running pills may have changed while a service was in front.
        if (::mAdapter.isInitialized && mAdapter.getItems().isNotEmpty()) {
            mAdapter.notifyDataSetChanged()
        }
    }

    private fun loadServices() {
        showLoading()
        thread {
            val services = try {
                CloneSpaceCore.get().getInstalledApplications(0, userId)
                    .filter { GmsCore.isGoogleAppOrService(it.packageName) }
                    .map { info ->
                        val label = try {
                            CloneSpaceCore.getPackageManager()
                                .getApplicationLabel(info).toString()
                        } catch (e: Exception) {
                            info.packageName
                        }
                        val icon = try {
                            CloneSpaceCore.getPackageManager()
                                .getApplicationIcon(info)
                        } catch (e: Exception) {
                            null
                        }
                        AppInfo(label, icon, info.packageName, info.sourceDir ?: "", false)
                    }
                    .sortedBy { it.name.lowercase() }
            } catch (e: Exception) {
                emptyList()
            }
            runOnUiThread {
                hideLoading()
                mAdapter.setItems(services)
            }
        }
    }

    class GmsServiceAdapter(private val userId: Int) : RVHolderFactory() {
        override fun createViewHolder(
            parent: ViewGroup?, viewType: Int, item: Any
        ): RVHolder<out Any> = VH(inflate(R.layout.item_package, parent), userId)

        class VH(itemView: View, private val userId: Int) : RVHolder<AppInfo>(itemView) {
            private val binding = ItemPackageBinding.bind(itemView)

            init {
                com.silospace.app.view.apps.AppsAdapter
                    .clipIconToRoundedSquare(binding.icon, 14f)
            }
            override fun setContent(item: AppInfo, isSelected: Boolean, payload: Any?) {
                com.silospace.app.view.apps.AppsAdapter
                    .bindUniformIcon(binding.icon, item.icon, 14f)
                binding.name.text = item.name
                binding.packageName.text = item.packageName
                binding.cornerLabel.visibility = View.INVISIBLE
                val running = try {
                    CloneSpaceCore.isRunningApplication(item.packageName, userId)
                } catch (e: Exception) {
                    false
                }
                if (running) {
                    binding.addState.visibility = View.VISIBLE
                    binding.addState.setBackgroundResource(R.drawable.bg_status_running)
                    binding.addState.setTextColor(
                        androidx.core.content.ContextCompat.getColor(
                            itemView.context, R.color.status_running_text
                        )
                    )
                    binding.addState.text = "● " +
                        itemView.context.getString(R.string.gms_service_running)
                } else {
                    binding.addState.visibility = View.GONE
                }
                // Same log entry as a clone's more menu: per-space,
                // per-package sessions in LogSessionsActivity, gated
                // by the same developer switch (default off).
                val logEntryEnabled = PreferenceManager
                    .getDefaultSharedPreferences(itemView.context)
                    .getBoolean("log_entry_enable", false)
                binding.logButton.visibility =
                    if (logEntryEnabled) View.VISIBLE else View.GONE
                binding.logButton.setOnClickListener {
                    com.silospace.app.view.log.LogSessionsActivity.start(
                        itemView.context, userId, item.packageName, item.name
                    )
                }
            }
        }
    }

    companion object {
        private const val EXTRA_USER_ID = "user_id"

        fun start(context: Context, userId: Int) {
            context.startActivity(
                Intent(context, GmsServicesActivity::class.java)
                    .putExtra(EXTRA_USER_ID, userId)
            )
        }
    }
}
