package com.newtube.mobile.ui.meetune;

import android.graphics.Bitmap;
import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.segmentation.Segmentation;
import com.google.mlkit.vision.segmentation.SegmentationMask;
import com.google.mlkit.vision.segmentation.Segmenter;
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions;
import java.nio.ByteOrder;
import java.util.concurrent.TimeUnit;

/** Bundled CPU model. Called only on the strip worker, never on a decoder callback or the UI thread. */
public final class OnDeviceMatte implements JoiSubject.Matte {
    private final Segmenter engine = Segmentation.getClient(new SelfieSegmenterOptions.Builder()
            .setDetectorMode(SelfieSegmenterOptions.SINGLE_IMAGE_MODE).build());

    @Override public float[] mask(Bitmap bitmap) throws Exception {
        SegmentationMask result = Tasks.await(engine.process(InputImage.fromBitmap(bitmap,0)),3,TimeUnit.SECONDS);
        if (result.getWidth()!=bitmap.getWidth() || result.getHeight()!=bitmap.getHeight()) return null;
        float[] mask = new float[result.getWidth()*result.getHeight()];
        result.getBuffer().order(ByteOrder.nativeOrder()).asFloatBuffer().get(mask);
        return mask;
    }

    @Override public void close() { engine.close(); }
}
