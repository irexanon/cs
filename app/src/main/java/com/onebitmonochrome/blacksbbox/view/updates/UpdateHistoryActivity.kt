package com.onebitmonochrome.blacksbbox.view.updates

import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.onebitmonochrome.blacksbbox.R
import com.onebitmonochrome.blacksbbox.databinding.ActivityUpdateHistoryBinding
import com.onebitmonochrome.blacksbbox.databinding.ItemReleaseCardBinding
import com.onebitmonochrome.blacksbbox.util.ExpressiveMotion
import com.onebitmonochrome.blacksbbox.util.ReleaseNotesFormatter
import com.onebitmonochrome.blacksbbox.util.UpdateChecker
import com.onebitmonochrome.blacksbbox.util.inflate
import com.onebitmonochrome.blacksbbox.view.base.BaseActivity

/**
 * Ported from KongyeLocation update history & formatted release notes viewer.
 */
class UpdateHistoryActivity : BaseActivity() {
    private val binding: ActivityUpdateHistoryBinding by inflate()
    private val adapter = ReleaseAdapter()
    private var currentVersion = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(binding.root)
        initToolbar(binding.toolbarLayout.toolbar, R.string.update_history_title, showBack = true)
        currentVersion = UpdateChecker.currentVersion(this)

        val baseBottom = binding.historyRecycler.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(binding.updateHistoryRoot) { _, insets ->
            val nav = insets.getInsets(WindowInsetsCompat.Type.navigationBars())
            binding.historyRecycler.updatePadding(bottom = baseBottom + nav.bottom)
            insets
        }
        ViewCompat.requestApplyInsets(binding.updateHistoryRoot)

        binding.historyRecycler.layoutManager = LinearLayoutManager(this)
        binding.historyRecycler.adapter = adapter
        binding.btnRefreshHistory.setOnClickListener {
            ExpressiveMotion.springPop(it, downScale = 0.94f)
            loadHistory()
        }
        loadHistory()
    }

    private fun loadHistory() {
        binding.historyProgress.visibility = View.VISIBLE
        binding.historyEmpty.visibility = View.GONE
        binding.historyStatus.text = getString(R.string.update_history_loading)
        UpdateChecker.fetchHistory { list, error ->
            if (isFinishing || isDestroyed) return@fetchHistory
            binding.historyProgress.visibility = View.GONE
            if (error != null || list == null) {
                adapter.submit(emptyList())
                binding.historyEmpty.visibility = View.VISIBLE
                binding.historyEmpty.text = getString(R.string.check_update_failed)
                binding.historyStatus.text = getString(R.string.update_history_current, currentVersion)
                return@fetchHistory
            }
            if (list.isEmpty()) {
                adapter.submit(emptyList())
                binding.historyEmpty.visibility = View.VISIBLE
                binding.historyEmpty.text = getString(R.string.check_update_no_notes)
                binding.historyStatus.text = getString(R.string.update_history_current, currentVersion)
                return@fetchHistory
            }
            binding.historyStatus.text = getString(R.string.update_history_count, list.size, currentVersion)
            adapter.submit(list)
        }
    }

    private inner class ReleaseAdapter : RecyclerView.Adapter<ReleaseAdapter.VH>() {
        private var items: List<UpdateChecker.Release> = emptyList()

        fun submit(next: List<UpdateChecker.Release>) {
            items = next
            notifyDataSetChanged()
        }

        inner class VH(val b: ItemReleaseCardBinding) : RecyclerView.ViewHolder(b.root)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
            VH(ItemReleaseCardBinding.inflate(LayoutInflater.from(parent.context), parent, false))

        override fun getItemCount(): Int = items.size

        override fun onBindViewHolder(holder: VH, position: Int) {
            val r = items[position]
            val b = holder.b
            val ctx = b.root.context
            b.releaseVersionPill.text = "v${r.version}"
            b.releaseDate.text = r.publishedAt
            b.releaseTitle.text = r.title.ifBlank { "SwiftSpace v${r.version}" }
            val notes = ReleaseNotesFormatter.format(r.notes)
            b.releaseNotes.text = notes.ifBlank { getString(R.string.check_update_no_notes) }

            val isCurrent = r.version.substringBefore('-') == currentVersion.substringBefore('-')
            when {
                position == 0 && UpdateChecker.isNewer(r.version, currentVersion) -> {
                    b.releaseTagBadge.visibility = View.VISIBLE
                    b.releaseTagBadge.text = getString(R.string.update_badge_new)
                    b.releaseTagBadge.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.secondary_container))
                    b.releaseTagBadge.setTextColor(ContextCompat.getColor(ctx, R.color.on_secondary_container))
                }
                isCurrent -> {
                    b.releaseTagBadge.visibility = View.VISIBLE
                    b.releaseTagBadge.text = getString(R.string.update_badge_installed)
                    b.releaseTagBadge.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.tertiary_container))
                    b.releaseTagBadge.setTextColor(ContextCompat.getColor(ctx, R.color.on_tertiary_container))
                }
                position == 0 -> {
                    b.releaseTagBadge.visibility = View.VISIBLE
                    b.releaseTagBadge.text = getString(R.string.update_badge_latest)
                    b.releaseTagBadge.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.primary_container))
                    b.releaseTagBadge.setTextColor(ContextCompat.getColor(ctx, R.color.on_primary_container))
                }
                else -> b.releaseTagBadge.visibility = View.GONE
            }

            b.btnOpenRelease.setOnClickListener {
                ExpressiveMotion.springPop(it, downScale = 0.94f)
                UpdateChecker.open(ctx, r.url)
            }
        }
    }

    companion object {
        fun start(context: Context) {
            context.startActivity(Intent(context, UpdateHistoryActivity::class.java))
        }
    }
}
