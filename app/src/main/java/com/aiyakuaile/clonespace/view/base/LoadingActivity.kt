package com.aiyakuaile.clonespace.view.base

import android.app.Dialog
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.KeyEvent
import android.view.View
import android.view.Window
import android.widget.ProgressBar
import android.widget.TextView
import com.aiyakuaile.clonespace.R
import com.aiyakuaile.clonespace.util.independent.IndependentInstaller

abstract class LoadingActivity : BaseActivity() {

    private var loadingDialog: Dialog? = null

    private fun ensureDialog(): Dialog? {
        if (isFinishing || isDestroyed) return null
        return loadingDialog ?: Dialog(this).apply {
            requestWindowFeature(Window.FEATURE_NO_TITLE)
            setContentView(R.layout.layout_loading)
            window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setCancelable(false)
            setCanceledOnTouchOutside(false)
            setOnKeyListener { _, keyCode, _ ->
                keyCode == KeyEvent.KEYCODE_BACK || keyCode == KeyEvent.KEYCODE_ESCAPE
            }
            loadingDialog = this
        }
    }

    fun showLoading() {
        val dialog = ensureDialog() ?: return
        dialog.findViewById<TextView>(R.id.loadingText)
            ?.setText(R.string.loading_processing)
        dialog.findViewById<TextView>(R.id.loadingPercent)
            ?.visibility = View.GONE
        dialog.findViewById<ProgressBar>(R.id.loadingProgress)
            ?.isIndeterminate = true
        if (!dialog.isShowing) dialog.show()
    }

    /** Determinate progress (shell creation): stage text + percent. */
    fun showProgress(percent: Int, textRes: Int) {
        val dialog = ensureDialog() ?: return
        val clamped = percent.coerceIn(0, 100)
        dialog.findViewById<TextView>(R.id.loadingText)?.setText(textRes)
        dialog.findViewById<TextView>(R.id.loadingPercent)?.apply {
            visibility = View.VISIBLE
            text = "$clamped%"
        }
        dialog.findViewById<ProgressBar>(R.id.loadingProgress)?.apply {
            isIndeterminate = false
            progress = clamped
        }
        if (!dialog.isShowing) dialog.show()
    }

    fun showShellProgress(
        percent: Int, stage: IndependentInstaller.Stage
    ) {
        showProgress(
            percent,
            when (stage) {
                IndependentInstaller.Stage.PREPARE ->
                    R.string.shell_progress_prepare
                IndependentInstaller.Stage.GENERATE ->
                    R.string.shell_progress_generate
                IndependentInstaller.Stage.PACKAGE ->
                    R.string.shell_progress_package
                IndependentInstaller.Stage.SIGN ->
                    R.string.shell_progress_sign
                IndependentInstaller.Stage.INSTALL ->
                    R.string.shell_progress_install
                IndependentInstaller.Stage.WAIT ->
                    R.string.shell_progress_wait
            }
        )
    }

    fun hideLoading() {
        loadingDialog?.takeIf { it.isShowing }?.dismiss()
    }

    override fun onDestroy() {
        hideLoading()
        loadingDialog = null
        super.onDestroy()
    }
}
