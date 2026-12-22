package com.newtube.mobile.cinema;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.os.Build;

import java.util.Arrays;

/** Fail closed even when a previously downloaded file was restored or the feed was misconfigured. */
public final class CinemaUpdate {
    private CinemaUpdate() {}

    public static final String PACKAGE = "io.github.harshsinghalh.meetube";

    @SuppressWarnings("deprecation")
    public static boolean trusted(Context c, String path, int expected) {
        if (path == null || !PACKAGE.equals(c.getPackageName())) return false;
        try {
            PackageManager pm = c.getPackageManager();
            int flags = Build.VERSION.SDK_INT >= 28 ? PackageManager.GET_SIGNING_CERTIFICATES : PackageManager.GET_SIGNATURES;
            PackageInfo installed = pm.getPackageInfo(PACKAGE, flags);
            PackageInfo candidate = pm.getPackageArchiveInfo(path, flags);
            if (candidate == null || !PACKAGE.equals(candidate.packageName)) return false;
            long version = Build.VERSION.SDK_INT >= 28 ? candidate.getLongVersionCode() : candidate.versionCode;
            long current = Build.VERSION.SDK_INT >= 28 ? installed.getLongVersionCode() : installed.versionCode;
            return accepts(candidate.packageName, current, expected, version, signatures(installed), signatures(candidate));
        } catch (PackageManager.NameNotFoundException | RuntimeException invalid) {
            return false;
        }
    }

    static boolean accepts(String name, long current, int expected, long version, Signature[] ours, Signature[] theirs) {
        return PACKAGE.equals(name) && expected > current && version == expected
                && ours != null && ours.length == 1 && ours[0] != null && Arrays.equals(ours, theirs);
    }

    @SuppressWarnings("deprecation")
    private static Signature[] signatures(PackageInfo info) {
        if (Build.VERSION.SDK_INT < 28) return info.signatures;
        return info.signingInfo == null ? null : info.signingInfo.getApkContentsSigners();
    }
}
