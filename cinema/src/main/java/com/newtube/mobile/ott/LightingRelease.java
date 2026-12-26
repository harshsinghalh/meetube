package com.newtube.mobile.ott;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Build;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONObject;

/** Manual update channel for the complete Lighting host. Never follow asset URLs from release text. */
final class LightingRelease {
    static final String PACKAGE = "io.github.harshsinghalh.meetube.lighting";
    static final String PROJECT = "harshsinghalh/meetube";
    private static final String SIGNER = "32fdbc9099baba6726b2e3d133d611d3539445df5e9d6eb71f86b6384d425055";
    private static final Pattern TAG = Pattern.compile("lighting-(1[.]0[.]([1-9][0-9]{0,3}))-([1-9][0-9]{0,3})");
    final String version, url, tag;
    final long code;

    private LightingRelease(Matcher match) {
        tag = match.group(0);
        version = match.group(1);
        code = 10000 + Long.parseLong(match.group(2));
        url = "https://raw.githubusercontent.com/" + PROJECT + "/refs/tags/lighting-apk-"
                + version + "-" + match.group(3) + "/MeeTube-Lighting-" + version + ".apk";
    }

    // Since 1.0.11 the ARM and Intel builds have identical versions and signatures.
    String downloadUrl(String abi) {
        return code >= 10011 && "x86_64".equals(abi)
                ? url.substring(0,url.length()-4) + "-x86_64.apk" : url;
    }

    static LightingRelease newer(JSONArray releases, long current) throws Exception {
        LightingRelease best = null;
        for (int i=0; i<releases.length(); i++) {
            JSONObject entry = releases.getJSONObject(i);
            Matcher match = TAG.matcher(entry.optString("tag_name"));
            if (entry.optBoolean("draft",true) || !match.matches()) continue;
            LightingRelease candidate = new LightingRelease(match);
            if (candidate.code >= 10012 && Build.VERSION.SDK_INT < 29) continue;
            if (candidate.code > current) {
                best = candidate;
                current = best.code;
            }
        }
        return best;
    }

    static LightingRelease check(Context context) throws Exception {
        PackageInfo installed = context.getPackageManager().getPackageInfo(PACKAGE,Euthopiar.FLAGS);
        if (!PACKAGE.equals(context.getPackageName()) || !Euthopiar.matches(installed,PACKAGE,SIGNER))
            throw new SecurityException();
        ByteArrayOutputStream data = new ByteArrayOutputStream();
        Euthopiar.fetch("https://api.github.com/repos/"+PROJECT+"/releases?per_page=30", data, 2097152);
        return newer(new JSONArray(data.toString("UTF-8")), Euthopiar.code(installed));
    }

    boolean accepts(PackageInfo installed, PackageInfo candidate) {
        return Euthopiar.matches(installed,PACKAGE,SIGNER) && Euthopiar.matches(candidate,PACKAGE,SIGNER)
                && Euthopiar.code(candidate) == code && code > Euthopiar.code(installed)
                && (version+" Lighting").equals(candidate.versionName) && candidate.applicationInfo != null
                && candidate.applicationInfo.minSdkVersion <= Build.VERSION.SDK_INT;
    }

    File download(Context context) throws Exception {
        File dir = new File(context.getCacheDir(),"myott");
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException();
        File file = File.createTempFile("lighting-", ".apk", dir);
        boolean verified = false;
        try {
            String raw = downloadUrl(Build.SUPPORTED_ABIS[0]);
            String asset = "https://github.com/" + PROJECT + "/releases/download/" + tag
                    + raw.substring(raw.lastIndexOf('/'));
            try (FileOutputStream out = new FileOutputStream(file)) {
                Euthopiar.fetch(code < 10012 ? raw : asset, out, 256L*1024*1024);
            } catch (IOException unavailable) {
                if (code < 10012) throw unavailable;
                // Raw Git objects are limited to 100 MiB. Reassemble the exact signed APK
                // into a new, truncated file before inspecting its identity and signer.
                try (FileOutputStream out = new FileOutputStream(file)) {
                    for (int i=1;i<=3;i++) Euthopiar.fetch(raw+".part"+i,out,100L*1024*1024);
                }
            }
            PackageManager pm = context.getPackageManager();
            PackageInfo apk = pm.getPackageArchiveInfo(file.getAbsolutePath(),Euthopiar.FLAGS);
            if (!accepts(pm.getPackageInfo(PACKAGE,Euthopiar.FLAGS),apk)) throw new SecurityException();
            verified = true;
            return file;
        } finally {
            if (!verified) file.delete();
        }
    }
}
