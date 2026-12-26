package com.onebitmonochrome.blacksbbox.view.fake

import android.content.res.ColorStateList
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import cbfg.rvadapter.RVHolder
import cbfg.rvadapter.RVHolderFactory
import com.onebitmonochrome.blacksbbox.R
import com.onebitmonochrome.blacksbbox.bean.FakeLocationBean
import com.onebitmonochrome.blacksbbox.databinding.ItemFakeBinding
import com.onebitmonochrome.blacksbbox.util.LocationMotionPrefs
import com.onebitmonochrome.blacksbbox.util.getString
import top.niunaijun.blackbox.fake.frameworks.BLocationManager
import java.util.Locale

class FakeLocationAdapter : RVHolderFactory() {

    override fun createViewHolder(parent: ViewGroup?, viewType: Int, item: Any): RVHolder<out Any> {
        return FakeLocationVH(inflate(R.layout.item_fake, parent))
    }

    class FakeLocationVH(itemView: View) : RVHolder<FakeLocationBean>(itemView) {

        private val binding = ItemFakeBinding.bind(itemView)

        override fun setContent(item: FakeLocationBean, isSelected: Boolean, payload: Any?) {
            val ctx = binding.root.context
            binding.icon.setImageDrawable(item.icon)
            binding.name.text = item.name

            val isActive = item.fakeLocation != null && item.fakeLocationPattern != BLocationManager.CLOSE_MODE
            if (!isActive) {
                binding.fakeLocation.text = getString(R.string.real_location)
                binding.fakeLocation.backgroundTintList = ColorStateList.valueOf(
                    ContextCompat.getColor(ctx, R.color.surface_container_high)
                )
                binding.fakeLocation.setTextColor(ContextCompat.getColor(ctx, R.color.secondary_text))
                binding.cornerLabel.visibility = View.GONE
            } else {
                val loc = item.fakeLocation!!
                val motion = LocationMotionPrefs.getConfig(item.userID, item.packageName, ctx)
                val placeOrCoords = motion.placeLabel.ifBlank {
                    String.format(Locale.US, "%.4f, %.4f", loc.latitude, loc.longitude)
                }
                val tags = mutableListOf<String>()
                if (motion.moveMode == LocationMotionPrefs.MOVE_WALK) tags += "Walk"
                else if (motion.moveMode == LocationMotionPrefs.MOVE_DRIVE) tags += "Drive"
                if (motion.radiusMeters > 0f) tags += "±${motion.radiusMeters.toInt()}m"
                if (motion.joystickEnabled) tags += "Joystick"

                binding.fakeLocation.text = if (tags.isEmpty()) placeOrCoords else "$placeOrCoords · ${tags.joinToString(" · ")}"
                binding.fakeLocation.backgroundTintList = ColorStateList.valueOf(
                    ContextCompat.getColor(ctx, R.color.tertiary_container)
                )
                binding.fakeLocation.setTextColor(ContextCompat.getColor(ctx, R.color.on_tertiary_container))
                binding.cornerLabel.visibility = View.VISIBLE
            }
        }
    }
}