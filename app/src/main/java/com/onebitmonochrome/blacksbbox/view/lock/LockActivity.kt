package com.onebitmonochrome.blacksbbox.view.lock

import android.content.Context
import android.content.Intent
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.WindowManager
import android.view.animation.AnimationUtils
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.lifecycle.lifecycleScope
import com.onebitmonochrome.blacksbbox.R
import com.onebitmonochrome.blacksbbox.util.AppLockManager
import com.onebitmonochrome.blacksbbox.util.ExpressiveMotion
import com.onebitmonochrome.blacksbbox.view.base.BaseActivity
import com.onebitmonochrome.blacksbbox.view.main.MainActivity
import kotlinx.coroutines.launch
import top.niunaijun.blackbox.BlackBoxCore
import java.util.concurrent.Executors

/**
 * PIN / Biometric gate for SwiftSpace host UI, shortcuts, and locked individual clones.
 */
class LockActivity : BaseActivity() {

    companion object {
        const val EXTRA_MODE = "mode"
        const val EXTRA_NEXT_MAIN = "next_main"
        const val EXTRA_SHORTCUT_PKG = "shortcut_pkg"
        const val EXTRA_SHORTCUT_USER_ID = "shortcut_user_id"
        const val EXTRA_CUSTOM_SUBTITLE = "custom_subtitle"
        const val EXTRA_ENABLE_HOST_LOCK = "enable_host_lock"

        const val MODE_UNLOCK = "unlock"
        const val MODE_SETUP = "setup"
        const val MODE_VERIFY = "verify"
        const val MODE_CHANGE = "change"

        fun unlockIntent(context: Context): Intent =
            Intent(context, LockActivity::class.java).putExtra(EXTRA_MODE, MODE_UNLOCK)

        fun setupIntent(context: Context, enableHostLock: Boolean = true): Intent =
            Intent(context, LockActivity::class.java)
                .putExtra(EXTRA_MODE, MODE_SETUP)
                .putExtra(EXTRA_ENABLE_HOST_LOCK, enableHostLock)

        fun verifyIntent(context: Context, subtitle: String? = null): Intent =
            Intent(context, LockActivity::class.java)
                .putExtra(EXTRA_MODE, MODE_VERIFY)
                .apply { if (!subtitle.isNullOrBlank()) putExtra(EXTRA_CUSTOM_SUBTITLE, subtitle) }

        fun changeIntent(context: Context): Intent =
            Intent(context, LockActivity::class.java).putExtra(EXTRA_MODE, MODE_CHANGE)
    }

    private enum class Step { VERIFY, SETUP_ENTER, SETUP_CONFIRM }

    private lateinit var mode: String
    private lateinit var step: Step
    private val entered = StringBuilder()
    private var firstPin: String? = null
    private var dotCount = AppLockManager.MAX_PIN_LENGTH
    private var biometricSignal: CancellationSignal? = null
    private var finished = false

    private lateinit var titleView: TextView
    private lateinit var subtitleView: TextView
    private lateinit var errorView: TextView
    private lateinit var dotsView: LinearLayout
    private lateinit var nextButton: Button
    private lateinit var biometricKey: ImageView
    private val keyViews = mutableListOf<View>()
    private val handler = Handler(Looper.getMainLooper())

