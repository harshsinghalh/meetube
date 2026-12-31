package org.aurora.testshare;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

/** Test-only external caller. No permissions, no credentials, no download action. */
public final class Send extends Activity {
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        startActivity(new Intent(Intent.ACTION_SEND)
                .setType("text/plain")
                .setClassName("io.github.harshsinghalh.meetube.lighting",
                              "com.newtube.mobile.meesave.MeeSaveShareActivity")
                .putExtra(Intent.EXTRA_TEXT, "https://youtu.be/0123456789_"));
        finish();
    }
}
