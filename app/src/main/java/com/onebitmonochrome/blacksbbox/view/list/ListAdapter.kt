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

class ListAdapter(
    private val selectedPackages: Set<String> = emptySet(),
    private val onPlusClick: ((InstalledAppBean) -> Unit)? = null
) : RVHolderFactory() {

    override fun createViewHolder(parent: ViewGroup?, viewType: Int, item: Any): RVHolder<out Any> {
        return ListVH(inflate(R.layout.item_package, parent), selectedPackages, onPlusClick)
    }

    class ListVH(
        itemView: View,
        private val selectedPackages: Set<String>,
        private val onPlusClick: ((InstalledAppBean) -> Unit)?
    ) : RVHolder<InstalledAppBean>(itemView) {
        val binding = ItemPackageBinding.bind(itemView)

        override fun setContent(item: InstalledAppBean, isSelected: Boolean, payload: Any?) {
            val ctx = binding.root.context
            binding.icon.setImageDrawable(item.icon)
            binding.name.text = item.name
            binding.installedTag.visibility = if (item.isInstall) View.VISIBLE else View.GONE

            val checked = item.packageName in selectedPackages
            binding.packageCard.setBackgroundColor(
                ContextCompat.getColor(
                    ctx,
                    if (checked) R.color.primary_container else R.color.surface
                )
            )
            binding.plusCircleIcon.setImageResource(
                if (checked) R.drawable.ic_check_circle else R.drawable.ic_add
            )
            binding.plusCircleIcon.backgroundTintList = ColorStateList.valueOf(
                ContextCompat.getColor(ctx, if (checked) R.color.primary_dark else R.color.primary)
            )

            binding.btnClonePlus.setOnClickListener {
                onPlusClick?.invoke(item)
            }
        }
    }
}
