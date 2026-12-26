package com.onebitmonochrome.blacksbbox.util

import android.content.Context
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.view.LayoutInflater
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.TextView
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.core.content.ContextCompat
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.onebitmonochrome.blacksbbox.R
import com.onebitmonochrome.blacksbbox.databinding.ItemCreditHeaderBinding
import com.onebitmonochrome.blacksbbox.databinding.ItemSheetActionBinding
import com.onebitmonochrome.blacksbbox.databinding.SheetExpressiveMenuBinding

/**
 * Soft, playful Material 3 Expressive modal bottom sheet builder for menus & space switching.
 */
class ExpressiveSheet(
    private val context: Context,
    private val title: CharSequence,
    private val subtitle: CharSequence? = null,
    private val headerIcon: Drawable? = null,
    private val onDismissCallback: (() -> Unit)? = null
) {
    private sealed class Entry {
        data class Header(val text: CharSequence) : Entry()
        data class Action(
            val label: CharSequence,
            @DrawableRes val iconRes: Int,
            val badge: CharSequence? = null,
            val selected: Boolean = false,
            val destructive: Boolean = false,
            val onClick: () -> Unit
        ) : Entry()
    }

    private val entries = mutableListOf<Entry>()

    fun section(@StringRes titleRes: Int): ExpressiveSheet {
        entries += Entry.Header(context.getString(titleRes))
        return this
    }

    fun action(
        @StringRes labelRes: Int,
        @DrawableRes iconRes: Int,
        badge: CharSequence? = null,
        selected: Boolean = false,
        destructive: Boolean = false,
        onClick: () -> Unit
    ): ExpressiveSheet = action(context.getString(labelRes), iconRes, badge, selected, destructive, onClick)

    fun action(
        label: CharSequence,
        @DrawableRes iconRes: Int,
        badge: CharSequence? = null,
        selected: Boolean = false,
        destructive: Boolean = false,
        onClick: () -> Unit
    ): ExpressiveSheet {
        entries += Entry.Action(label, iconRes, badge, selected, destructive, onClick)
        return this
    }

    fun show(): BottomSheetDialog {
        val inflater = LayoutInflater.from(context)
        val dialog = BottomSheetDialog(context, R.style.ThemeOverlay_SwiftSpace_BottomSheetDialog)
        val binding = SheetExpressiveMenuBinding.inflate(inflater)

        binding.sheetTitle.text = title
        if (!subtitle.isNullOrBlank()) {
            binding.sheetSubtitle.text = subtitle
            binding.sheetSubtitle.visibility = View.VISIBLE
        }
        if (headerIcon != null) {
            if (headerIcon is BitmapDrawable) {
                binding.sheetIcon.setImageBitmap(headerIcon.bitmap)
            } else {
                binding.sheetIcon.setImageDrawable(headerIcon)
            }
            binding.sheetIcon.visibility = View.VISIBLE
        }

        val animatedViews = mutableListOf<View>()
        for (entry in entries) {
            when (entry) {
                is Entry.Header -> {
                    val header = ItemCreditHeaderBinding.inflate(inflater, binding.sheetItemsContainer, false).root
                    header.text = entry.text
                    binding.sheetItemsContainer.addView(header)
                    animatedViews += header
                }
                is Entry.Action -> {
                    val row = ItemSheetActionBinding.inflate(inflater, binding.sheetItemsContainer, false)
                    row.actionIcon.setImageResource(entry.iconRes)
                    row.actionLabel.text = entry.label
                    if (!entry.badge.isNullOrBlank()) {
                        row.actionBadge.text = entry.badge
                        row.actionBadge.visibility = View.VISIBLE
                    }
                    when {
                        entry.destructive -> {
                            row.root.setBackgroundResource(R.drawable.bg_sheet_item_danger)
                            row.actionLabel.setTextColor(ContextCompat.getColor(context, R.color.on_error_container))
                        }
                        entry.selected -> {
                            row.root.setBackgroundResource(R.drawable.bg_sheet_item_selected)
                            row.actionLabel.setTextColor(ContextCompat.getColor(context, R.color.on_primary_container))
                            row.actionEndIcon.setImageResource(R.drawable.ic_check_circle)
                            row.actionEndIcon.visibility = View.VISIBLE
                        }
                    }
                    row.root.setOnClickListener { v ->
                        ExpressiveMotion.springPop(v, downScale = 0.95f) {
                            dialog.dismiss()
                            entry.onClick()
                        }
                    }
                    binding.sheetItemsContainer.addView(row.root)
                    animatedViews += row.root
                }
            }
        }

        dialog.setContentView(binding.root)
        dialog.behavior.state = BottomSheetBehavior.STATE_EXPANDED
        dialog.behavior.skipCollapsed = true
        dialog.setOnShowListener {
            animatedViews.forEachIndexed { idx, v ->
                v.alpha = 0f
                v.translationY = 22f
                v.animate()
                    .alpha(1f)
                    .translationY(0f)
                    .setStartDelay(25L + idx * 18L)
                    .setDuration(220L)
                    .setInterpolator(DecelerateInterpolator())
                    .start()
            }
        }
        onDismissCallback?.let { cb -> dialog.setOnDismissListener { cb() } }
        dialog.show()
        return dialog
    }
}
