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
import com.aiyakuaile.clonespace.util.toast

abstract class LoadingActivity : BaseActivity() {

    private var loadingDialog: Dialog? = null

    /** True only in the WAIT stage: back key / cancel may abandon waiting. */
    private var waitCancellable = false

    private fun ensureDialog(): Dialog? {
        if (isFinishing || isDestroyed) return null
        return loadingDialog ?: Dialog(this).apply {
            requestWindowFeature(Window.FEATURE_NO_TITLE)
            setContentView(R.layout.layout_loading)
            window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setCancelable(false)
            setCanceledOnTouchOutside(false)
            setOnKeyListener { _, keyCode, _ ->
                if (keyCode == KeyEvent.KEYCODE_BACK ||
                    keyCode == KeyEvent.KEYCODE_ESCAPE
                ) {
                    // Only the WAIT stage (system confirmation pending,
                    // possibly abandoned there) may be cancelled;
                    // earlier stages are short local work.
                    if (waitCancellable) cancelWaiting()
                    true
                } else {
                    false
                }
            }
            loadingDialog = this
        }
    }

    fun showLoading() {
        val dialog = ensureDialog() ?: return
        waitCancellable = false
        dialog.findViewById<View>(R.id.loadingCancel)?.visibility = View.GONE
        dialog.findViewById<TextView>(R.id.loadingText)
            ?.setText(R.string.loading_processing)
        dialog.findViewById<TextView>(R.id.loadingPercent)
            ?.visibility = View.GONE
        dialog.findViewById<ProgressBar>(R.id.loadingProgress)
            ?.isIndeterminate = true
        if (!dialog.isShowing) dialog.show()
    }

    /** Determinate progress (shell creation): stage text + percent. */
    fun showProgress(percent: Int, textRes: Int, cancellableWait: Boolean = false) {
        val dialog = ensureDialog() ?: return
        waitCancellable = cancellableWait
        dialog.findViewById<View>(R.id.loadingCancel)?.apply {
            visibility = if (cancellableWait) View.VISIBLE else View.GONE
            setOnClickListener { cancelWaiting() }
        }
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
            },
            cancellableWait = stage == IndependentInstaller.Stage.WAIT
        )
    }

    /**
     * Abandon waiting for the system installer confirmation. The
     * install itself is left alone: if it completes in the background
     * the shell is recorded and its card shows on host refresh.
     */
    private fun cancelWaiting() {
        IndependentInstaller.detachWaiting()
        hideLoading()
        applicationContext.toast(
            getString(R.string.shell_progress_wait_cancelled)
        )
    }

    fun hideLoading() {
        waitCancellable = false
        loadingDialog?.takeIf { it.isShowing }?.dismiss()
    }

    override fun onDestroy() {
        hideLoading()
        loadingDialog = null
        super.onDestroy()
    }
}
