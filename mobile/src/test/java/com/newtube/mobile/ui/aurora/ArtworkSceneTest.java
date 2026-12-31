package com.newtube.mobile.ui.aurora;

import org.junit.Test;
import java.util.Arrays;
import java.util.Random;
import static org.junit.Assert.*;
import static com.newtube.mobile.ui.aurora.ArtworkScene.*;

/** Pure JVM invariants. Accelerated arithmetic here does not measure device frame rate. */
public final class ArtworkSceneTest {
    @Test public void requiresEvidenceAcrossTheFrameAndProtectsSubjects() {
        int[] grid = new int[COLS * ROWS];
        Arrays.fill(grid, 0xff052452);
        ArtworkScene ocean = new ArtworkScene(grid);
        assertEquals(Effect.OCEAN, ocean.scene);
        assertTrue(ocean.reflective(.25f, .55f));
        assertFalse(ocean.reflective(.5f, .55f));
        assertFalse(ocean.reflective(0, .5f));
        grid[6 + 13 * COLS] = 0xffeedfaa;
        assertFalse(new ArtworkScene(grid).reflective(.25f, .55f));
        Arrays.fill(grid, 0xffad4e22);
        assertEquals(Effect.AUTUMN, new ArtworkScene(grid).scene);
        Arrays.fill(grid, grid.length / 2, grid.length, 0xff222222);
        assertEquals(Effect.AMBIENT, new ArtworkScene(grid).scene);
        Arrays.fill(grid, 0x00774422);
        assertEquals(Effect.AMBIENT, new ArtworkScene(grid).scene);
        assertEquals(0xff000000, new ArtworkScene(grid).sky);
        assertEquals(0xff808080, mix(0xff000000, 0xffffffff, .5f));
    }

    @Test public void depthPlanesCloseAtTheLoopSeam() {
        Random random = new Random(120);
        for (int i = 0; i < 48; i++) {
            Leaf p = new Leaf(random, i);
            p.sample(0);
            float x = p.x, y = p.y, alpha = p.alpha, angle = p.angle, width = p.width;
            p.sample(TAU);
            assertEquals(x, p.x, .00001f);
            assertEquals(y, p.y, .00001f);
            assertEquals(alpha, p.alpha, .00001f);
            assertEquals(angle, p.angle, .001f);
            assertEquals(width, p.width, .00001f);
            for (int n = 0; n <= 1920; n++) {
                float lastY = p.y, lastAlpha = p.alpha;
                p.sample(n / 1920f * TAU);
                assertTrue(p.alpha >= 0 && p.alpha <= 1 && p.width > 0);
                if (p.y < lastY - .6f) assertTrue(p.alpha + lastAlpha < .03f);
            }
        }
    }

    @Test public void resourcePolicyHonoursUserAndSystemConstraints() {
        assertEquals(Tier.ULTRA, tier(true, false, 0, 0, false, 2));
        assertEquals(Tier.BALANCED, tier(true, false, 0, 0, false, 0));
        assertEquals(Tier.EFFICIENT, tier(true, false, 0, 0, false, 1));
        assertEquals(Tier.EFFICIENT, tier(true, false, 0, 0, true, 2));
        assertEquals(Tier.EFFICIENT, tier(true, false, 0, 1, false, 2));
        assertEquals(Tier.EFFICIENT, tier(true, true, 0, 0, false, 2));
        assertEquals(Tier.STATIC, tier(true, false, 3, 0, false, 2));
        assertEquals(Tier.STATIC, tier(true, false, 1, 2, false, 2));
        assertEquals(Tier.STATIC, tier(false, false, 0, 0, false, 2));
        assertEquals(33_333_333L, intervalNanos(Tier.EFFICIENT, 120));
        assertEquals(16_666_666L, intervalNanos(Tier.BALANCED, 120));
        assertEquals(8_333_333L, intervalNanos(Tier.ULTRA, 120));
        assertEquals(16_666_666L, intervalNanos(Tier.ULTRA, Float.NaN));
    }

    @Test public void clockSkipsRedrawsFreezesWhileHiddenAndStaysBounded() {
        Clock clock = new Clock();
        long gap = intervalNanos(Tier.EFFICIENT, 120);
        int drawn = 0;
        for (long i = 1; i <= 120L * 60 * 60 * 8; i++) {
            if (clock.advance(i * 8_333_333L, gap)) drawn++;
            assertTrue(clock.phase() >= 0 && clock.phase() <= TAU);
        }
        assertEquals(30 * 60 * 60 * 8, drawn);
        float phase = clock.phase();
        clock.suspend();
        assertTrue(clock.advance(120_000_000_000_000L, gap));
        assertEquals(phase, clock.phase(), 0f);
        clock.reset();
        assertEquals(0f, clock.phase(), 0f);
    }
}
