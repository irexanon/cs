package com.silospace.app.view.setting

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import com.silospace.app.R
import com.silospace.app.databinding.ActivityDeviceProfileEditorBinding
import com.silospace.engine.CloneSpaceCore
import com.silospace.engine.core.device.DeviceProfile
import com.silospace.app.util.VirtualCloneStore
import com.silospace.app.util.inflate
import com.silospace.app.util.toast
import com.silospace.app.view.base.BaseActivity
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/**
 * Manual editor for device identity (brand/model/hardware + ANDROID_ID, IMEI,
 * IMSI, ICCID, MAC, serial, carrier). Supports both space-level defaults
 * (packageName == null) and per-app overrides (packageName != null).
 */
class DeviceProfileEditorActivity : BaseActivity() {

    private val viewBinding: ActivityDeviceProfileEditorBinding by inflate()

    private var userId: Int = 0
    private var targetPackage: String? = null
    private var appName: String? = null
    private lateinit var workingProfile: DeviceProfile

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(viewBinding.root)

        userId = intent.getIntExtra(EXTRA_USER_ID, 0)
        targetPackage = intent.getStringExtra(EXTRA_PACKAGE)?.takeIf { it.isNotBlank() }
        appName = intent.getStringExtra(EXTRA_APP_NAME)?.takeIf { it.isNotBlank() }

        initToolbar(viewBinding.toolbarLayout.toolbar, R.string.device_editor_title, true)

        val core = CloneSpaceCore.get()
        workingProfile = if (targetPackage != null) {
            core.getDeviceProfile(userId, targetPackage).copy()
        } else {
            core.getDeviceProfile(userId).copy()
        }

        updateHeaderStatus()
        bindProfileToInputs(workingProfile)

        viewBinding.btnPickModel.setOnClickListener { showModelCatalogPicker() }
        viewBinding.btnRandomizeIds.setOnClickListener {
            readInputsInto(workingProfile)
            workingProfile.randomizeIdentifiers()
            bindProfileToInputs(workingProfile)
            toast(R.string.device_editor_randomized)
        }
        viewBinding.btnResetDefault.setOnClickListener {
            val pkg = targetPackage ?: return@setOnClickListener
            MaterialAlertDialogBuilder(this)
                .setTitle(R.string.device_editor_reset_default)
                .setMessage(R.string.device_editor_reset_confirm)
                .setPositiveButton(R.string.done) { _, _ ->
                    CloneSpaceCore.get().deleteAppDeviceProfile(userId, pkg)
                    CloneSpaceCore.get().stopPackage(pkg, userId)
                    toast(R.string.device_editor_reset_done)
                    finish()
                }
                .setNegativeButton(R.string.cancel, null)
                .show()
        }

