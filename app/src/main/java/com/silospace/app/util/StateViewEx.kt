package com.silospace.app.util

import android.view.View
import com.silospace.app.R
import com.silospace.app.databinding.LayoutStateBinding

// <include> of layout_state generates a nested LayoutStateBinding field,
// so the call sites need binding-receiver overloads delegating to root.
fun LayoutStateBinding.showEmpty() = root.showEmpty()
fun LayoutStateBinding.showLoading() = root.showLoading()
fun LayoutStateBinding.showContent() = root.showContent()

/** Empty/loading overlay (layout_state.xml) replacing the old StateView AAR. */
fun View.showEmpty() {
    visibility = View.VISIBLE
    findViewById<View>(R.id.stateEmpty)?.visibility = View.VISIBLE
    findViewById<View>(R.id.stateLoading)?.visibility = View.GONE
}

fun View.showLoading() {
    visibility = View.VISIBLE
    findViewById<View>(R.id.stateEmpty)?.visibility = View.GONE
    findViewById<View>(R.id.stateLoading)?.visibility = View.VISIBLE
}

fun View.showContent() {
    visibility = View.GONE
}
