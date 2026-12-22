package com.aiyakuaile.clonespace.view.fake

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.preference.PreferenceManager
import com.afollestad.materialdialogs.MaterialDialog
import com.afollestad.materialdialogs.input.input
import com.aiyakuaile.clonespace.R
import com.aiyakuaile.clonespace.databinding.ActivityFakeLocationBinding
import com.aiyakuaile.clonespace.engine.core.policy.AppPolicyManager
import com.aiyakuaile.clonespace.engine.entity.location.BLocation
import com.aiyakuaile.clonespace.engine.fake.frameworks.BLocationManager
import com.aiyakuaile.clonespace.util.LocationFavoritesStore
import com.aiyakuaile.clonespace.util.inflate
import com.aiyakuaile.clonespace.util.toast
import com.aiyakuaile.clonespace.view.base.BaseActivity
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.TextView
import androidx.core.content.ContextCompat
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import kotlin.concurrent.thread

/**
 * Per-clone virtual location: one toggle + one map point bound to a
 * single clone app (space + package), set from its more menu.
 */
class FakeManagerActivity : BaseActivity() {

    private val viewBinding: ActivityFakeLocationBinding by inflate()

    private lateinit var point: GeoPoint
    private lateinit var marker: Marker
    private var userId: Int = 0
    private var packageName: String = ""
    private var appName: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Configuration.getInstance().load(this, PreferenceManager.getDefaultSharedPreferences(this))
        setContentView(viewBinding.root)
        val userId = intent.getIntExtra(EXTRA_USER_ID, currentUserID())
        val packageName = intent.getStringExtra(EXTRA_PACKAGE).orEmpty()
        val appName = intent.getStringExtra(EXTRA_APP_NAME).orEmpty()
        this.userId = userId
        this.packageName = packageName
        this.appName = appName
        initToolbar(
            viewBinding.toolbarLayout.toolbar,
            getString(R.string.fake_location_app_title, appName), true
        )

        val saved = BLocationManager.getSavedAppLocation(userId, packageName)
        point = when {
            savedInstanceState != null -> GeoPoint(
                savedInstanceState.getDouble(KEY_LAT, DEFAULT_LAT),
                savedInstanceState.getDouble(KEY_LON, DEFAULT_LON)
            )
            saved != null && !saved.isEmpty -> GeoPoint(saved.latitude, saved.longitude)
            else -> GeoPoint(DEFAULT_LAT, DEFAULT_LON)
        }

        viewBinding.appTitle.text = getString(R.string.fake_location_app_title, appName)
        viewBinding.enableSwitch.isChecked =
            BLocationManager.isAppFakeLocationEnabled(userId, packageName)
        attachSwitchListener()

        setupMap()
        updateCoords()
        setupSearch()
        setupMotionAndFavorites()

