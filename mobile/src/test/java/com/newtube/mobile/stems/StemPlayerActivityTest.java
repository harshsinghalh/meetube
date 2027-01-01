package com.newtube.mobile.stems;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.ConscryptMode;
import org.robolectric.RobolectricTestRunner;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@ConscryptMode(ConscryptMode.Mode.OFF)
@Config(sdk = 34, application = android.app.Application.class, qualifiers = "w360dp-h740dp-port-mdpi")
public class StemPlayerActivityTest {
    private static TextView find(View view, String prefix) {
        if (view instanceof TextView text && text.getText().toString().startsWith(prefix)) return text;
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                TextView result = find(group.getChildAt(i), prefix);
                if (result != null) return result;
            }
        }
        return null;
    }

    @Test public void pickerRejectsRawFileUriThenAllowsRetryAndClose() {
        try (var controller = Robolectric.buildActivity(StemPlayerActivity.class).setup()) {
            StemPlayerActivity activity = controller.get();
            View page = activity.getWindow().getDecorView();
            var picker = Shadows.shadowOf(activity).getNextStartedActivityForResult();
            assertEquals(Intent.ACTION_OPEN_DOCUMENT, picker.intent.getAction());
            assertEquals(View.GONE, find(page, "Play").getVisibility());
            activity.onActivityResult(picker.requestCode, Activity.RESULT_OK,
                    new Intent().setData(Uri.parse("file:///bad")));
            assertNotNull(find(page, "Choose a document"));
            find(page, "Open file").performClick();
            assertEquals(Intent.ACTION_OPEN_DOCUMENT,
                    Shadows.shadowOf(activity).getNextStartedActivity().getAction());
            find(page, "Close").performClick();
            assertTrue(activity.isFinishing());
        }
    }
}
