package com.newtube.mobile.ui.vision;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Random;

/** Generate an importable SDR look with the app's own compiler and verify its round trip. */
public class SampleLook {
    public static void main(String[] args) throws Exception {
        Look recipe = new Look();
        recipe.enabled = true;
        recipe.strength = 100;
        recipe.v[0] = 9;    // contrast
        recipe.v[1] = -4;   // saturation
        recipe.v[3] = 5;    // shadows
        recipe.v[7] = -12;  // highlights
        recipe.v[14] = 9;   // vibrance
        recipe.v[22] = -8;  // shadow hue
        recipe.v[23] = 9;   // midtone warmth
        recipe.v[24] = 12;  // highlight warmth
        recipe.v[25] = 8;   // shoulder
        Cube source = recipe.compile(17, null, null);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        source.write(out);
        byte[] encoded = out.toByteArray();
        Cube read = Cube.read(new ByteArrayInputStream(encoded));
        Look imported = new Look();
        imported.enabled = true;
        imported.strength = 100;
        Cube balanced = imported.compile(33, read, null);
        float[] temp = new float[3];
        int prior = -1;
        for (int i = 0; i < 256; ++i) {
            int rgb = balanced.pixel(0xff000000 | (i * 0x010101), temp);
            int light = 54 * (rgb >> 16 & 255) + 183 * (rgb >> 8 & 255) + 19 * (rgb & 255);
            if (light < prior) throw new AssertionError("Neutral ramp reversed at " + i);
            prior = light;
        }
        Random random = new Random(247);
        int max = 0, changed = 0;
        for (int i = 0; i < 100_000; ++i) {
            int pixel = random.nextInt();
            int expected = source.pixel(pixel, temp);
            if (expected != read.pixel(pixel, temp)) throw new AssertionError("Round trip changed RGB");
            int result = balanced.pixel(pixel, temp);
            if (result >>> 24 != pixel >>> 24) throw new AssertionError("Lost alpha");
            if (result != pixel) ++changed;
            for (int bit = 0; bit < 24; bit += 8)
                max = Math.max(max, Math.abs((expected >> bit & 255) - (result >> bit & 255)));
        }
        if (max > 1 || changed == 0) throw new AssertionError("Bad resampling or unchanged image");
        Files.write(Path.of(args[0]), encoded);
        System.out.println("17³ import · 256-level monotone luma ramp · 100,000 ARGB round trips exact");
        System.out.println("33³ resample · maximum channel error " + max + "/255 · changed pixels " + changed);
    }
}
