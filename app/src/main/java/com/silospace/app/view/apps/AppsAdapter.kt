package com.silospace.app.view.apps

import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.ImageView
import cbfg.rvadapter.RVHolder
import cbfg.rvadapter.RVHolderFactory
import com.silospace.app.R
import com.silospace.app.bean.AppInfo
import com.silospace.app.databinding.ItemAppBinding
import com.silospace.app.util.independent.IndependentStore
import android.util.Log
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.ColorDrawable
import android.graphics.Color
import android.view.ViewTreeObserver
import androidx.recyclerview.widget.RecyclerView



class AppsAdapter(
    private val userId: Int = 0,
    private val onMoreClick: ((AppInfo) -> Unit)? = null,
    private val onOpenClick: ((AppInfo) -> Unit)? = null
) : RVHolderFactory() {
    
    companion object {
        private const val TAG = "AppsAdapter"
        private val DEFAULT_ICON_COLOR = Color.parseColor("#CCCCCC")
        /** Sentinel for the trailing GMS services group tile. */
        const val GMS_GROUP_PACKAGE = "__gms_group__"
        const val GMS_TAG = "gms_group"

        /**
         * Original icon edge-to-edge with only a uniform rounded
         * corner clip: no backdrop colour, stroke or inner padding
         * is added behind/around the app's own artwork.
         */
        fun clipIconToRoundedSquare(icon: ImageView, radiusDp: Float = 16f) {
            val radius = radiusDp * icon.resources.displayMetrics.density
            icon.background = null
            icon.setPadding(0, 0, 0, 0)
            icon.scaleType = ImageView.ScaleType.CENTER_CROP
            icon.outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    outline.setRoundRect(0, 0, view.width, view.height, radius)
                }
            }
            icon.clipToOutline = true
        }

        /**
         * Bind an app icon normalized to one uniform rounded square.
         *
         * Why not just clipToOutline on the raw drawable: the clip
         * only cuts the ImageView's own edge, but icon artwork does
         * not all reach that edge. Adaptive icons (YouTube) draw
         * edge-to-edge, so the clip rounds them; legacy bitmap
         * icons (QQ Music, Quark) carry transparent margins and a
         * baked-in sharp-cornered square inside the frame, so the
         * clip never touches the visible square and it stays
         * smaller and square-cornered next to rounded neighbours;
         * glyph-only icons (the GMS tile) have no square at all.
         *
         * Normalization renders every drawable the same way:
         * rasterize, trim the transparent margin to the artwork's
         * opaque bounding box, scale that box to fill the square
         * (contain only for extreme aspect ratios, so wide logos
         * are not cropped), lay it on a white plate where the
         * artwork itself is transparent (the launcher treatment
         * for legacy icons), and clip to the same 25% corner
         * radius every icon size here already used (16/64, 14/56,
         * 13/52, 11/44 dp). Result: same size, same rounded
         * corners, whatever the source icon type.
         */
        fun bindUniformIcon(
            icon: ImageView, drawable: Drawable?, radiusDp: Float = 16f
        ) {
            clipIconToRoundedSquare(icon, radiusDp)
            if (drawable == null) {
                icon.setImageDrawable(ColorDrawable(DEFAULT_ICON_COLOR))
                return
            }
            try {
                val bitmap = uniformIconBitmap(drawable)
                if (bitmap == null) {
                    // Artwork rendered fully transparent (drawable not
                    // ready / shared-child race): show the original
                    // instead of caching a blank white square.
                    icon.setImageDrawable(drawable)
                } else {
                    icon.setImageBitmap(bitmap)
                }
            } catch (e: Exception) {
                Log.w(TAG, "uniform icon render failed: ${e.message}")
                icon.setImageDrawable(drawable)
            }
        }

        private val uniformIconCache: MutableMap<Drawable, Bitmap> =
            java.util.Collections.synchronizedMap(
                java.util.WeakHashMap<Drawable, Bitmap>()
            )

        // Serializes renders: cold start binds the same
        // PackageManager-cached drawable instance from several
        // concurrent list loads, and a constantState copy of an
        // adaptive/layer icon still shares its child drawables, so
        // parallel setBounds/draw races could rasterize a blank
        // frame that then stuck in the cache.
        private val uniformIconRenderLock = Any()

        private fun uniformIconBitmap(drawable: Drawable): Bitmap? {
            uniformIconCache[drawable]?.let { return it }
            synchronized(uniformIconRenderLock) {
                uniformIconCache[drawable]?.let { return it }
                val rendered = renderUniformIcon(drawable) ?: return null
                uniformIconCache[drawable] = rendered
                return rendered
            }
        }

        private fun renderUniformIcon(drawable: Drawable): Bitmap? {
            val srcSize = 256
            val raw = Bitmap.createBitmap(
                srcSize, srcSize, Bitmap.Config.ARGB_8888
            )
            // Draw a copy so setBounds never mutates a drawable
            // another view is showing.
            val copy = drawable.constantState?.newDrawable()?.mutate()
                ?: drawable
            copy.setBounds(0, 0, srcSize, srcSize)
            copy.draw(Canvas(raw))

            val pixels = IntArray(srcSize * srcSize)
            raw.getPixels(pixels, 0, srcSize, 0, 0, srcSize, srcSize)
            // Opaque-core bounding box. The high threshold first
            // ignores soft drop shadows legacy icons bake around
            // their square; fall back for genuinely translucent
            // artwork.
            var bounds: Rect? = null
            for (threshold in intArrayOf(128, 16)) {
                var left = srcSize
                var top = srcSize
                var right = -1
                var bottom = -1
                for (y in 0 until srcSize) {
                    val row = y * srcSize
                    for (x in 0 until srcSize) {
                        if (Color.alpha(pixels[row + x]) > threshold) {
                            if (x < left) left = x
                            if (x > right) right = x
                            if (y < top) top = y
                            if (y > bottom) bottom = y
                        }
                    }
                }
                if (right >= left && bottom >= top) {
                    bounds = Rect(left, top, right + 1, bottom + 1)
                    break
                }
            }
            // No opaque artwork at all: signal blank so the caller
            // falls back to the original drawable and nothing blank
            // is cached for this icon.
            val src = bounds ?: return null

            val outSize = 192
            val out = Bitmap.createBitmap(
                outSize, outSize, Bitmap.Config.ARGB_8888
            )
            val canvas = Canvas(out)
            val radius = outSize * 0.25f
            val clip = Path().apply {
                addRoundRect(
                    RectF(0f, 0f, outSize.toFloat(), outSize.toFloat()),
                    radius, radius, Path.Direction.CW
                )
            }
            canvas.clipPath(clip)
            canvas.drawColor(Color.WHITE)
            val cover = maxOf(
                outSize.toFloat() / src.width(),
                outSize.toFloat() / src.height()
            )
            val contain = minOf(
                outSize.toFloat() / src.width(),
                outSize.toFloat() / src.height()
            )
            val aspect = maxOf(src.width(), src.height()).toFloat() /
                minOf(src.width(), src.height()).toFloat()
            val scale = if (aspect <= 1.25f) cover else contain
            val dstW = src.width() * scale
            val dstH = src.height() * scale
            val dstLeft = (outSize - dstW) / 2f
            val dstTop = (outSize - dstH) / 2f
            canvas.drawBitmap(
                raw, src,
                RectF(dstLeft, dstTop, dstLeft + dstW, dstTop + dstH),
                Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            )
            return out
        }

        /**
         * Binds the mode pill at the icon's top-end corner so every
         * home entry says which kind of clone it is: shell
         * (independent) clones get a solid indigo "shell" pill,
         * virtual clones a pale "virtual" pill. A shell whose
         * engine is behind the host switches to the orange
         * "update available" form instead. The GMS group tile is
         * not a clone and gets no pill. Mode comes from the card's
         * own identity flag, never the store, so a same-space
         * virtual card of the same app cannot inherit the shell
         * pill. Only shell cards pay the extra PackageManager
         * lookups; shared by both holders.
         */
        fun bindModeBadge(
            badge: android.widget.TextView, userId: Int, item: AppInfo
        ) {
            if (item.packageName == GMS_GROUP_PACKAGE) {
                badge.visibility = View.GONE
                return
            }
            badge.visibility = View.VISIBLE
            if (!item.isIndependentInstall) {
                badge.setText(R.string.virtual_badge)
                badge.setBackgroundResource(R.drawable.bg_badge_virtual)
                badge.setTextColor(
                    androidx.core.content.ContextCompat.getColor(
                        badge.context, R.color.brand_indigo
                    )
                )
                return
            }
            val context = badge.context
            val updateAvailable = try {
                IndependentStore.updateInfo(context, userId, item.packageName, item.independentInstance)
                    ?.hasUpdate == true
            } catch (e: Exception) {
                Log.w(TAG, "updateInfo failed for ${item.packageName}: ${e.message}")
                false
            }
            badge.setTextColor(
                androidx.core.content.ContextCompat.getColor(
                    context, R.color.white
                )
            )
            if (updateAvailable) {
                badge.setText(R.string.independent_badge_update)
                badge.setBackgroundResource(R.drawable.bg_badge_update)
            } else {
                badge.setText(R.string.independent_badge)
                badge.setBackgroundResource(R.drawable.bg_badge_shell)
            }
        }

        /** Identity of one home entry for running-state tracking:
         *  a virtual clone by package + targetUserId (one space may hold
         *  unlimited virtual clones of the same app), a shell by package + instance. */
        fun runningKey(item: AppInfo): String =
            if (item.isIndependentInstall) {
                "shell:${item.packageName}:${item.independentInstance}"
            } else {
                "virtual:${item.packageName}:${item.targetUserId}"
            }
    }

    // Entries whose clone process is currently alive, keyed by
    // runningKey. AppsFragment refreshes this by polling; binding
    // reads it so recycled/scrolled entries keep the right dot.
    @Volatile
    private var runningKeys: Set<String> = emptySet()

    /** Returns true when the running set actually changed. */
    fun setRunningKeys(keys: Set<String>): Boolean {
        if (keys == runningKeys) return false
        runningKeys = keys
        return true
    }

    fun isRunning(item: AppInfo): Boolean =
        item.packageName != GMS_GROUP_PACKAGE &&
            runningKey(item) in runningKeys

    override fun createViewHolder(parent: ViewGroup?, viewType: Int, item: Any): RVHolder<out Any> {
        return try {
            val view = inflate(R.layout.item_app, parent)
            if (item is AppInfo && item.packageName == GMS_GROUP_PACKAGE) {
                view.tag = GMS_TAG
            }
            AppsVH(view, userId, onMoreClick, onOpenClick) { isRunning(it) }
        } catch (e: Exception) {
            Log.e(TAG, "Error creating ViewHolder: ${e.message}")

            FallbackAppsVH(inflate(R.layout.item_app, parent), userId, onMoreClick, onOpenClick) { isRunning(it) }
        }
    }

    class AppsVH(
        itemView: View,
        private val userId: Int,
        private val onMoreClick: ((AppInfo) -> Unit)?,
        private val onOpenClick: ((AppInfo) -> Unit)?,
        private val isRunning: (AppInfo) -> Boolean
    ) : RVHolder<AppInfo>(itemView) {
        val binding = ItemAppBinding.bind(itemView)
        private var currentIcon: Drawable? = null
        private var isAttached = false

        init {
            try {
                
                clipIconToRoundedSquare(binding.icon)
                
                
                itemView.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
                    override fun onPreDraw(): Boolean {
                        if (isAttached) {
                            itemView.viewTreeObserver.removeOnPreDrawListener(this)
                        }
                        return true
                    }
                })
            } catch (e: Exception) {
                Log.e(TAG, "Error initializing ViewHolder: ${e.message}")
            }
        }

        override fun setContent(item: AppInfo, isSelected: Boolean, payload: Any?) {
            try {
                
                setIconSafely(item.icon, item.packageName)

                binding.name.text = item.name ?: binding.root.context.getString(R.string.unknown_app)
                bindModeBadge(binding.independentBadge, userId, item)
                binding.runningDot.visibility =
                    if (isRunning(item)) View.VISIBLE else View.GONE

                if (item.packageName == GMS_GROUP_PACKAGE) {
                    // Group tile: GMS glyph; tapping opens the services
                    // list directly (no action sheet for the group).
                    bindUniformIcon(
                        binding.icon,
                        androidx.core.content.ContextCompat.getDrawable(
                            binding.root.context, R.drawable.ic_set_gms
                        )
                    )
                    binding.appItemRoot.setOnClickListener { onOpenClick?.invoke(item) }
                    binding.appItemRoot.setOnLongClickListener(null)
                } else {
                    binding.icon.setPadding(0, 0, 0, 0)
                    // Launcher-style interaction: tap launches immediately,
                    // long-press opens the clone management sheet.
                    binding.appItemRoot.setOnClickListener { onOpenClick?.invoke(item) }
                    binding.appItemRoot.setOnLongClickListener { v ->
                        v.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
                        onMoreClick?.invoke(item)
                        true
                    }
                }

                isAttached = true
                
            } catch (e: Exception) {
                Log.e(TAG, "Error setting content for ${item.packageName}: ${e.message}")
                setSafeDefaults()
            }
        }

        private fun setIconSafely(icon: Drawable?, packageName: String) {
            try {
                bindUniformIcon(binding.icon, icon)
                currentIcon = icon
            } catch (e: Exception) {
                Log.w(TAG, "Failed to set icon for $packageName: ${e.message}")
                bindUniformIcon(binding.icon, null)
                currentIcon = null
            }
        }

        private fun setSafeDefaults() {
            try {
                bindUniformIcon(binding.icon, null)
                binding.name.text = binding.root.context.getString(R.string.unknown_app)
                binding.independentBadge.visibility = View.GONE
                binding.runningDot.visibility = View.GONE
            } catch (e: Exception) {
                Log.e(TAG, "Error setting safe defaults: ${e.message}")
            }
        }
    }

    
    class FallbackAppsVH(
        itemView: View,
        private val userId: Int,
        private val onMoreClick: ((AppInfo) -> Unit)?,
        private val onOpenClick: ((AppInfo) -> Unit)?,
        private val isRunning: (AppInfo) -> Boolean
    ) : RVHolder<AppInfo>(itemView) {
        val binding = ItemAppBinding.bind(itemView)

        init {
            clipIconToRoundedSquare(binding.icon)
        }

        override fun setContent(item: AppInfo, isSelected: Boolean, payload: Any?) {
            try {
                binding.icon.setPadding(0, 0, 0, 0)
                bindUniformIcon(binding.icon, null)
                binding.name.text = item.name ?: binding.root.context.getString(R.string.unknown_app)
                bindModeBadge(binding.independentBadge, userId, item)
                binding.runningDot.visibility =
                    if (isRunning(item)) View.VISIBLE else View.GONE
                if (item.packageName == GMS_GROUP_PACKAGE) {
                    binding.appItemRoot.setOnClickListener { onOpenClick?.invoke(item) }
                    binding.appItemRoot.setOnLongClickListener(null)
                } else {
                    binding.appItemRoot.setOnClickListener { onOpenClick?.invoke(item) }
                    binding.appItemRoot.setOnLongClickListener { v ->
                        v.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
                        onMoreClick?.invoke(item)
                        true
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error in fallback ViewHolder: ${e.message}")
            }
        }
    }
}
