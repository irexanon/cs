package com.aiyakuaile.clonespace.engine.proxy;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

/**
 * Bridge trampoline for clone root launches, modeled on the task
 * identity shape used by shipping clone engines: the host never
 * launches the stub directly. This activity (own process, own
 * affinity, excluded from recents) starts the shadow stub intent
 * with NEW_TASK|MULTIPLE_TASK and finishes immediately, so the
 * resulting task's base intent is the shadow itself.
 */
public class ProxyBridgeActivity extends Activity {

    public static final String EXTRA_SHADOW = "clonespace.bridge.shadow";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        try {
            Intent shadow = getIntent() != null
                    ? (Intent) getIntent().getParcelableExtra(EXTRA_SHADOW) : null;
            if (shadow != null) {
                shadow.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                        | Intent.FLAG_ACTIVITY_MULTIPLE_TASK
                        | Intent.FLAG_ACTIVITY_NO_ANIMATION);
                startActivity(shadow);
            }
        } catch (Throwable ignored) {
        }
        finish();
        overridePendingTransition(0, 0);
    }
}
