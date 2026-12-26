package com.silospace.app.bean

import android.graphics.drawable.Drawable


/** [independentInstance] is the independent-copy number (>= 1) when
 *  [isIndependentInstall]; 0 for virtual clones. [targetUserId] is the
 *  engine userId backing this virtual clone card (equals the spaceId for
 *  the first clone, or a hidden sub-slot userId >= 1000 for additional
 *  clones of the same app in the same space; -1 falls back to spaceId). */
data class AppInfo(
    val name: String,
    val icon: Drawable?,
    val packageName: String,
    val sourceDir: String,
    val isXpModule: Boolean,
    val isIndependentInstall: Boolean = false,
    val independentInstance: Int = 0,
    val targetUserId: Int = -1
) {
    fun effectiveUserId(spaceId: Int): Int = if (targetUserId >= 0) targetUserId else spaceId
}