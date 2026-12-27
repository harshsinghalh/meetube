package com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers;

import java.io.IOException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import io.reactivex.rxjava3.core.Observable;
import io.reactivex.rxjava3.schedulers.TestScheduler;
import io.reactivex.rxjava3.subjects.PublishSubject;
import org.junit.Test;

public class SongResolutionTest {
    private final TestScheduler clock = new TestScheduler();

    @Test public void cancelledFlightForCurrentSongCannotLeaveItAtZero() {
        SongResolution.first(Observable.empty(), clock).test().assertFailure(IOException.class);
    }

    @Test public void timeoutDisposesAndLateResponseCannotOpen() {
        var upstream = PublishSubject.<String>create();
        var observer = SongResolution.first(upstream, clock).test();
        clock.advanceTimeBy(29, TimeUnit.SECONDS);
        observer.assertEmpty();
        clock.advanceTimeBy(1, TimeUnit.SECONDS);
        org.junit.Assert.assertFalse(upstream.hasObservers());
        upstream.onNext("late");
        observer.assertFailure(TimeoutException.class);
    }

    @Test public void rapidSongChangesNeverRetryOldSongs() {
        for (int i = 0; i < 1000; i++) {
            var request = PublishSubject.<String>create();
            var observer = SongResolution.first(request, clock).test();
            observer.dispose();
            request.onComplete();
            clock.advanceTimeBy(60, TimeUnit.SECONDS);
            observer.assertEmpty();
        }
    }

    @Test public void firstAnswerWinsAndProviderErrorsStayIntact() {
        var error = new IOException("offline");
        SongResolution.first(Observable.error(error), clock).test().assertError(error);
        var answer = SongResolution.first(Observable.just("audio","other"), clock).test();
        clock.advanceTimeBy(1, TimeUnit.HOURS);
        answer.assertResult("audio");
    }
}
