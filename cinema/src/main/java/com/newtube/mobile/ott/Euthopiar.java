package com.newtube.mobile.ott;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.net.Uri;
import android.os.Build;
import androidx.core.content.FileProvider;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URL;
import java.security.MessageDigest;
import java.util.Locale;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONArray;
import org.json.JSONObject;

/** Independent package, launcher and stable update channel. Never loads code into MeeTube. */
final class Euthopiar {
    static final String ID = "com.euthopiar";
    static final String PROJECT = "TheARCreactorGUY/Euthopiar";
    static final String SITE = "https://github.com/" + PROJECT + "/releases";
    // Verified against the public release v1.9.9 with Android SDK apksigner.
    static final String SIGNER = "c6f1c6d87dad2f044c286d4c4e54a62268964838507ce4e20cf46eb75df1d376";
    static final int FLAGS = Build.VERSION.SDK_INT >= 28 ?
            PackageManager.GET_SIGNING_CERTIFICATES : PackageManager.GET_SIGNATURES;

    static PackageInfo installed(PackageManager pm) {
        try { return pm.getPackageInfo(ID, FLAGS); }
        catch (PackageManager.NameNotFoundException absent) { return null; }
    }

    static boolean trusted(PackageInfo info) {
        return matches(info,ID,SIGNER);
    }

    static boolean matches(PackageInfo info, String id, String signer) {
        if (info == null || !id.equals(info.packageName)) return false;
        Signature[] certs = Build.VERSION.SDK_INT >= 28 && info.signingInfo != null ?
                info.signingInfo.getApkContentsSigners() : info.signatures;
        if (certs == null || certs.length != 1 || certs[0] == null) return false;
        try {
            byte[] bytes = MessageDigest.getInstance("SHA-256").digest(certs[0].toByteArray());
            StringBuilder hex = new StringBuilder(64);
            for (byte b : bytes) hex.append(String.format(Locale.ROOT,"%02x",b & 255));
            return signer.contentEquals(hex);
        } catch (java.security.NoSuchAlgorithmException e) { return false; }
    }

    static Intent launcher(PackageManager pm) {
        if (!trusted(installed(pm))) return null;
        Intent launch = pm.getLaunchIntentForPackage(ID);
        if (launch == null || launch.getComponent() == null
                || !ID.equals(launch.getComponent().getPackageName())) return null;
        return launch;
    }

    static final class Release {
        final String version, url;
        final long bytes;
        Release(String version, String url, long bytes) {
            this.version = version;
            this.url = url;
            this.bytes = bytes;
        }
    }

    private static final int MAX = 160 * 1024 * 1024;

    static Release parse(JSONObject json) throws Exception {
        String tag = json.getString("tag_name");
        if (json.optBoolean("draft") || json.optBoolean("prerelease")
                || !tag.matches("v[0-9]{1,5}(\\.[0-9]{1,5}){1,3}")) throw new IOException();
        String expected = SITE + "/download/" + tag + "/Euthopiar-" + tag + ".apk";
        JSONArray assets = json.getJSONArray("assets");
        for (int i = 0; i < assets.length(); i++) {
            JSONObject asset = assets.getJSONObject(i);
            long size = asset.optLong("size",0);
            if (size > 0 && size <= MAX && expected.equals(asset.optString("browser_download_url")))
                return new Release(tag.substring(1), expected, size);
        }
        throw new IOException("No compatible release");
    }

    static Release latest() throws Exception {
        ByteArrayOutputStream json = new ByteArrayOutputStream();
        fetch("https://api.github.com/repos/" + PROJECT + "/releases/latest", json, 1024*1024);
        return parse(new JSONObject(json.toString("UTF-8")));
    }

    static void fetch(String url, OutputStream out, long limit) throws IOException {
        HttpsURLConnection connection = (HttpsURLConnection)new URL(url).openConnection();
        connection.setConnectTimeout(12000);
        connection.setReadTimeout(25000);
        connection.setRequestProperty("User-Agent","MeeTube-MyOTT");
        connection.setRequestProperty("Accept-Encoding","identity");
        try {
            if (connection.getResponseCode() != 200) throw new IOException();
            try (InputStream in = connection.getInputStream()) {
                byte[] buffer = new byte[65536];
                for (int n; (n=in.read(buffer)) != -1;) {
                    if (Thread.currentThread().isInterrupted() || (limit -= n) < 0) throw new IOException();
                    out.write(buffer,0,n);
                }
            }
        } finally { connection.disconnect(); }
    }

    static long code(PackageInfo info) {
        return Build.VERSION.SDK_INT >= 28 ? info.getLongVersionCode() : info.versionCode;
    }

    static boolean canInstall(PackageInfo current, PackageInfo candidate, String version) {
        return trusted(candidate) && version.equals(candidate.versionName)
                && candidate.applicationInfo != null && candidate.applicationInfo.minSdkVersion <= Build.VERSION.SDK_INT
                && (current == null || (trusted(current) && code(candidate) > code(current)));
    }

    static File download(android.content.Context c, Release release) throws Exception {
        File dir = new File(c.getCacheDir(),"myott");
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException();
        File file = File.createTempFile("euthopiar-", ".apk", dir);
        boolean verified = false;
        try {
            try (FileOutputStream out = new FileOutputStream(file)) {
                fetch(release.url, out, release.bytes);
            }
            if (file.length() != release.bytes) throw new IOException();
            PackageManager pm = c.getPackageManager();
            PackageInfo candidate = pm.getPackageArchiveInfo(file.getAbsolutePath(), FLAGS);
            if (!canInstall(installed(pm), candidate, release.version)) throw new SecurityException();
            verified = true;
            return file;
        } finally { if (!verified) file.delete(); }
    }

    static void install(Activity host, File apk) {
        Uri uri = FileProvider.getUriForFile(host,host.getPackageName()+".update_provider",apk);
        Intent view = new Intent(Intent.ACTION_VIEW).setDataAndType(uri,"application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        String installer = com.newtube.mobile.update.AppUpdates.systemInstaller(host.getPackageManager(),view);
        if (installer == null) throw new SecurityException();
        host.startActivity(view.setPackage(installer));
    }
}
