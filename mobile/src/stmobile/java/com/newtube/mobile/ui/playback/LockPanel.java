package com.newtube.mobile.ui.playback;

/** Single-pointer taps only. Never let a cancelled gesture or a second pointer toggle the lock UI. */
final class LockPanel {
    static final int TIMEOUT_MS = 3000;
    boolean visible;
    private boolean tracking;
    private float downX, downY;

    void down(float x, float y) {
        tracking = true;
        downX = x;
        downY = y;
    }

    void cancel() { tracking = false; }

    void move(float x, float y, int slop) {
        float dx = x - downX, dy = y - downY;
        if (dx * dx + dy * dy > slop * slop) cancel();
    }

    boolean up() {
        boolean tap = tracking;
        tracking = false;
        return tap;
    }
}
