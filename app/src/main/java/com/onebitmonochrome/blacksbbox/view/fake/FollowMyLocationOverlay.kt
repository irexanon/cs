package com.onebitmonochrome.blacksbbox.view.fake

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.location.Geocoder
import android.os.Bundle
import android.text.TextUtils
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updateLayoutParams
import androidx.preference.PreferenceManager
import com.afollestad.materialdialogs.MaterialDialog
import com.afollestad.materialdialogs.input.input
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.onebitmonochrome.blacksbbox.R
import com.onebitmonochrome.blacksbbox.databinding.ActivityOsmdroidBinding
import com.onebitmonochrome.blacksbbox.util.ExpressiveMotion
import com.onebitmonochrome.blacksbbox.util.LocationFavoritesStore
import com.onebitmonochrome.blacksbbox.util.LocationMotionPrefs
import com.onebitmonochrome.blacksbbox.util.inflate
import com.onebitmonochrome.blacksbbox.util.toast
import com.onebitmonochrome.blacksbbox.view.base.BaseActivity
import org.json.JSONArray
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.tileprovider.tilesource.XYTileSource
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import top.niunaijun.blackbox.entity.location.BLocation
import top.niunaijun.blackbox.fake.frameworks.BLocationManager
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import kotlin.concurrent.thread
import kotlin.math.abs

/**
 * Full SiloSpace + KongyeSpace Fake Location Map Editor built on Mikan's BLocationManager.
 *
 * Supports:
 * - Direct per-clone mode (launched from HomeFragment or FakeManagerActivity):
 *   inline Enable/Disable switch, live search (OpenStreetMap Nominatim + Geocoder + raw "lat, lon"),
 *   draggable custom pin, map tile switcher, saved favorites, radius jitter, walk/drive motion,
 *   and Floating GPS Joystick toggle.
 * - Legacy result-picker mode if invoked without EXTRA_DIRECT_MODE.
 */
class FollowMyLocationOverlay : BaseActivity() {

    private val binding: ActivityOsmdroidBinding by inflate()

    private var userId: Int = 0
    private var targetPkg: String = ""
    private var appName: String = ""
    private var directMode: Boolean = false
    private var currentPlaceLabel: String = ""
    private var tileStyleIndex: Int = 0

    private lateinit var point: GeoPoint
    private lateinit var marker: Marker

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        Configuration.getInstance().apply {
            load(this@FollowMyLocationOverlay, PreferenceManager.getDefaultSharedPreferences(this@FollowMyLocationOverlay))
            userAgentValue = packageName
        }

        setContentView(binding.root)
        initToolbar(binding.toolbarLayout.toolbar, R.string.fake_location_pick, showBack = true)
        applyBottomInsets()

        userId = intent.getIntExtra(EXTRA_USER_ID, 0)
        targetPkg = intent.getStringExtra(EXTRA_PACKAGE)
            ?: intent.getStringExtra("pkg")
            ?: ""
        appName = intent.getStringExtra(EXTRA_APP_NAME)
            ?: targetPkg.ifBlank { getString(R.string.fake_location) }
        directMode = intent.getBooleanExtra(EXTRA_DIRECT_MODE, targetPkg.isNotBlank())

        val passedLocation: BLocation? = @Suppress("DEPRECATION") intent.getParcelableExtra("location")
        val savedLocation = if (directMode && targetPkg.isNotBlank()) {
            BLocationManager.get().getLocation(userId, targetPkg)
        } else {
            passedLocation
        }
        val motionConfig = if (targetPkg.isNotBlank()) {
            LocationMotionPrefs.getConfig(userId, targetPkg, this)
        } else {
            LocationMotionPrefs.CloneLocationConfig()
        }
        currentPlaceLabel = motionConfig.placeLabel

        point = when {
            savedInstanceState != null -> GeoPoint(
                savedInstanceState.getDouble(KEY_LAT, DEFAULT_LAT),
                savedInstanceState.getDouble(KEY_LON, DEFAULT_LON)
            )
            savedLocation != null && (savedLocation.latitude != 0.0 || savedLocation.longitude != 0.0) ->
                GeoPoint(savedLocation.latitude, savedLocation.longitude)
            passedLocation != null && (passedLocation.latitude != 0.0 || passedLocation.longitude != 0.0) ->
                GeoPoint(passedLocation.latitude, passedLocation.longitude)
            else -> GeoPoint(DEFAULT_LAT, DEFAULT_LON)
        }

