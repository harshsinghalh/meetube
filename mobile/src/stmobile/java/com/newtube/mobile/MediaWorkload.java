package com.newtube.mobile;

import java.util.concurrent.atomic.AtomicInteger;

/** App-process transfer load. Android owns service lifecycle. Never delay the player or a user command. */
public final class MediaWorkload {
    private static final AtomicInteger transfers = new AtomicInteger();
    private MediaWorkload() {}

    public static void transferStarted() { transfers.incrementAndGet(); }
    public static void transferStopped() { transfers.updateAndGet(n -> n > 0 ? n - 1 : 0); }
    public static boolean busy() { return transfers.get() != 0; }
}
