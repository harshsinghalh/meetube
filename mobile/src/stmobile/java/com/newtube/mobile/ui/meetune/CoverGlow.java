package com.newtube.mobile.ui.meetune;

import android.graphics.Bitmap;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.util.LruCache;
import android.os.Build;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.card.MaterialCardView;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.newtube.mobile.ui.playback.MeeTunePlayerSkin;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * MEETUNE: a soft glow in each cover's own colour behind it (the hue covering most of the cover, as
 * the player's pill uses). Drawn by the list under its items, so no layout changes: every cover of the
 * list's items (big cards, tiles, song rows, Speed dial) found by its art id. A grey cover glows white.
 * Android 9+ (a blurred paint needs it); older phones keep plain covers.
 */
final class CoverGlow extends RecyclerView.ItemDecoration {
    private static final Map<Drawable, Integer> ACCENTS = new WeakHashMap<>();
    private final Paint mPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Rect mRect = new Rect();
    private final RectF mGlow = new RectF();
    private final Rect mClip = new Rect();
    private final float mDp;
    // One bounded cache across Home shelves, Search and Library. Only the alpha mask is
    // reduced to dp resolution. The artwork and rounded foreground remain full resolution.
    private static final LruCache<Long, Bitmap> MASKS = new LruCache<Long, Bitmap>(2 * 1024 * 1024) {
        @Override protected int sizeOf(Long key, Bitmap value) { return value.getAllocationByteCount(); }
    };
    private static final int BLUR = 14;
    private static final int PAD = 2 * BLUR;
    private static final Map<Bitmap, Sample> SAMPLES = new WeakHashMap<>();
    private final float mPad;
    private long mLastKey;
    private Bitmap mLastMask;

    private CoverGlow(float dp) {
        mDp = dp;
        mPad = PAD * dp;
    }

    // Different view holders and tabs can share a Glide bitmap. The pool may later reuse
    // that storage for another track, so a bitmap identity alone is not a safe cache key.
    private static final class Sample {
        final int generation, color;
        Sample(int generation, int color) {
            this.generation = generation;
            this.color = color;
        }
    }

    static int accent(Drawable cover) {
        if (cover instanceof BitmapDrawable drawable) {
            Bitmap bitmap = drawable.getBitmap();
            if (bitmap == null || bitmap.isRecycled() || bitmap.getConfig() == Bitmap.Config.HARDWARE)
                return 0xFFF2F2F2;
            int generation = bitmap.getGenerationId();
            Sample sample = SAMPLES.get(bitmap);
            if (sample == null || sample.generation != generation) {
                // Sample a private wrapper to avoid changing the on-screen drawable's bounds
                // and invalidating it inside a RecyclerView draw.
                BitmapDrawable copy = new BitmapDrawable(null, bitmap);
                sample = new Sample(generation, MeeTunePlayerSkin.accent(copy));
                SAMPLES.put(bitmap, sample);
            }
            return sample.color;
        }
        Integer color = ACCENTS.get(cover);
        if (color == null) {
            color = MeeTunePlayerSkin.accent(cover);
            ACCENTS.put(cover, color);
        }
        return color;
    }

    /** Once per list. */
    static void attach(RecyclerView list) {
        if (Build.VERSION.SDK_INT < 28) return;
        for (int i = 0; i < list.getItemDecorationCount(); i++) {
            if (list.getItemDecorationAt(i) instanceof CoverGlow) return;
        }
        list.addItemDecoration(new CoverGlow(list.getResources().getDisplayMetrics().density));
    }

    @Override
    public void onDraw(@NonNull Canvas canvas, @NonNull RecyclerView parent, @NonNull RecyclerView.State state) {
        if (!MeeTune.coverGlow(parent.getContext())) return;
        // MEETUBE(issue #471): the Home effect's frames take the glow's share, for the same smoothness.
        if (com.newtube.mobile.ui.common.HomeEffect.running(parent.getContext())) return;
        if (!canvas.getClipBounds(mClip)) return;
        for (int i = 0; i < parent.getChildCount(); i++) {
            draw(canvas, parent, parent.getChildAt(i));
        }
    }

    private void draw(Canvas canvas, RecyclerView list, View view) {
        if (view.getVisibility() != View.VISIBLE || view.getAlpha() < 0.05f) return;
        if (view instanceof RecyclerView) return; // a shelf inside the list glows its own covers
        if (view.getId() == R.id.meetune_art && view instanceof ImageView) {
            glow(canvas, list, (ImageView) view);
            return;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) draw(canvas, list, group.getChildAt(i));
        }
    }

    private void glow(Canvas canvas, RecyclerView list, ImageView art) {
        Drawable cover = art.getDrawable();
        boolean icon = cover instanceof MeeTuneGlyphCard; // an icon card (New playlist): no art, a soft white glow, a shadow in light
        if (cover == null || (!icon && cover.getIntrinsicWidth() <= 0)) return;
        View frame = art.getParent() instanceof MaterialCardView ? (View) art.getParent() : art;
        if (frame.getVisibility() != View.VISIBLE) return;
        mRect.set(0, 0, frame.getWidth(), frame.getHeight());
        try {
            list.offsetDescendantRectToMyCoords(frame, mRect);
        } catch (IllegalArgumentException detached) {
            return;
        }
        if (mRect.isEmpty() || mRect.right + mPad <= mClip.left || mRect.left - mPad >= mClip.right
                || mRect.bottom + mPad <= mClip.top || mRect.top - mPad >= mClip.bottom) return;
        int accent = icon ? (com.newtube.mobile.ui.common.ThemeMode.isLight(art.getContext())
                ? 0xFF000000 : 0xFFF2F2F2) : accent(cover);
        boolean grey = icon || accent == 0xFFF2F2F2;
        float inset = Math.min(mRect.width(), mRect.height()) * 0.06f; // it peeks out, it doesn't box
        mGlow.set(mRect.left + inset, mRect.top + inset * 1.6f, mRect.right - inset, mRect.bottom);
        float radius = frame instanceof MaterialCardView ? ((MaterialCardView) frame).getRadius() : 8 * mDp;
        int alpha = grey ? 0x5C : 0x8C;
        mPaint.setColor(accent);
        mPaint.setAlpha(Math.round(alpha * frame.getAlpha()));
        Bitmap mask = mask(mGlow.width(), mGlow.height(), radius);
        mGlow.inset(-mPad, -mPad);
        canvas.drawBitmap(mask, null, mGlow, mPaint);
    }

    Bitmap mask(float width, float height, float radius) {
        int w = Math.max(1, Math.round(width / mDp));
        int h = Math.max(1, Math.round(height / mDp));
        int r = Math.max(0, Math.round(radius / mDp));
        long key = ((long) w << 40) | ((long) h << 20) | r;
        if (mLastKey == key && mLastMask != null) return mLastMask;
        Bitmap mask = MASKS.get(key);
        if (mask == null) {
            mask = Bitmap.createBitmap(w + 2 * PAD, h + 2 * PAD, Bitmap.Config.ALPHA_8);
            Paint blur = new Paint(Paint.ANTI_ALIAS_FLAG);
            blur.setMaskFilter(new BlurMaskFilter(BLUR, BlurMaskFilter.Blur.NORMAL));
            new Canvas(mask).drawRoundRect(PAD, PAD, PAD + w, PAD + h, r, r, blur);
            MASKS.put(key, mask);
        }
        mLastKey = key;
        mLastMask = mask;
        return mask;
    }
}
