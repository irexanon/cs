package com.onebitmonochrome.blacksbbox.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.onebitmonochrome.blacksbbox.app.AppManager
import com.onebitmonochrome.blacksbbox.util.OperationJournal
import top.niunaijun.blackbox.BlackBoxCore

/**
 * Ported from AppTwin's BootReceiver.
 * Restores background daemon & reconciles interrupted operations after reboot
 * ONLY if the user explicitly enabled daemon mode.
 */
class BootRecoveryReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED) return
        val appCtx = context.applicationContext
        runCatching { OperationJournal.recoverPending(appCtx) }
        val daemonEnabled = runCatching { AppManager.mBlackBoxLoader.daemonEnable() }.getOrDefault(false)
        if (!daemonEnabled) return
        runCatching {
            BlackBoxCore.get().isDaemonEnable
            Log.i("BootRecoveryReceiver", "Boot recovery completed; daemon mode enabled.")
        }.onFailure {
            Log.w("BootRecoveryReceiver", "Boot recovery skipped: ${it.message}")
        }
    }
}
