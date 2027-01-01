package com.newtube.mobile.ui.hable;

import android.app.Activity;
import android.app.KeyguardManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import com.newtube.mobile.ProfileLock;
import com.newtube.mobile.Profiles;

/**
 * Private, explicit receiver in the main process. Joyride never reads a stale
 * copy of the current profile or PIN status. The only reply is allow/deny.
 */
public final class JoyrideProfileGate extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent request) {
        if (!isOrderedBroadcast()) return;
        setResultCode(Activity.RESULT_CANCELED);
        if (!"lighting.joyride.CHECK_PROFILE".equals(request.getAction())) return;
        KeyguardManager lock = context.getSystemService(KeyguardManager.class);
        if (lock == null || lock.isKeyguardLocked() || Profiles.isKids()
                || ProfileLock.needsUnlockForCompanion(context)) return;
        HableService.stop(context);
        setResultCode(Activity.RESULT_OK);
    }
}
