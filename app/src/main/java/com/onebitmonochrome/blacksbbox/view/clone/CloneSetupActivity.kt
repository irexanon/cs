package com.onebitmonochrome.blacksbbox.view.clone

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.ViewGroup
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updateLayoutParams
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.onebitmonochrome.blacksbbox.R
import com.onebitmonochrome.blacksbbox.databinding.ActivityCloneSetupBinding
import com.onebitmonochrome.blacksbbox.util.ExpressiveMotion
import com.onebitmonochrome.blacksbbox.util.inflate
import com.onebitmonochrome.blacksbbox.view.base.BaseActivity
import top.niunaijun.blackbox.fake.device.DevicePresets

/**
 * Exact Clone App Pro "Custom" pre-clone screen:
 * customize clone name, icon, device privacy preset, and location privacy toggle before cloning.
 */
class CloneSetupActivity : BaseActivity() {

    private val binding: ActivityCloneSetupBinding by inflate()
    private var packageNameArg: String = ""
    private var customIconUri: Uri? = null
    private var selectedPresetIndex: Int = -1
    private var openLocationAfterClone: Boolean = false

    private val photoPickerLauncher =
        registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) {
                customIconUri = uri
                binding.imgCloneIcon.setImageURI(uri)
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(binding.root)
        initToolbar(binding.toolbarLayout.toolbar, R.string.clone_setup_title, showBack = true)

        packageNameArg = intent.getStringExtra(EXTRA_PACKAGE_NAME).orEmpty()
        val defaultName = intent.getStringExtra(EXTRA_APP_NAME).orEmpty().ifBlank { packageNameArg }
        if (packageNameArg.isBlank()) {
            finish()
            return
        }

        val baseBottom = (binding.bottomBar.layoutParams as ViewGroup.MarginLayoutParams).bottomMargin
        ViewCompat.setOnApplyWindowInsetsListener(binding.setupRoot) { _, insets ->
            val nav = insets.getInsets(WindowInsetsCompat.Type.navigationBars())
            binding.bottomBar.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                bottomMargin = baseBottom + nav.bottom
            }
            insets
        }
        ViewCompat.requestApplyInsets(binding.setupRoot)

        binding.inputCloneName.setText(defaultName)
        binding.inputCloneName.setSelection(defaultName.length)

        runCatching {
            val icon = packageManager.getApplicationIcon(packageNameArg)
            binding.imgCloneIcon.setImageDrawable(icon)
        }

        binding.btnClearName.setOnClickListener {
            binding.inputCloneName.setText("")
            binding.inputCloneName.requestFocus()
        }

        binding.btnChangeIcon.setOnClickListener {
            photoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }

        binding.rowDevicePrivacy.setOnClickListener {
            showDevicePresetPicker()
        }

        binding.rowLocationPrivacy.setOnClickListener {
            openLocationAfterClone = !openLocationAfterClone
            binding.locationPrivacySubtitle.text = if (openLocationAfterClone) {
                getString(R.string.location_privacy_after_clone)
            } else {
                getString(R.string.location_privacy_subtitle)
            }
        }

        binding.btnCloneInstall.setOnClickListener { btn ->
            ExpressiveMotion.springPop(btn, downScale = 0.96f) {
                val chosenName = binding.inputCloneName.text?.toString()?.trim().orEmpty()
                val data = Intent().apply {
                    putExtra(EXTRA_PACKAGE_NAME, packageNameArg)
                    putExtra(EXTRA_CUSTOM_NAME, chosenName)
                    customIconUri?.let { putExtra(EXTRA_CUSTOM_ICON_URI, it.toString()) }
                    putExtra(EXTRA_DEVICE_PRESET_INDEX, selectedPresetIndex)
                    putExtra(EXTRA_OPEN_LOCATION_AFTER, openLocationAfterClone)
                }
                setResult(Activity.RESULT_OK, data)
                finish()
            }
        }
    }

    private fun showDevicePresetPicker() {
        val presets = DevicePresets.all()
        val labels = Array(presets.size + 1) { i ->
            if (i == 0) getString(R.string.device_privacy_default) else presets[i - 1].marketName
        }
        val checked = if (selectedPresetIndex >= 0) selectedPresetIndex + 1 else 0
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.device_privacy_title)
            .setSingleChoiceItems(labels, checked) { dialog, which ->
                selectedPresetIndex = if (which == 0) -1 else which - 1
                binding.devicePrivacySubtitle.text = if (selectedPresetIndex >= 0) {
                    presets[selectedPresetIndex].marketName
                } else {
                    getString(R.string.device_privacy_subtitle)
                }
                dialog.dismiss()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    companion object {
        const val EXTRA_PACKAGE_NAME = "package_name"
        const val EXTRA_APP_NAME = "app_name"
        const val EXTRA_CUSTOM_NAME = "custom_name"
        const val EXTRA_CUSTOM_ICON_URI = "custom_icon_uri"
        const val EXTRA_DEVICE_PRESET_INDEX = "device_preset_index"
        const val EXTRA_OPEN_LOCATION_AFTER = "open_location_after"

        fun intent(context: Context, packageName: String, appName: String): Intent {
            return Intent(context, CloneSetupActivity::class.java).apply {
                putExtra(EXTRA_PACKAGE_NAME, packageName)
                putExtra(EXTRA_APP_NAME, appName)
            }
        }
    }
}
