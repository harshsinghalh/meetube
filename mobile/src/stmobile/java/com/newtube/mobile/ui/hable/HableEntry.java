package com.newtube.mobile.ui.hable;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;

/** Opened only by a deliberate tap on the assistant notification or compact lens. */
public final class HableEntry extends Activity {
    static Intent intent(Context context){
        return new Intent(context,HableEntry.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS);
    }
}
