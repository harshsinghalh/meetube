package com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

import io.reactivex.rxjava3.core.Observable;
import io.reactivex.rxjava3.core.Scheduler;

/** A selected song needs exactly one source decision. A cancelled shared flight may
 * complete without emitting. A disposed subscriber (a different song was picked)
 * must stay silent. Route actual failures to the existing download/offline policy. */
final class SongResolution {
    private SongResolution() {}

    /** Only our own exhausted selection budget triggers the immediate error UI.
     * Provider failures and user cancellations still use their original paths. */
    static final class Exhausted extends IOException {
        Exhausted(String message) { super(message); }
    }

    static <T> Observable<T> first(Observable<T> request, Scheduler clock) {
        return request.take(1)
                .switchIfEmpty(Observable.error(() -> new Exhausted("Song request ended without a format")))
                .timeout(30, TimeUnit.SECONDS, clock,
                        Observable.error(() -> new Exhausted("Song lookup deadline reached")));
    }
}