        binding.appTitle.text = getString(R.string.fake_location_app_title, appName)
        val currentlyEnabled = directMode && targetPkg.isNotBlank() &&
            BLocationManager.get().getPattern(userId, targetPkg) != BLocationManager.CLOSE_MODE
        binding.enableSwitch.isChecked = currentlyEnabled
        updateSubtitle(currentlyEnabled)
        attachSwitchListener()

        setupMap()
        updateCoords()
        setupSearch()
        setupToolPills()
        setupBottomActions()
    }

    private fun applyBottomInsets() {
        val baseBottom = (binding.bottomActions.layoutParams as ViewGroup.MarginLayoutParams).bottomMargin
        ViewCompat.setOnApplyWindowInsetsListener(binding.rootLocation) { _, insets ->
            val nav = insets.getInsets(WindowInsetsCompat.Type.navigationBars())
            binding.bottomActions.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                bottomMargin = baseBottom + nav.bottom
            }
            insets
        }
        ViewCompat.requestApplyInsets(binding.rootLocation)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putDouble(KEY_LAT, point.latitude)
        outState.putDouble(KEY_LON, point.longitude)
    }

    private fun attachSwitchListener() {
        binding.enableSwitch.setOnCheckedChangeListener { _, checked ->
            if (!directMode || targetPkg.isBlank()) return@setOnCheckedChangeListener
            if (checked) {
                BLocationManager.get().setLocation(userId, targetPkg, BLocation(point.latitude, point.longitude))
                BLocationManager.get().setPattern(userId, targetPkg, BLocationManager.OWN_MODE)
                if (currentPlaceLabel.isNotBlank()) {
                    LocationMotionPrefs.setPlaceLabel(userId, targetPkg, currentPlaceLabel, this)
                }
                toast(getString(R.string.fake_location_enabled, appName))
            } else {
                BLocationManager.disableFakeLocation(userId, targetPkg)
                toast(getString(R.string.fake_location_disabled, appName))
            }
            updateSubtitle(checked)
        }
    }

    private fun updateSubtitle(enabled: Boolean) {
        binding.appSubtitle.text = if (enabled) {
            if (currentPlaceLabel.isNotBlank()) {
                getString(R.string.fake_location_active_place, currentPlaceLabel)
            } else {
                getString(R.string.fake_location_active_coords, point.latitude, point.longitude)
            }
        } else {
            getString(R.string.fake_location_app_hint)
        }
    }

    private fun persistPointIfEnabled() {
        if (directMode && targetPkg.isNotBlank() && binding.enableSwitch.isChecked) {
            BLocationManager.get().setLocation(userId, targetPkg, BLocation(point.latitude, point.longitude))
            BLocationManager.get().setPattern(userId, targetPkg, BLocationManager.OWN_MODE)
            LocationMotionPrefs.setPlaceLabel(userId, targetPkg, currentPlaceLabel, this)
            updateSubtitle(true)
        }
    }

    private fun setupMap() {
        val map = binding.map
        map.setTileSource(TileSourceFactory.MAPNIK)
        map.setMultiTouchControls(true)

        marker = Marker(map).apply {
            position = point
            icon = ContextCompat.getDrawable(this@FollowMyLocationOverlay, R.drawable.ic_map_pin)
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
                    currentPlaceLabel = ""
                    updateCoords()
                    persistPointIfEnabled()
                }
            })
        }
        map.overlays.add(marker)
        map.overlays.add(MapEventsOverlay(object : MapEventsReceiver {
            override fun singleTapConfirmedHelper(p: GeoPoint): Boolean {
                point = p
                currentPlaceLabel = ""
                marker.position = p
                map.invalidate()
                updateCoords()
                persistPointIfEnabled()
                binding.searchResultsCard.visibility = View.GONE
                return true
            }

            override fun longPressHelper(p: GeoPoint): Boolean = false
        }))

        map.controller.setZoom(13.0)
        map.controller.setCenter(point)

        val topoSource = XYTileSource(
            "OpenTopoMap", 0, 17, 256, ".png",
            arrayOf(
                "https://a.tile.opentopomap.org/",
                "https://b.tile.opentopomap.org/",
                "https://c.tile.opentopomap.org/"
            )
        )
        val cleanSource = XYTileSource(
            "CartoVoyager", 0, 19, 256, ".png",
            arrayOf(
                "https://a.basemaps.cartocdn.com/rastertiles/voyager/",
                "https://b.basemaps.cartocdn.com/rastertiles/voyager/",
                "https://c.basemaps.cartocdn.com/rastertiles/voyager/"
            )
        )

        binding.btnMapStyle.setOnClickListener { btn ->
            ExpressiveMotion.springPop(btn, downScale = 0.88f)
            tileStyleIndex = (tileStyleIndex + 1) % 3
            val (source, label) = when (tileStyleIndex) {
                1 -> topoSource to getString(R.string.fake_location_style_topo)
                2 -> cleanSource to getString(R.string.fake_location_style_clean)
                else -> TileSourceFactory.MAPNIK to getString(R.string.fake_location_style_standard)
            }
            map.setTileSource(source)
            map.invalidate()
            toast(label)
        }
    }

    private fun setupToolPills() {
        updateToolLabels()
        binding.btnSaveFavorite.setOnClickListener { v ->
            ExpressiveMotion.springPop(v, downScale = 0.92f) { showSaveFavoriteDialog() }
        }
        binding.btnFavorites.setOnClickListener { v ->
            ExpressiveMotion.springPop(v, downScale = 0.92f) { showFavoritesDialog() }
        }
        binding.btnRadius.setOnClickListener { v ->
            ExpressiveMotion.springPop(v, downScale = 0.92f) { showRadiusPicker() }
        }
        binding.btnMoveMode.setOnClickListener { v ->
            ExpressiveMotion.springPop(v, downScale = 0.92f) { showMoveModePicker() }
        }
        binding.btnJoystick.setOnClickListener { v ->
            ExpressiveMotion.springPop(v, downScale = 0.92f) {
                if (targetPkg.isBlank()) return@springPop
                val current = LocationMotionPrefs.getConfig(userId, targetPkg, this).joystickEnabled
                val next = !current
                LocationMotionPrefs.setJoystickEnabled(userId, targetPkg, next, this)
                updateToolLabels()
                toast(if (next) R.string.fake_location_joystick_on_hint else R.string.fake_location_joystick_off_hint)
            }
        }
    }

    private fun updateToolLabels() {
        val config = if (targetPkg.isNotBlank()) {
            LocationMotionPrefs.getConfig(userId, targetPkg, this)
        } else {
            LocationMotionPrefs.CloneLocationConfig()
        }

        val radius = config.radiusMeters.toInt()
        binding.btnRadius.text = if (radius <= 0) {
            getString(R.string.fake_location_radius_off)
        } else {
            getString(R.string.fake_location_radius_fmt, radius)
        }

        binding.btnMoveMode.setText(
            when (config.moveMode) {
                LocationMotionPrefs.MOVE_WALK -> R.string.fake_location_mode_walk
                LocationMotionPrefs.MOVE_CYCLE -> R.string.fake_location_mode_cycle
                LocationMotionPrefs.MOVE_DRIVE -> R.string.fake_location_mode_drive
                else -> R.string.fake_location_mode_static
            }
        )

        binding.btnJoystick.setText(
            if (config.joystickEnabled) R.string.fake_location_joystick_on
            else R.string.fake_location_joystick_off
        )
        binding.btnJoystick.backgroundTintList = ColorStateList.valueOf(
            ContextCompat.getColor(
                this,
                if (config.joystickEnabled) R.color.tertiary_container else R.color.surface_container_high
            )
        )
        binding.btnJoystick.setTextColor(
            ContextCompat.getColor(
                this,
                if (config.joystickEnabled) R.color.on_tertiary_container else R.color.primary_text
            )
        )
    }

    private fun setupBottomActions() {
        binding.saveButton.setOnClickListener { btn ->
            ExpressiveMotion.springPop(btn, downScale = 0.94f) {
                if (directMode && targetPkg.isNotBlank()) {
                    binding.enableSwitch.setOnCheckedChangeListener(null)
                    binding.enableSwitch.isChecked = true
                    attachSwitchListener()
                    BLocationManager.get().setLocation(userId, targetPkg, BLocation(point.latitude, point.longitude))
                    BLocationManager.get().setPattern(userId, targetPkg, BLocationManager.OWN_MODE)
                    LocationMotionPrefs.setPlaceLabel(userId, targetPkg, currentPlaceLabel, this)
                    toast(getString(R.string.fake_location_saved))
                }
                finishWithResult(point)
            }
        }

        binding.clearButton.setOnClickListener { btn ->
            ExpressiveMotion.springPop(btn, downScale = 0.94f) {
                binding.enableSwitch.setOnCheckedChangeListener(null)
                binding.enableSwitch.isChecked = false
                attachSwitchListener()
                if (directMode && targetPkg.isNotBlank()) {
                    BLocationManager.disableFakeLocation(userId, targetPkg)
                    LocationMotionPrefs.clearClone(userId, targetPkg, this)
                }
                currentPlaceLabel = ""
                updateToolLabels()
                updateSubtitle(false)
                toast(getString(R.string.fake_location_cleared))
            }
        }
    }

    private fun showSaveFavoriteDialog() {
        val defaultName = currentPlaceLabel.ifBlank {
            binding.searchInput.text?.toString()?.trim().orEmpty()
                .ifEmpty { String.format(Locale.US, "%.4f, %.4f", point.latitude, point.longitude) }
        }
        MaterialDialog(this).show {
            title(res = R.string.fake_location_save_fav_title)
            input(hintRes = R.string.fake_location_fav_name_hint, prefill = defaultName, allowEmpty = false) { _, text ->
                val name = text.toString().trim()
                LocationFavoritesStore.add(this@FollowMyLocationOverlay, name, point.latitude, point.longitude)
                currentPlaceLabel = name
                if (directMode && targetPkg.isNotBlank()) {
                    LocationMotionPrefs.setPlaceLabel(userId, targetPkg, name, this@FollowMyLocationOverlay)
                    updateSubtitle(binding.enableSwitch.isChecked)
                }
                updateCoords()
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
                moveMapTo(chosen.lat, chosen.lon, chosen.name, zoom = 14.5)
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
        if (targetPkg.isBlank()) return
        val values = floatArrayOf(0f, 15f, 50f, 200f, 500f, 1000f)
        val labels = arrayOf(
            getString(R.string.fake_location_radius_exact),
            "±15 m",
            "±50 m",
            "±200 m",
            "±500 m",
            "±1000 m"
        )
        val current = LocationMotionPrefs.getConfig(userId, targetPkg, this).radiusMeters
        val checked = values.indexOfFirst { abs(it - current) < 1f }.coerceAtLeast(0)
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.fake_location_radius_title)
            .setSingleChoiceItems(labels, checked) { dialog, which ->
                LocationMotionPrefs.setRadiusMeters(userId, targetPkg, values[which], this)
                updateToolLabels()
                dialog.dismiss()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun showMoveModePicker() {
        if (targetPkg.isBlank()) return
        val modes = intArrayOf(
            LocationMotionPrefs.MOVE_STATIC,
            LocationMotionPrefs.MOVE_WALK,
            LocationMotionPrefs.MOVE_CYCLE,
            LocationMotionPrefs.MOVE_DRIVE
        )
        val labels = arrayOf(
            getString(R.string.fake_location_mode_static_desc),
            getString(R.string.fake_location_mode_walk_desc),
            getString(R.string.fake_location_mode_cycle_desc),
            getString(R.string.fake_location_mode_drive_desc)
        )
        val current = LocationMotionPrefs.getConfig(userId, targetPkg, this).moveMode
        val checked = modes.indexOf(current).coerceAtLeast(0)
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.fake_location_mode_title)
            .setSingleChoiceItems(labels, checked) { dialog, which ->
                LocationMotionPrefs.setMoveMode(userId, targetPkg, modes[which], this)
                updateToolLabels()
                dialog.dismiss()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private data class Place(val name: String, val lat: Double, val lon: Double)

    private fun setupSearch() {
        binding.searchButton.setOnClickListener { runSearch() }
        binding.searchInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                runSearch()
                true
            } else {
                false
            }
        }
    }

    private fun runSearch() {
        val query = binding.searchInput.text?.toString()?.trim().orEmpty()
        if (query.isEmpty()) return
        hideKeyboard()

        // Allow direct "lat, lon" coordinate input (e.g. "31.5204, 74.3587")
        val coordParts = query.split(",", " ").mapNotNull { it.trim().toDoubleOrNull() }
        if (coordParts.size == 2 && coordParts[0] in -90.0..90.0 && coordParts[1] in -180.0..180.0) {
            binding.searchResultsCard.visibility = View.GONE
            moveMapTo(coordParts[0], coordParts[1], "", zoom = 15.0)
            return
        }

        showSearchMessage(getString(R.string.fake_location_searching))
        thread {
            val places = searchNominatim(query) ?: searchGeocoder(query)
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                when {
                    places == null -> showSearchMessage(getString(R.string.fake_location_search_failed))
                    places.isEmpty() -> showSearchMessage(getString(R.string.fake_location_search_no_result))
                    else -> showSearchResults(places)
                }
            }
        }
    }

    /** OpenStreetMap Nominatim: zero API key needed. */
    private fun searchNominatim(query: String): List<Place>? {
        return try {
            val url = URL(
                "https://nominatim.openstreetmap.org/search?format=jsonv2&limit=6&q=" +
                    URLEncoder.encode(query, "UTF-8")
            )
            val conn = url.openConnection() as HttpURLConnection
            conn.connectTimeout = 8000
            conn.readTimeout = 8000
            conn.setRequestProperty("User-Agent", "SwiftSpace/1.1.0 (virtual location picker)")
            conn.setRequestProperty("Accept-Language", Locale.getDefault().toLanguageTag())
            if (conn.responseCode != 200) return null
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val array = JSONArray(body)
            (0 until array.length()).map { i ->
                val obj = array.getJSONObject(i)
                Place(obj.optString("display_name"), obj.getDouble("lat"), obj.getDouble("lon"))
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun searchGeocoder(query: String): List<Place>? {
        return try {
            @Suppress("DEPRECATION")
            val addresses = Geocoder(this, Locale.getDefault()).getFromLocationName(query, 6)
                ?: return emptyList()
            addresses.map { addr ->
                Place(addr.getAddressLine(0) ?: query, addr.latitude, addr.longitude)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun showSearchMessage(message: String) {
        binding.searchResults.removeAllViews()
        binding.searchResults.addView(searchRow(message, null))
        binding.searchResultsCard.visibility = View.VISIBLE
    }

    private fun showSearchResults(places: List<Place>) {
        binding.searchResults.removeAllViews()
        places.forEach { place ->
            val shortLabel = place.name.substringBefore(",").trim().take(28)
            binding.searchResults.addView(searchRow(place.name) {
                moveMapTo(place.lat, place.lon, shortLabel, zoom = 14.5)
                binding.searchResultsCard.visibility = View.GONE
            })
        }
        binding.searchResultsCard.visibility = View.VISIBLE
    }

    private fun searchRow(text: String, onClick: (() -> Unit)?): TextView {
        val density = resources.displayMetrics.density
        return TextView(this).apply {
            this.text = text
            textSize = 13.5f
            setTextColor(ContextCompat.getColor(context, R.color.primary_text))
            setPadding(
                (16 * density).toInt(), (12 * density).toInt(),
                (16 * density).toInt(), (12 * density).toInt()
            )
            minHeight = (48 * density).toInt()
            gravity = android.view.Gravity.CENTER_VERTICAL
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            if (onClick != null) {
                isClickable = true
                isFocusable = true
                setOnClickListener { onClick() }
            }
        }
    }

    private fun moveMapTo(lat: Double, lon: Double, label: String, zoom: Double) {
        point = GeoPoint(lat, lon)
        currentPlaceLabel = label
        marker.position = point
        binding.map.controller.setCenter(point)
        binding.map.controller.setZoom(zoom)
        binding.map.invalidate()
        updateCoords()
        persistPointIfEnabled()
    }

    private fun updateCoords() {
        val coordStr = String.format(Locale.US, "%.5f, %.5f", point.latitude, point.longitude)
        binding.coordsText.text = if (currentPlaceLabel.isNotBlank()) {
            "$currentPlaceLabel · $coordStr"
        } else {
            coordStr
        }
    }

    private fun hideKeyboard() {
        val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
        window.peekDecorView()?.let { imm.hideSoftInputFromWindow(it.windowToken, 0) }
    }

    private fun finishWithResult(geoPoint: GeoPoint) {
        val result = Intent()
        result.putExtra("latitude", geoPoint.latitude)
        result.putExtra("longitude", geoPoint.longitude)
        if (targetPkg.isNotBlank()) result.putExtra("pkg", targetPkg)
        setResult(Activity.RESULT_OK, result)
        hideKeyboard()
        finish()
    }

    override fun onResume() {
        super.onResume()
        binding.map.onResume()
    }

    override fun onPause() {
        super.onPause()
        binding.map.onPause()
    }

    companion object {
        private const val KEY_LAT = "lat"
        private const val KEY_LON = "lon"
        private const val DEFAULT_LAT = 35.6762
        private const val DEFAULT_LON = 139.6503
        const val EXTRA_USER_ID = "userId"
        const val EXTRA_PACKAGE = "packageName"
        const val EXTRA_APP_NAME = "appName"
        const val EXTRA_DIRECT_MODE = "directMode"

        fun startForClone(context: Context, userId: Int, packageName: String, appName: String) {
            val intent = Intent(context, FollowMyLocationOverlay::class.java)
                .putExtra(EXTRA_USER_ID, userId)
                .putExtra(EXTRA_PACKAGE, packageName)
                .putExtra(EXTRA_APP_NAME, appName)
                .putExtra(EXTRA_DIRECT_MODE, true)
            context.startActivity(intent)
        }
    }
}
