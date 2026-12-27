package com.onebitmonochrome.blacksbbox.util

import android.content.Context
import android.content.res.ColorStateList
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.ColorRes
import androidx.annotation.DrawableRes
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.button.MaterialButton
import com.onebitmonochrome.blacksbbox.R

/**
 * Ported from AppTwin's OnboardingDialog, styled in Pixel Material 3 Expressive.
 * Shown once on first launch and accessible from Settings.
 */
object OnboardingSheet {

    private const val PREFS = "swiftspace_onboarding"
    private const val KEY_SEEN = "seen_v1"

    fun showIfNeeded(context: Context) {
        val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (sp.getBoolean(KEY_SEEN, false)) return
        show(context) {
            sp.edit().putBoolean(KEY_SEEN, true).apply()
        }
    }

    fun show(context: Context, onDismiss: (() -> Unit)? = null) {
        val dialog = BottomSheetDialog(context, R.style.ThemeOverlay_SwiftSpace_BottomSheetDialog)
        val density = context.resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(14), dp(22), dp(26))
        }

        // Handle
        val handle = FrameLayout(context).apply {
            setBackgroundResource(R.drawable.bg_sheet_handle)
        }
        root.addView(handle, LinearLayout.LayoutParams(dp(40), dp(4)).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            bottomMargin = dp(18)
        })

        // Title
        val title = TextView(context).apply {
            text = context.getString(R.string.onboarding_title)
            setTextColor(ContextCompat.getColor(context, R.color.primary_text))
            textSize = 22f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            runCatching { typeface = ResourcesCompat.getFont(context, R.font.fredoka) }
        }
        root.addView(title)

        val subtitle = TextView(context).apply {
            text = context.getString(R.string.onboarding_subtitle)
            setTextColor(ContextCompat.getColor(context, R.color.secondary_text))
            textSize = 13f
            setPadding(0, dp(4), 0, dp(16))
        }
        root.addView(subtitle)

        fun addPoint(
            @DrawableRes iconRes: Int,
            @ColorRes bgColor: Int,
            @ColorRes tintColor: Int,
            titleText: String,
            descText: String,
            bgDrawable: Int
        ) {
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setBackgroundResource(bgDrawable)
                backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(context, R.color.surface_container))
                setPadding(dp(14), dp(12), dp(14), dp(12))
            }
            val iconFrame = FrameLayout(context).apply {
                setBackgroundResource(R.drawable.bg_m3e_icon_badge)
                backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(context, bgColor))
            }
            val iv = ImageView(context).apply {
                setImageResource(iconRes)
                imageTintList = ColorStateList.valueOf(ContextCompat.getColor(context, tintColor))
                contentDescription = null
            }
            iconFrame.addView(iv, FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER))
            row.addView(iconFrame, LinearLayout.LayoutParams(dp(40), dp(40)))

            val textCol = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(12), 0, 0, 0)
            }
            textCol.addView(TextView(context).apply {
                text = titleText
                setTextColor(ContextCompat.getColor(context, R.color.primary_text))
                textSize = 14f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
            })
            textCol.addView(TextView(context).apply {
                text = descText
                setTextColor(ContextCompat.getColor(context, R.color.secondary_text))
                textSize = 12f
            })
            row.addView(textCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            root.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(2)
            })
        }

        addPoint(
            R.drawable.ic_lock_shield,
            R.color.primary_container,
            R.color.on_primary_container,
            context.getString(R.string.onboarding_point1_title),
            context.getString(R.string.onboarding_point1_desc),
            R.drawable.bg_m3e_group_top
        )
        addPoint(
            R.drawable.ic_phone_identity,
            R.color.tertiary_container,
            R.color.on_tertiary_container,
            context.getString(R.string.onboarding_point2_title),
            context.getString(R.string.onboarding_point2_desc),
            R.drawable.bg_m3e_group_middle
        )
        addPoint(
            R.drawable.ic_permissions_shield,
            R.color.secondary_container,
            R.color.on_secondary_container,
            context.getString(R.string.onboarding_point3_title),
            context.getString(R.string.onboarding_point3_desc),
            R.drawable.bg_m3e_group_bottom
        )

        val cta = MaterialButton(context).apply {
            text = context.getString(R.string.onboarding_cta)
            isAllCaps = false
            cornerRadius = dp(26)
            backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(context, R.color.primary))
            setTextColor(ContextCompat.getColor(context, R.color.white))
            textSize = 15f
            runCatching { typeface = ResourcesCompat.getFont(context, R.font.fredoka) }
            setOnClickListener {
                dialog.dismiss()
                onDismiss?.invoke()
            }
        }
        root.addView(cta, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(52)).apply {
            topMargin = dp(18)
        })

        dialog.setCancelable(false)
        dialog.setContentView(root)
        dialog.behavior.state = BottomSheetBehavior.STATE_EXPANDED
        dialog.behavior.skipCollapsed = true
        dialog.show()
    }
}
