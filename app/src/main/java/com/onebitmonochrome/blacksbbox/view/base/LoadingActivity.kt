package com.onebitmonochrome.blacksbbox.view.base

import android.app.Dialog
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.Gravity
import android.view.ViewGroup
import android.view.Window
import android.widget.LinearLayout
import android.widget.ProgressBar
import androidx.core.content.ContextCompat
import com.google.android.material.card.MaterialCardView
import com.onebitmonochrome.blacksbbox.R

abstract class LoadingActivity : BaseActivity() {

    private var loadingDialog: Dialog? = null

    fun showLoading() {
        if (isFinishing || isDestroyed) return
        val existing = loadingDialog
        if (existing != null && existing.isShowing) return
        val density = resources.displayMetrics.density
        val pad = (22 * density).toInt()
        val size = (38 * density).toInt()
        val card = MaterialCardView(this).apply {
            radius = 24 * density
            cardElevation = 6 * density
            setCardBackgroundColor(ContextCompat.getColor(context, R.color.surface))
            strokeWidth = (1 * density).toInt()
            strokeColor = ContextCompat.getColor(context, R.color.outline_soft)
            val container = LinearLayout(context).apply {
                gravity = Gravity.CENTER
                setPadding(pad, pad, pad, pad)
                addView(ProgressBar(context).apply {
                    isIndeterminate = true
                    indeterminateTintList = ColorStateList.valueOf(
                        ContextCompat.getColor(context, R.color.primary)
                    )
                    layoutParams = LinearLayout.LayoutParams(size, size)
                })
            }
            addView(container)
        }
        val dialog = Dialog(this).apply {
            requestWindowFeature(Window.FEATURE_NO_TITLE)
            setContentView(card)
            setCancelable(false)
            setCanceledOnTouchOutside(false)
            window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            window?.setLayout(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        loadingDialog = dialog
        runCatching { dialog.show() }
    }

    fun hideLoading() {
        val dialog = loadingDialog ?: return
        loadingDialog = null
        runCatching {
            if (dialog.isShowing) dialog.dismiss()
        }
    }

    override fun onStop() {
        super.onStop()
        hideLoading()
    }

    override fun onDestroy() {
        hideLoading()
        super.onDestroy()
    }
}