        viewBinding.saveButton.setOnClickListener {
            BLocationManager.setAppLocation(
                userId, packageName, viewBinding.enableSwitch.isChecked,
                BLocation(point.latitude, point.longitude)
            )
            toast(getString(R.string.fake_location_saved))
        }
        viewBinding.clearButton.setOnClickListener {
            // Detach the listener so clearing does not also fire the
            // "disabled" toast from the switch change.
            viewBinding.enableSwitch.setOnCheckedChangeListener(null)
            viewBinding.enableSwitch.isChecked = false
            attachSwitchListener()
            BLocationManager.setAppLocation(userId, packageName, false, null)
            AppPolicyManager.setLocationRadiusMeters(userId, packageName, 0f)
            AppPolicyManager.setLocationMoveMode(userId, packageName, AppPolicyManager.MOVE_STATIC)
            updateMotionLabels()
            point = GeoPoint(DEFAULT_LAT, DEFAULT_LON)
            marker.position = point
            viewBinding.map.controller.setCenter(point)
            viewBinding.map.invalidate()
            updateCoords()
            toast(getString(R.string.fake_location_cleared))
        }
    }

    private fun setupMotionAndFavorites() {
        updateMotionLabels()
        viewBinding.btnSaveFavorite.setOnClickListener { showSaveFavoriteDialog() }
        viewBinding.btnFavorites.setOnClickListener { showFavoritesDialog() }
        viewBinding.btnRadius.setOnClickListener { showRadiusPicker() }
        viewBinding.btnMoveMode.setOnClickListener { showMoveModePicker() }
    }

    private fun updateMotionLabels() {
        val radius = AppPolicyManager.getLocationRadiusMeters(userId, packageName).toInt()
        viewBinding.btnRadius.text = if (radius <= 0) {
            getString(R.string.fake_location_radius_off)
        } else {
            getString(R.string.fake_location_radius_fmt, radius)
        }
        val mode = AppPolicyManager.getLocationMoveMode(userId, packageName)
        viewBinding.btnMoveMode.setText(
            when (mode) {
                AppPolicyManager.MOVE_WALK -> R.string.fake_location_mode_walk
                AppPolicyManager.MOVE_DRIVE -> R.string.fake_location_mode_drive
                else -> R.string.fake_location_mode_static
            }
        )
    }

    private fun showSaveFavoriteDialog() {
        val defaultName = viewBinding.searchInput.text?.toString()?.trim().orEmpty()
            .ifEmpty { String.format(Locale.US, "%.4f, %.4f", point.latitude, point.longitude) }
        MaterialDialog(this).show {
            title(res = R.string.fake_location_save_fav_title)
            input(hintRes = R.string.fake_location_fav_name_hint, prefill = defaultName) { _, text ->
                LocationFavoritesStore.add(this@FakeManagerActivity, text.toString(), point.latitude, point.longitude)
                toast(R.string.fake_location_fav_saved)
            }
            positiveButton(res = R.string.done)
            negativeButton(res = R.string.cancel)
        }
    }

    private fun showFavoritesDialog() {
        val favorites = LocationFavoritesStore.getAll(this)
        if (favorites.isEmpty()) {
            toast(R.string.fake_location_fav_empty)
            return
        }
        val labels = favorites.map { fav ->
            "${fav.name}\n${String.format(Locale.US, "%.5f, %.5f", fav.lat, fav.lon)}"
        }.toTypedArray()
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.fake_location_favorites)
            .setItems(labels) { _, which ->
                val chosen = favorites[which]
                point = GeoPoint(chosen.lat, chosen.lon)
                marker.position = point
                viewBinding.map.controller.setCenter(point)
                viewBinding.map.controller.setZoom(14.5)
                viewBinding.map.invalidate()
                updateCoords()
                persistPointIfEnabled()
                toast(getString(R.string.fake_location_fav_applied, chosen.name))
            }
            .setNeutralButton(R.string.fake_location_fav_manage) { _, _ ->
                showDeleteFavoriteDialog(favorites)
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun showDeleteFavoriteDialog(favorites: List<LocationFavoritesStore.FavoriteLocation>) {
        val names = favorites.map { it.name }.toTypedArray()
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.fake_location_fav_delete_title)
            .setItems(names) { _, which ->
                LocationFavoritesStore.remove(this, favorites[which].id)
                toast(R.string.remove_success)
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun showRadiusPicker() {
        val values = floatArrayOf(0f, 15f, 50f, 200f, 500f, 1000f)
        val labels = arrayOf(
            getString(R.string.fake_location_radius_exact),
            "±15 m",
            "±50 m",
            "±200 m",
            "±500 m",
            "±1000 m"
        )
        val current = AppPolicyManager.getLocationRadiusMeters(userId, packageName)
        val checked = values.indexOfFirst { kotlin.math.abs(it - current) < 1f }.coerceAtLeast(0)
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.fake_location_radius_title)
            .setSingleChoiceItems(labels, checked) { dialog, which ->
                AppPolicyManager.setLocationRadiusMeters(userId, packageName, values[which])
                updateMotionLabels()
                dialog.dismiss()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun showMoveModePicker() {
        val modes = intArrayOf(
            AppPolicyManager.MOVE_STATIC,
            AppPolicyManager.MOVE_WALK,
            AppPolicyManager.MOVE_DRIVE
        )
        val labels = arrayOf(
            getString(R.string.fake_location_mode_static_desc),
            getString(R.string.fake_location_mode_walk_desc),
            getString(R.string.fake_location_mode_drive_desc)
        )
        val current = AppPolicyManager.getLocationMoveMode(userId, packageName)
        val checked = modes.indexOf(current).coerceAtLeast(0)
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.fake_location_mode_title)
            .setSingleChoiceItems(labels, checked) { dialog, which ->
                AppPolicyManager.setLocationMoveMode(userId, packageName, modes[which])
                updateMotionLabels()
                dialog.dismiss()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun attachSwitchListener() {
        viewBinding.enableSwitch.setOnCheckedChangeListener { _, checked ->
            BLocationManager.setAppLocation(
                userId, packageName, checked, BLocation(point.latitude, point.longitude)
            )
            toast(
                getString(
                    if (checked) R.string.fake_location_enabled else R.string.fake_location_disabled,
                    appName
                )
            )
        }
    }

    /** Picking a point while enabled applies immediately; no save tap needed. */
    private fun persistPointIfEnabled() {
        if (viewBinding.enableSwitch.isChecked) {
            BLocationManager.setAppLocation(
                userId, packageName, true, BLocation(point.latitude, point.longitude)
            )
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putDouble(KEY_LAT, point.latitude)
        outState.putDouble(KEY_LON, point.longitude)
    }

    private fun setupMap() {
        val map = viewBinding.map
        map.setTileSource(TileSourceFactory.MAPNIK)
        map.setMultiTouchControls(true)
        marker = Marker(map).apply {
            position = point
            // 大头针 pin instead of osmdroid's default marker.
            icon = ContextCompat.getDrawable(
                this@FakeManagerActivity, R.drawable.ic_map_pin
            )
            title = null
            setOnMarkerClickListener { _, _ -> true }
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
            isDraggable = true
            setOnMarkerDragListener(object : Marker.OnMarkerDragListener {
                override fun onMarkerDragStart(marker: Marker) {}
                override fun onMarkerDrag(marker: Marker) {
                    point = marker.position
                    updateCoords()
                }
                override fun onMarkerDragEnd(marker: Marker) {
                    point = marker.position
                    updateCoords()
                    persistPointIfEnabled()
                }
            })
        }
        map.overlays.add(marker)
        map.overlays.add(MapEventsOverlay(object : MapEventsReceiver {
            override fun singleTapConfirmedHelper(p: GeoPoint): Boolean {
                point = p
                marker.position = p
                map.invalidate()
                updateCoords()
                persistPointIfEnabled()
                return true
            }

            override fun longPressHelper(p: GeoPoint): Boolean = false
        }))
        map.controller.setZoom(12.5)
        map.controller.setCenter(point)
    }

    private data class Place(val name: String, val lat: Double, val lon: Double)

    private fun setupSearch() {
        viewBinding.searchButton.setOnClickListener { runSearch() }
        viewBinding.searchInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                runSearch()
                true
            } else {
                false
            }
        }
    }

    private fun runSearch() {
        val query = viewBinding.searchInput.text?.toString()?.trim().orEmpty()
        if (query.isEmpty()) return
        showSearchMessage(getString(R.string.fake_location_searching))
        thread {
            val places = searchNominatim(query) ?: searchGeocoder(query)
            runOnUiThread {
                when {
                    places == null ->
                        showSearchMessage(getString(R.string.fake_location_search_failed))
                    places.isEmpty() ->
                        showSearchMessage(getString(R.string.fake_location_search_no_result))
                    else -> showSearchResults(places)
                }
            }
        }
    }

    /** OpenStreetMap Nominatim: no API key needed. Null = request failed. */
    private fun searchNominatim(query: String): List<Place>? {
        return try {
            val url = URL(
                "https://nominatim.openstreetmap.org/search?format=jsonv2&limit=8&q=" +
                    URLEncoder.encode(query, "UTF-8")
            )
            val conn = url.openConnection() as HttpURLConnection
            conn.connectTimeout = 8000
            conn.readTimeout = 8000
            conn.setRequestProperty("User-Agent", "CloneSpace/0.8.6 (virtual location search)")
            conn.setRequestProperty("Accept-Language", Locale.getDefault().toLanguageTag())
            if (conn.responseCode != 200) return null
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val array = JSONArray(body)
            (0 until array.length()).map { i ->
                val obj = array.getJSONObject(i)
                Place(
                    obj.optString("display_name"),
                    obj.getDouble("lat"),
                    obj.getDouble("lon")
                )
            }
        } catch (e: Exception) {
            null
        }
    }

    /** Fallback when Nominatim is unreachable. Null = lookup failed. */
    private fun searchGeocoder(query: String): List<Place>? {
        return try {
            @Suppress("DEPRECATION")
            val addresses = android.location.Geocoder(this, Locale.getDefault())
                .getFromLocationName(query, 8) ?: return emptyList()
            addresses.map { addr ->
                Place(
                    addr.getAddressLine(0) ?: query,
                    addr.latitude,
                    addr.longitude
                )
            }
        } catch (e: Exception) {
            null
        }
    }

    private fun showSearchMessage(message: String) {
        val container = viewBinding.searchResults
        container.removeAllViews()
        container.addView(searchRow(message, null))
        container.visibility = View.VISIBLE
    }

    private fun showSearchResults(places: List<Place>) {
        val container = viewBinding.searchResults
        container.removeAllViews()
        places.forEach { place ->
            container.addView(searchRow(place.name) {
                point = GeoPoint(place.lat, place.lon)
                marker.position = point
                viewBinding.map.controller.setCenter(point)
                viewBinding.map.controller.setZoom(14.0)
                viewBinding.map.invalidate()
                updateCoords()
                persistPointIfEnabled()
                container.visibility = View.GONE
            })
        }
        container.visibility = View.VISIBLE
    }

    private fun searchRow(text: String, onClick: (() -> Unit)?): TextView {
        val density = resources.displayMetrics.density
        return TextView(this).apply {
            this.text = text
            textSize = 14f
            setTextColor(ContextCompat.getColor(context, R.color.primary_text))
            setPadding(
                (16 * density).toInt(), (12 * density).toInt(),
                (16 * density).toInt(), (12 * density).toInt()
            )
            maxLines = 2
            ellipsize = android.text.TextUtils.TruncateAt.END
            if (onClick != null) {
                isClickable = true
                isFocusable = true
                setOnClickListener { onClick() }
            }
        }
    }

    private fun updateCoords() {
        viewBinding.coordsText.text = String.format(
            Locale.US, "%.6f, %.6f", point.latitude, point.longitude
        )
    }

    override fun onResume() {
        super.onResume()
        viewBinding.map.onResume()
    }

    override fun onPause() {
        super.onPause()
        viewBinding.map.onPause()
    }

    companion object {
        private const val KEY_LAT = "lat"
        private const val KEY_LON = "lon"
        private const val DEFAULT_LAT = 30.2736
        private const val DEFAULT_LON = 120.1563

        private const val EXTRA_USER_ID = "userId"
        private const val EXTRA_PACKAGE = "packageName"
        private const val EXTRA_APP_NAME = "appName"

        fun start(context: Context, userId: Int, packageName: String, appName: String) {
            context.startActivity(
                Intent(context, FakeManagerActivity::class.java)
                    .putExtra(EXTRA_USER_ID, userId)
                    .putExtra(EXTRA_PACKAGE, packageName)
                    .putExtra(EXTRA_APP_NAME, appName)
            )
        }
    }
}
