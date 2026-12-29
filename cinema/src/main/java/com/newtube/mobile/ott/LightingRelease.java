package com.newtube.mobile.ott;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Build;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipFile;
import org.json.JSONArray;
import org.json.JSONObject;

/** A Lighting release replaces the signed host as a unit. Never execute or install upstream assets. */
final class LightingRelease {
    static final String PACKAGE = "io.github.harshsinghalh.meetube.lighting";
    static final String PROJECT = "harshsinghalh/meetube";
    static final String UPSTREAM = "3.9.5";
    private static final String SIGNER = "32fdbc9099baba6726b2e3d133d611d3539445df5e9d6eb71f86b6384d425055";
    private static final Pattern TAG = Pattern.compile("lighting-(?:preview-)?(1[.]0[.]([1-9][0-9]{0,3}))-([1-9][0-9]{0,3})");
    private static final long MAX_BYTES = 256L*1024*1024;
    final String version, url, tag;
    final long code;
    final boolean preview;
    private final String root;
    private final int revision;

    private LightingRelease(Matcher match, boolean preview) {
        tag = match.group(0);
        version = match.group(1);
        code = 10000 + Long.parseLong(match.group(2));
        revision = Integer.parseInt(match.group(3));
        this.preview = preview;
        root = "https://raw.githubusercontent.com/" + PROJECT + "/refs/tags/lighting-apk-"
                + version + "-" + revision + "/";
        url = root + "MeeTube-Lighting-" + version + ".apk";
    }

    String downloadUrl(String abi) {
        if ("arm64-v8a".equals(abi)) return url;
        if ("armeabi-v7a".equals(abi) && code < 10012) return url;
        if ("armeabi-v7a".equals(abi) || ("x86_64".equals(abi) && code >= 10011))
            return url.substring(0,url.length()-4) + "-" + abi + ".apk";
        throw new SecurityException("Unsupported CPU");
    }

    static LightingRelease newer(JSONArray releases, long current) throws Exception {
        return newer(releases,current,true);
    }

    static LightingRelease newer(JSONArray releases, long current, boolean previews) throws Exception {
        LightingRelease best = null;
        for (int i=0; i<releases.length(); i++) {
            JSONObject entry = releases.optJSONObject(i);
            if (entry == null || !Boolean.FALSE.equals(entry.opt("draft"))) continue;
            String tag = entry.optString("tag_name");
            Matcher match = TAG.matcher(tag);
            if (!match.matches()) continue;
            boolean preview = tag.startsWith("lighting-preview-") || !Boolean.FALSE.equals(entry.opt("prerelease"));
            if (preview && !previews) continue;
            LightingRelease item = new LightingRelease(match,preview);
            if (item.code <= current || (item.code >= 10012 && Build.VERSION.SDK_INT < 29)) continue;
            if (best==null || item.code>best.code || (item.code==best.code && item.revision>best.revision))
                best = item;
        }
        return best;
    }

    static LightingRelease check(Context context) throws Exception {
        PackageInfo installed = context.getPackageManager().getPackageInfo(PACKAGE,Euthopiar.FLAGS);
        if (!PACKAGE.equals(context.getPackageName()) || !Euthopiar.matches(installed,PACKAGE,SIGNER))
            throw new SecurityException();
        ByteArrayOutputStream data = new ByteArrayOutputStream();
        Euthopiar.fetch("https://api.github.com/repos/"+PROJECT+"/releases?per_page=30", data, 2097152);
        boolean previews = context.getSharedPreferences("lighting_updates",Context.MODE_PRIVATE)
                .getBoolean("previews",true);
        return newer(new JSONArray(data.toString("UTF-8")), Euthopiar.code(installed),previews);
    }

    boolean accepts(PackageInfo installed, PackageInfo candidate) {
        return Euthopiar.matches(installed,PACKAGE,SIGNER) && Euthopiar.matches(candidate,PACKAGE,SIGNER)
                && Euthopiar.code(candidate) == code && code > Euthopiar.code(installed)
                && (version+" Lighting").equals(candidate.versionName) && candidate.applicationInfo != null
                && candidate.applicationInfo.minSdkVersion <= Build.VERSION.SDK_INT;
    }