        viewBinding.btnSaveOnly.setOnClickListener { saveProfile(stopAfter = false) }
        viewBinding.btnSaveRestart.setOnClickListener { saveProfile(stopAfter = true) }
    }

    private fun updateHeaderStatus() {
        val displaySpaceId = if (VirtualCloneStore.isSlotUserId(userId)) {
            VirtualCloneStore.findSpaceForSlot(this, userId)
        } else {
            userId
        }
        val spaceLabel = getString(R.string.space_name, displaySpaceId + 1)
        val pkg = targetPackage
        if (pkg != null) {
            val label = appName ?: pkg
            viewBinding.scopeTitle.text = "$label · $spaceLabel"
            val hasOverride = CloneSpaceCore.get().hasAppDeviceProfile(userId, pkg)
            viewBinding.scopeStatus.setText(
                if (hasOverride) R.string.device_editor_status_custom
                else R.string.device_editor_status_inherited
            )
            viewBinding.btnResetDefault.visibility = if (hasOverride) View.VISIBLE else View.GONE
        } else {
            viewBinding.scopeTitle.text = getString(R.string.device_editor_space_scope, spaceLabel)
            viewBinding.scopeStatus.setText(R.string.device_editor_space_hint)
            viewBinding.btnResetDefault.visibility = View.GONE
        }
    }

    private fun bindProfileToInputs(p: DeviceProfile) {
        viewBinding.inputBrand.setText(p.brand.orEmpty())
        viewBinding.inputManufacturer.setText(p.manufacturer.orEmpty())
        viewBinding.inputModel.setText(p.model.orEmpty())
        viewBinding.inputDevice.setText(p.device.orEmpty())
        viewBinding.inputProduct.setText(p.product.orEmpty())
        viewBinding.inputHardware.setText(p.hardware.orEmpty())
        viewBinding.inputAndroidId.setText(p.androidId.orEmpty())
        viewBinding.inputImei.setText(p.imei.orEmpty())
        viewBinding.inputImei2.setText(p.imei2.orEmpty())
        viewBinding.inputImsi.setText(p.imsi.orEmpty())
        viewBinding.inputIccid.setText(p.iccid.orEmpty())
        viewBinding.inputMac.setText(p.macAddress.orEmpty())
        viewBinding.inputSerial.setText(p.serial.orEmpty())
        viewBinding.inputOperatorNumeric.setText(p.operatorNumeric.orEmpty())
        viewBinding.inputOperatorName.setText(p.operatorName.orEmpty())
        viewBinding.inputOaid.setText(p.effectiveOaid().orEmpty())
        viewBinding.inputGaid.setText(p.effectiveGaid().orEmpty())
        viewBinding.inputBtMac.setText(p.effectiveBluetoothMac().orEmpty())
        viewBinding.inputBtName.setText(p.effectiveBluetoothName().orEmpty())
        viewBinding.inputWifiSsid.setText(p.effectiveWifiSsid().orEmpty())
        viewBinding.inputWifiBssid.setText(p.effectiveWifiBssid().orEmpty())
        viewBinding.inputPhoneNumber.setText(p.phoneNumber.orEmpty())
        viewBinding.inputSimCountryIso.setText(p.effectiveSimCountryIso().orEmpty())
    }

    private fun readInputsInto(p: DeviceProfile): Boolean {
        val brand = viewBinding.inputBrand.text?.toString()?.trim().orEmpty()
        val manufacturer = viewBinding.inputManufacturer.text?.toString()?.trim().orEmpty()
        val model = viewBinding.inputModel.text?.toString()?.trim().orEmpty()
        val device = viewBinding.inputDevice.text?.toString()?.trim().orEmpty()
        val product = viewBinding.inputProduct.text?.toString()?.trim().orEmpty()
        val hardware = viewBinding.inputHardware.text?.toString()?.trim().orEmpty()
        val androidId = viewBinding.inputAndroidId.text?.toString()?.trim().orEmpty()
        val imei = viewBinding.inputImei.text?.toString()?.trim().orEmpty()
        val imei2 = viewBinding.inputImei2.text?.toString()?.trim().orEmpty()
        val imsi = viewBinding.inputImsi.text?.toString()?.trim().orEmpty()
        val iccid = viewBinding.inputIccid.text?.toString()?.trim().orEmpty()
        val mac = viewBinding.inputMac.text?.toString()?.trim().orEmpty()
        val serial = viewBinding.inputSerial.text?.toString()?.trim().orEmpty()
        val opNumeric = viewBinding.inputOperatorNumeric.text?.toString()?.trim().orEmpty()
        val opName = viewBinding.inputOperatorName.text?.toString()?.trim().orEmpty()
        val oaid = viewBinding.inputOaid.text?.toString()?.trim().orEmpty()
        val gaid = viewBinding.inputGaid.text?.toString()?.trim().orEmpty()
        val btMac = viewBinding.inputBtMac.text?.toString()?.trim().orEmpty()
        val btName = viewBinding.inputBtName.text?.toString()?.trim().orEmpty()
        val wifiSsid = viewBinding.inputWifiSsid.text?.toString()?.trim().orEmpty()
        val wifiBssid = viewBinding.inputWifiBssid.text?.toString()?.trim().orEmpty()
        val phoneNumber = viewBinding.inputPhoneNumber.text?.toString()?.trim().orEmpty()
        val simCountryIso = viewBinding.inputSimCountryIso.text?.toString()?.trim()?.lowercase().orEmpty()

        if (brand.isEmpty() || model.isEmpty() || device.isEmpty() || androidId.isEmpty()
            || imei.isEmpty() || imsi.isEmpty() || mac.isEmpty()
        ) {
            toast(R.string.device_editor_required_error)
            return false
        }

        val modelChanged = brand != p.brand || model != p.model || device != p.device
        p.brand = brand
        p.manufacturer = manufacturer.ifEmpty { brand }
        p.model = model
        p.device = device
        p.product = product.ifEmpty { device }
        p.hardware = hardware.ifEmpty { "qcom" }
        if (modelChanged) {
            p.displayName = "${p.manufacturer} $model"
        }
        p.androidId = androidId
        p.imei = imei
        p.imei2 = imei2.ifEmpty { imei }
        p.imsi = imsi
        p.iccid = iccid
        p.simSerial = iccid
        p.macAddress = mac
        p.serial = serial
        p.operatorNumeric = opNumeric.ifEmpty { "46000" }
        p.operatorName = opName
        p.oaid = oaid.ifEmpty { p.effectiveOaid() }
        p.gaid = gaid.ifEmpty { p.effectiveGaid() }
        p.bluetoothMac = btMac.ifEmpty { p.effectiveBluetoothMac() }
        p.bluetoothName = btName.ifEmpty { p.effectiveBluetoothName() }
        p.wifiSsid = wifiSsid.ifEmpty { p.effectiveWifiSsid() }
        p.wifiBssid = wifiBssid.ifEmpty { p.effectiveWifiBssid() }
        p.phoneNumber = phoneNumber
        p.simCountryIso = simCountryIso.ifEmpty { p.effectiveSimCountryIso() }
        return true
    }

    private fun showModelCatalogPicker() {
        val names = Array(DeviceProfile.catalogSize()) { DeviceProfile.catalogDisplayName(it) }
        val current = workingProfile.catalogIndex()
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.device_profile_choose_title)
            .setSingleChoiceItems(names, current) { dialog, which ->
                dialog.dismiss()
                val generated = DeviceProfile.generate(which)
                // Keep user's current IDs if they only want to swap hardware model?
                // Generating fresh consistent TAC-matching IDs is cleaner & matches SettingFragment.
                workingProfile = generated
                bindProfileToInputs(workingProfile)
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun saveProfile(stopAfter: Boolean) {
        if (!readInputsInto(workingProfile)) return
        val core = CloneSpaceCore.get()
        val pkg = targetPackage
        if (pkg != null) {
            core.saveDeviceProfile(userId, pkg, workingProfile)
            if (stopAfter) {
                core.stopPackage(pkg, userId)
            }
        } else {
            core.saveDeviceProfile(userId, workingProfile)
            if (stopAfter) {
                core.killAllApps(userId)
            }
        }
        toast(if (stopAfter) R.string.device_editor_saved_stopped else R.string.device_editor_saved)
        finish()
    }

    companion object {
        private const val EXTRA_USER_ID = "userId"
        private const val EXTRA_PACKAGE = "packageName"
        private const val EXTRA_APP_NAME = "appName"

        fun startForSpace(context: Context, userId: Int) {
            context.startActivity(
                Intent(context, DeviceProfileEditorActivity::class.java)
                    .putExtra(EXTRA_USER_ID, userId)
            )
        }

        fun startForApp(context: Context, userId: Int, packageName: String, appName: String) {
            context.startActivity(
                Intent(context, DeviceProfileEditorActivity::class.java)
                    .putExtra(EXTRA_USER_ID, userId)
                    .putExtra(EXTRA_PACKAGE, packageName)
                    .putExtra(EXTRA_APP_NAME, appName)
            )
        }
    }
}
