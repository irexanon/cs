package com.onebitmonochrome.blacksbbox.view.setting

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.ViewGroup
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updateLayoutParams
import com.onebitmonochrome.blacksbbox.R
import com.onebitmonochrome.blacksbbox.databinding.ActivitySelfCheckBinding
import com.onebitmonochrome.blacksbbox.util.ExpressiveMotion
import com.onebitmonochrome.blacksbbox.util.SelfCheck
import com.onebitmonochrome.blacksbbox.util.inflate
import com.onebitmonochrome.blacksbbox.util.toast
import com.onebitmonochrome.blacksbbox.view.base.BaseActivity
import com.onebitmonochrome.blacksbbox.view.log.LogActivity
import kotlin.concurrent.thread

class SelfCheckActivity : BaseActivity() {

    private val binding: ActivitySelfCheckBinding by inflate()
    private var lastReport: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(binding.root)
        initToolbar(binding.toolbarLayout.toolbar, R.string.self_check_title, showBack = true)

        val baseBottom = (binding.bottomActions.layoutParams as ViewGroup.MarginLayoutParams).bottomMargin
        ViewCompat.setOnApplyWindowInsetsListener(binding.selfCheckRoot) { _, insets ->
            val nav = insets.getInsets(WindowInsetsCompat.Type.navigationBars())
            binding.bottomActions.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                bottomMargin = baseBottom + nav.bottom
            }
            insets
        }
        ViewCompat.requestApplyInsets(binding.selfCheckRoot)

        binding.reportText.text = getString(R.string.self_check_running)
        thread {
            val report = SelfCheck.run(this)
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                lastReport = report
                binding.reportText.text = report
            }
        }

        binding.btnCopy.setOnClickListener { btn ->
            ExpressiveMotion.springPop(btn, downScale = 0.92f)
            if (lastReport.isNotEmpty()) {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("SwiftSpace Self-Check", lastReport))
                toast(R.string.self_check_copied)
            }
        }

        binding.btnLogs.setOnClickListener { btn ->
            ExpressiveMotion.springPop(btn, downScale = 0.92f) {
                LogActivity.start(this)
            }
        }

        binding.btnShare.setOnClickListener { btn ->
            ExpressiveMotion.springPop(btn, downScale = 0.92f)
            if (lastReport.isNotEmpty()) {
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, "SwiftSpace Diagnostics Report")
                    putExtra(Intent.EXTRA_TEXT, lastReport)
                }
                startActivity(Intent.createChooser(intent, getString(R.string.self_check_share)))
            }
        }
    }

    companion object {
        fun start(context: Context) {
            context.startActivity(Intent(context, SelfCheckActivity::class.java))
        }
    }
}
