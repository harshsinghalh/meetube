package com.newtube.mobile.ui.hable

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Test-only stand-in. The actual profile store is part of the host APK. */
class JoyrideProfileGate : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        check(isOrderedBroadcast && intent.action == "lighting.joyride.CHECK_PROFILE")
        check(intent.extras == null)
        resultCode = if (approved) Activity.RESULT_OK else Activity.RESULT_CANCELED
    }

    companion object {
        var approved = false
    }
}