    private val countdownRunnable = object : Runnable {
        override fun run() {
            val remaining = AppLockManager.lockoutRemainingMs(this@LockActivity)
            if (remaining > 0) {
                errorView.text = getString(R.string.app_lock_lockout, (remaining + 999) / 1000)
                setKeypadEnabled(false)
                handler.postDelayed(this, 500)
            } else {
                errorView.text = ""
                setKeypadEnabled(true)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        setContentView(R.layout.activity_lock)

        mode = intent.getStringExtra(EXTRA_MODE) ?: MODE_UNLOCK
        if (mode == MODE_UNLOCK) AppLockManager.markLocked()
        step = if (mode == MODE_SETUP) Step.SETUP_ENTER else Step.VERIFY

        titleView = findViewById(R.id.lock_title)
        subtitleView = findViewById(R.id.lock_subtitle)
        errorView = findViewById(R.id.lock_error)
        dotsView = findViewById(R.id.pin_dots)
        nextButton = findViewById(R.id.lock_next)
        biometricKey = findViewById(R.id.key_biometric)

        val digitIds = listOf(
            R.id.key_1, R.id.key_2, R.id.key_3, R.id.key_4, R.id.key_5,
            R.id.key_6, R.id.key_7, R.id.key_8, R.id.key_9, R.id.key_0
        )
        digitIds.forEachIndexed { index, id ->
            val digit = if (index == 9) 0 else index + 1
            val view = findViewById<View>(id)
            view.setOnClickListener { v ->
                ExpressiveMotion.springPop(v, downScale = 0.88f)
                onDigit(digit)
            }
            keyViews.add(view)
        }

        val deleteKey = findViewById<View>(R.id.key_delete)
        deleteKey.setOnClickListener { v ->
            ExpressiveMotion.springPop(v, downScale = 0.88f)
            onDelete()
        }
        keyViews.add(deleteKey)

        biometricKey.setOnClickListener { v ->
            ExpressiveMotion.springPop(v, downScale = 0.88f)
            showBiometricPrompt()
        }
        nextButton.setOnClickListener { onSetupNext() }

        if (mode == MODE_UNLOCK) {
            findViewById<TextView>(R.id.lock_forgot).visibility = View.VISIBLE
        }

        renderStep()
        updateBiometricKey()
        handler.post(countdownRunnable)

        if (step == Step.VERIFY && canUseBiometric()) {
            showBiometricPrompt()
        }
    }

    override fun onDestroy() {
        handler.removeCallbacks(countdownRunnable)
        biometricSignal?.cancel()
        super.onDestroy()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (mode == MODE_UNLOCK) {
            moveTaskToBack(true)
        } else {
            setResult(RESULT_CANCELED)
            finish()
        }
    }

    private fun canUseBiometric(): Boolean =
        AppLockManager.isBiometricEnabled(this) && AppLockManager.isBiometricAvailable(this)

    private fun updateBiometricKey() {
        biometricKey.visibility =
            if (step == Step.VERIFY && canUseBiometric()) View.VISIBLE else View.INVISIBLE
    }

    private fun renderStep() {
        entered.clear()
        errorView.text = ""
        val customSubtitle = intent.getStringExtra(EXTRA_CUSTOM_SUBTITLE)
        when (step) {
            Step.VERIFY -> {
                titleView.setText(
                    if (mode == MODE_UNLOCK) R.string.app_lock_unlock_title
                    else R.string.app_lock_verify_title
                )
                if (!customSubtitle.isNullOrBlank()) {
                    subtitleView.text = customSubtitle
                } else {
                    subtitleView.setText(R.string.app_lock_enter_pin)
                }
                dotCount = AppLockManager.pinLength(this)
                nextButton.visibility = View.GONE
            }
            Step.SETUP_ENTER -> {
                titleView.setText(R.string.app_lock_set_title)
                subtitleView.setText(R.string.app_lock_set_subtitle)
                dotCount = AppLockManager.MAX_PIN_LENGTH
                nextButton.visibility = View.VISIBLE
                nextButton.isEnabled = false
            }
            Step.SETUP_CONFIRM -> {
                titleView.setText(R.string.app_lock_confirm_title)
                subtitleView.setText(R.string.app_lock_confirm_subtitle)
                dotCount = firstPin?.length ?: AppLockManager.MIN_PIN_LENGTH
                nextButton.visibility = View.GONE
            }
        }
        buildDots()
        updateBiometricKey()
    }

    private fun buildDots() {
        dotsView.removeAllViews()
        val density = resources.displayMetrics.density
        repeat(dotCount) {
            val dot = View(this)
            val size = (14 * density).toInt()
            val params = LinearLayout.LayoutParams(size, size)
            params.marginStart = (7 * density).toInt()
            params.marginEnd = (7 * density).toInt()
            dot.layoutParams = params
            dot.setBackgroundResource(R.drawable.bg_pin_dot_empty)
            dotsView.addView(dot)
        }
        refreshDots()
    }

    private fun refreshDots() {
        for (i in 0 until dotsView.childCount) {
            dotsView.getChildAt(i).setBackgroundResource(
                if (i < entered.length) R.drawable.bg_pin_dot_filled
                else R.drawable.bg_pin_dot_empty
            )
        }
        if (step == Step.SETUP_ENTER) {
            nextButton.isEnabled = entered.length >= AppLockManager.MIN_PIN_LENGTH
        }
    }

    private fun setKeypadEnabled(enabled: Boolean) {
        keyViews.forEach { it.isEnabled = enabled }
    }

    private fun onDigit(digit: Int) {
        if (AppLockManager.lockoutRemainingMs(this) > 0) return
        if (entered.length >= dotCount) return
        entered.append(digit)
        errorView.text = ""
        refreshDots()

        when (step) {
            Step.VERIFY -> {
                if (entered.length == dotCount) {
                    val pin = entered.toString()
                    if (AppLockManager.verifyPin(this, pin)) {
                        onVerified()
                    } else {
                        val lockout = AppLockManager.recordFailedAttempt(this)
                        entered.clear()
                        refreshDots()
                        shake()
                        if (lockout > 0) {
                            handler.post(countdownRunnable)
                        } else {
                            errorView.setText(R.string.app_lock_wrong_pin)
                        }
                    }
                }
            }
            Step.SETUP_ENTER -> {
                if (entered.length == AppLockManager.MAX_PIN_LENGTH) {
                    onSetupNext()
                }
            }
            Step.SETUP_CONFIRM -> {
                if (entered.length == dotCount) {
                    if (entered.toString() == firstPin) {
                        val enableHost = intent.getBooleanExtra(EXTRA_ENABLE_HOST_LOCK, true)
                        AppLockManager.setPin(this, entered.toString(), enableHost)
                        setResult(RESULT_OK)
                        finish()
                    } else {
                        entered.clear()
                        refreshDots()
                        shake()
                        errorView.setText(R.string.app_lock_mismatch)
                    }
                }
            }
        }
    }

    private fun onDelete() {
        if (entered.isNotEmpty()) {
            entered.deleteCharAt(entered.length - 1)
            refreshDots()
        }
    }

    private fun onSetupNext() {
        if (entered.length < AppLockManager.MIN_PIN_LENGTH) return
        firstPin = entered.toString()
        step = Step.SETUP_CONFIRM
        renderStep()
    }

    private fun onVerified() {
        if (finished) return
        when (mode) {
            MODE_UNLOCK -> {
                finished = true
                AppLockManager.markUnlocked()
                val pkg = intent.getStringExtra(EXTRA_SHORTCUT_PKG)
                if (pkg != null) {
                    val userId = intent.getIntExtra(EXTRA_SHORTCUT_USER_ID, 0)
                    lifecycleScope.launch {
                        BlackBoxCore.get().launchApk(pkg, userId)
                        finish()
                    }
                } else {
                    if (intent.getBooleanExtra(EXTRA_NEXT_MAIN, false)) {
                        MainActivity.start(this)
                    }
                    finish()
                }
            }
            MODE_CHANGE -> {
                step = Step.SETUP_ENTER
                firstPin = null
                renderStep()
            }
            else -> {
                finished = true
                setResult(RESULT_OK)
                finish()
            }
        }
    }

    private fun shake() {
        val anim = AnimationUtils.loadAnimation(this, R.anim.shake)
        dotsView.startAnimation(anim)
    }

    private fun showBiometricPrompt() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        if (finished || step != Step.VERIFY || !canUseBiometric()) return
        biometricSignal?.cancel()
        val signal = CancellationSignal()
        biometricSignal = signal
        val builder = BiometricPrompt.Builder(this)
            .setTitle(getString(R.string.app_lock_biometric_title))
            .setSubtitle(getString(R.string.app_lock_biometric_subtitle))
            .setNegativeButton(getString(R.string.app_lock_use_pin), mainExecutor) { _, _ -> }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            builder.setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK)
        }
        val prompt = builder.build()
        prompt.authenticate(
            signal,
            Executors.newSingleThreadExecutor(),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                    runOnUiThread {
                        AppLockManager.verifyPinReset(this@LockActivity)
                        onVerified()
                    }
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                    // Fall back silently to PIN keypad
                }
            }
        )
    }
}