    interface Fetch { void read(String url, OutputStream output, long limit) throws IOException; }

    static String checksum(String manifest, String filename) {
        String found=null;
        for (String line: manifest.split("\\r?\\n")) {
            if (!line.endsWith("  "+filename)) continue;
            if (found!=null || line.length()!=66+filename.length() || !line.substring(0,64).matches("[0-9a-f]{64}"))
                throw new SecurityException("Invalid checksum entry");
            found=line.substring(0,64);
        }
        if (found==null) throw new SecurityException("Missing checksum");
        return found;
    }

    private static void verifyDigest(File file,String expected) throws Exception {
        MessageDigest digest=MessageDigest.getInstance("SHA-256");
        try (FileInputStream in=new FileInputStream(file)) {
            byte[] buf=new byte[65536];
            for(int n; (n=in.read(buf))!=-1;) {
                if(Thread.currentThread().isInterrupted()) throw new IOException("Cancelled");
                digest.update(buf,0,n);
            }
        }
        StringBuilder actual=new StringBuilder(64);
        for (byte b:digest.digest()) actual.append(String.format(Locale.ROOT,"%02x",b&255));
        if (!expected.contentEquals(actual)) throw new SecurityException("Download checksum mismatch");
    }

    void transfer(String abi,File file,Fetch fetch) throws Exception {
        String raw=downloadUrl(abi);
        String name=raw.substring(raw.lastIndexOf('/')+1);
        String asset="https://github.com/"+PROJECT+"/releases/download/"+tag+"/"+name;
        String expected=null;
        if (code>=10023) {
            ByteArrayOutputStream sums=new ByteArrayOutputStream();
            fetch.read(root+"SHA256SUMS",sums,8192);
            expected=checksum(sums.toString("UTF-8"),name);
        }
        try {
            try (FileOutputStream out=new FileOutputStream(file)) {
                fetch.read(raw,out,MAX_BYTES);
            }
        } catch(IOException unavailable) {
            if (Thread.currentThread().isInterrupted()) throw unavailable;
            try (FileOutputStream out=new FileOutputStream(file)) {
                fetch.read(asset,out,MAX_BYTES);
            } catch(IOException noAsset) {
                if (Thread.currentThread().isInterrupted() || code<10012) throw noAsset;
                try (FileOutputStream out=new FileOutputStream(file)) {
                    for(int i=1;i<=3;i++) {
                        if(Thread.currentThread().isInterrupted()) throw new IOException("Cancelled");
                        fetch.read(raw+".part"+i,out,Math.min(100L*1024*1024,MAX_BYTES-file.length()));
                    }
                }
            }
        }
        if (file.length()==0 || file.length()>MAX_BYTES) throw new SecurityException("Invalid package size");
        if (expected!=null) verifyDigest(file,expected);
    }

    static boolean containsHost(File apk,String abi) throws IOException {
        try (ZipFile zip = new ZipFile(apk)) {
            return zip.getEntry("lib/"+abi+"/libquickjs.so")!=null
                && zip.getEntry("lib/"+abi+"/libhabble_asr.so")!=null
                && zip.getEntry("assets/skydive/peer.mjs")!=null;
        }
    }

    File download(Context context) throws Exception {
        File dir = new File(context.getCacheDir(),"myott");
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException();
        File file = File.createTempFile("lighting-", ".apk", dir);
        boolean verified = false;
        try {
            String abi=Build.SUPPORTED_ABIS[0];
            transfer(abi,file,Euthopiar::fetch);
            PackageManager pm = context.getPackageManager();
            PackageInfo apk = pm.getPackageArchiveInfo(file.getAbsolutePath(),Euthopiar.FLAGS);
            if (!accepts(pm.getPackageInfo(PACKAGE,Euthopiar.FLAGS),apk)
                    || (code>=10023 && !containsHost(file,abi))) throw new SecurityException();
            verified = true;
            return file;
        } finally {
            if (!verified) file.delete();
        }
    }
}
