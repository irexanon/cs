package com.onebitmonochrome.blacksbbox.view.list

import android.content.res.ColorStateList
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import cbfg.rvadapter.RVHolder
import cbfg.rvadapter.RVHolderFactory
import com.onebitmonochrome.blacksbbox.R
import com.onebitmonochrome.blacksbbox.bean.InstalledAppBean
import com.onebitmonochrome.blacksbbox.databinding.ItemPackageBinding
import com.onebitmonochrome.blacksbbox.util.CompatibilityInspector

class ListAdapter(
    private val selectedPackages: Set<String> = emptySet(),
    private val onToggleSelect: ((InstalledAppBean) -> Unit)? = null
) : RVHolderFactory() {
    override fun createViewHolder(parent: ViewGroup?, viewType: Int, item: Any): RVHolder<out Any> {
        return ListVH(inflate(R.layout.item_package, parent), selectedPackages, onToggleSelect)
    }

    class ListVH(
        itemView: View,
        private val selectedPackages: Set<String>,
        private val onToggleSelect: ((InstalledAppBean) -> Unit)?
    ) : RVHolder<InstalledAppBean>(itemView) {
        val binding = ItemPackageBinding.bind(itemView)

        override fun setContent(item: InstalledAppBean, isSelected: Boolean, payload: Any?) {
            val ctx = binding.root.context
            binding.icon.setImageDrawable(item.icon)
            binding.name.text = item.name
            binding.packageName.text = item.packageName
            binding.cornerLabel.visibility = if (item.isInstall) View.VISIBLE else View.GONE

            // AppTwin Compatibility Assessment Badge
            val report = CompatibilityInspector.inspect(ctx, item.packageName)
            binding.compatBadge.text = report.level.label
            val (bgRes, fgRes) = when (report.level) {
                CompatibilityInspector.Level.VERIFIED -> R.color.tertiary_container to R.color.on_tertiary_container
                CompatibilityInspector.Level.SPLIT -> R.color.primary_container to R.color.on_primary_container
                CompatibilityInspector.Level.PARTIAL -> R.color.secondary_container to R.color.on_secondary_container
                CompatibilityInspector.Level.WARNING -> R.color.error_container to R.color.on_error_container
            }
            binding.compatBadge.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(ctx, bgRes))
            binding.compatBadge.setTextColor(ContextCompat.getColor(ctx, fgRes))

            val checked = item.packageName in selectedPackages
            binding.selectCheckbox.setOnCheckedChangeListener(null)
            binding.selectCheckbox.isChecked = checked
            binding.packageCard.setCardBackgroundColor(
                ContextCompat.getColor(
                    ctx,
                    if (checked) R.color.primary_container else R.color.surface
                )
            )
            binding.packageCard.strokeColor = ContextCompat.getColor(
                ctx,
                if (checked) R.color.primary else R.color.outline_soft
            )
            binding.selectCheckbox.setOnClickListener {
                onToggleSelect?.invoke(item)
            }
        }
    }
}
