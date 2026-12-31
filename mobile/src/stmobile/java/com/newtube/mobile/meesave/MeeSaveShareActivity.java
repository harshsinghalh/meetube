package com.newtube.mobile.meesave;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Toast;

public final class MeeSaveShareActivity extends Activity {
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        try {
            Intent in = getIntent();
            if (!Intent.ACTION_SEND.equals(in.getAction()) || !"text/plain".equals(in.getType())) return;
            String link = MeeSaveEntry.extract(in.getStringExtra(Intent.EXTRA_TEXT));
            if (link != null) MeeSaveEntry.launch(this, link, false);
            else Toast.makeText(this, "Share one public HTTPS media link.", Toast.LENGTH_SHORT).show();
        } catch (RuntimeException invalid) {
            // An untrusted sender can supply malformed extras. Do not log the payload.
        } finally { finish(); }
    }
}
