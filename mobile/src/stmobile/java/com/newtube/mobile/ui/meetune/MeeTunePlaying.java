package com.newtube.mobile.ui.meetune;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.PlaybackPresenter;

/**
 * A cover's foreground: while its song is the one MeeTune plays, a light veil and a small round glass
 * with three thin bars moving to its sound (eased to rest while paused). It asks the player
 * itself, so a list never has to be rebound when the song changes; for any other song it draws
 * nothing and looks again in a second.
 */
final class MeeTunePlaying extends Drawable {
    private static final float REST = 0.35f;

    private final Context mContext;
    private final String mVideoId;
    private final Paint mVeil = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mGlass = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mEdge = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mBar = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF mRect = new RectF();
    private final float[] mLevel = {REST, REST, REST};
    private final MeeTuneBars mBars = new MeeTuneBars(3);
    private long mLast;
    private long mDue;
    private boolean mCurrent;
    private final Runnable mTick = this::poll;

    private MeeTunePlaying(Context context, String videoId) {
        mContext = context.getApplicationContext();
        mVideoId = videoId;
        mVeil.setColor(0x33000000);
        mGlass.setColor(0x26FFFFFF);
        mEdge.setStyle(Paint.Style.STROKE);
        mEdge.setColor(0x4DFFFFFF);
        mBar.setColor(0xF2FFFFFF);
    }

    /** The playing mark for a song's cover; null (no foreground) for an album, artist or playlist. */
    @Nullable
    static Drawable on(Context context, @Nullable String videoId) {
        return videoId == null ? null : new MeeTunePlaying(context, videoId);
    }

    private boolean current(PlaybackPresenter player) {
        Video video = player.getVideo();
        // The last song remains in the presenter after the player closes.
        return video != null && mVideoId.equals(video.videoId)
                && player.getView() != null && MeeTune.isMusic(video);
    }

    private void poll() {
        mDue = 0;
        Callback callback = getCallback();
        if (!isVisible() || callback == null) return;
        if (callback instanceof android.view.View && !((android.view.View) callback).isShown()) return;
        // A dormant cover needs only a model check. Invalidating every song's
        // view every second also made the glass background recapture the list.
        if (mCurrent || current(PlaybackPresenter.instance(mContext))) invalidateSelf();
        else wakeAt(SystemClock.uptimeMillis(), 1000);
    }

    private void wakeAt(long now, int delay) {
        if (mDue > now && mDue <= now + delay) return;
        if (mDue != 0) unscheduleSelf(mTick);
        mDue = now + delay;
        scheduleSelf(mTick, mDue);
    }

    @Override public boolean setVisible(boolean visible, boolean restart) {
        boolean changed = super.setVisible(visible, restart);
        if (!visible && mDue != 0) {
            unscheduleSelf(mTick);
            mDue = 0;
        }
        return changed;
    }

    @Override
    public void draw(@NonNull Canvas canvas) {
        PlaybackPresenter player = PlaybackPresenter.instance(mContext);
        mCurrent = current(player);
        long now = SystemClock.uptimeMillis();
        if (!mCurrent) {
            wakeAt(now, 1000);
            return;
        }
        boolean playing = player.isPlaying();
        boolean settling = false;
        if (playing) mBars.update(); // eased already; only a pause is eased here
        float ease = playing ? 1f : Math.min(1f, (now - mLast) / 120f);
        mLast = now;
        for (int i = 0; i < 3; i++) {
            float target = playing ? 0.25f + 0.75f * mBars.level[i] : REST;
            mLevel[i] += (target - mLevel[i]) * ease;
            settling |= Math.abs(target - mLevel[i]) > 0.005f;
        }
        wakeAt(now, playing || settling ? 16 : 300);

        Rect b = getBounds();
        canvas.drawRect(b, mVeil);
        float side = Math.min(b.width(), b.height());
        float cx = b.exactCenterX(), cy = b.exactCenterY();
        float radius = side * 0.17f;
        mEdge.setStrokeWidth(Math.max(1f, side * 0.006f));
        canvas.drawCircle(cx, cy, radius, mGlass);
        canvas.drawCircle(cx, cy, radius, mEdge);

        float bar = side * 0.035f, gap = bar * 1.1f, tall = radius * 1.05f;
        for (int i = 0; i < 3; i++) {
            float x = cx + (i - 1) * (bar + gap);
            float h = Math.max(bar, tall * mLevel[i]);
            mRect.set(x - bar / 2, cy - h / 2, x + bar / 2, cy + h / 2);
            canvas.drawRoundRect(mRect, bar / 2, bar / 2, mBar);
        }
    }

    @Override public void setAlpha(int alpha) { }
    @Override public void setColorFilter(@Nullable ColorFilter filter) { }
    @Override public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
