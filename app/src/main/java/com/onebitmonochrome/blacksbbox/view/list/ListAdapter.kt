package com.onebitmonochrome.blacksbbox.view.list

import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import cbfg.rvadapter.RVHolder
import cbfg.rvadapter.RVHolderFactory
import com.onebitmonochrome.blacksbbox.R
import com.onebitmonochrome.blacksbbox.bean.InstalledAppBean
import com.onebitmonochrome.blacksbbox.databinding.ItemPackageBinding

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