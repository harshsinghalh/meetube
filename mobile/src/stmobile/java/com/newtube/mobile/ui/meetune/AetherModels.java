package com.newtube.mobile.ui.meetune;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.widget.Toast;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.net.ssl.HttpsURLConnection;

/** Optional model delivery for the small phone mirror. The complete release ships both assets. */
final class AetherModels {
    private static final String BASE="https://raw.githubusercontent.com/GHOSTxASR/AETHER/"
            +"5294b7e55a9c2df32bde2f5a671a8cff11730401/player/src/main/assets/";
    static final String[] FILES={"beat_this_final0_q8.onnx","vocals_umxhq_int8.onnx"};
    static final int[] SIZES={23138816,9054206};
    static final String[] DIGESTS={"7801f9c1adfd5ff193f37ececa3320bf1fda1ddee2bf7de341cea4c25ffd0acd",
            "a2be987b55a29bc149d3a6ae99b08175d81f85ee292a8ea21f96c3a473bc94cb"};
    private static final AtomicBoolean running=new AtomicBoolean();

    static boolean available(Context c) {
        for (int i=0;i<FILES.length;i++) {
            if (new File(c.getFilesDir(),FILES[i]).length()==SIZES[i]) continue;
            try (InputStream asset=c.getAssets().open(FILES[i])) {
                if (asset.available()!=SIZES[i]) return false;
            } catch (IOException missing) { return false; }
        }
        return true;
    }
    static void offer(Activity a) {
        new AlertDialog.Builder(a).setTitle("AETHER Automix")
                .setMessage("Download the original beat and vocal models from GitHub (31 MB) for offline analysis? "
                        +"AETHER can also mix using its built-in signal processing.")
                .setPositiveButton("Download",(dialog,i)->download(a))
                .setNegativeButton("Open without models",(dialog,i)->AetherMode.open(a))
                .setNeutralButton("Cancel",null).show();
    }
    private static void download(Activity a) {
        if (!running.compareAndSet(false,true)) {
            Toast.makeText(a,"Downloading Automix models…",Toast.LENGTH_SHORT).show();
            return;
        }
        Toast.makeText(a,"Downloading and checking Automix models…",Toast.LENGTH_LONG).show();
        new Thread(()->{
            try {
                for (int i=0;i<FILES.length;i++) fetch(a.getApplicationContext(),i);
                a.runOnUiThread(()->{
                    if (!a.isDestroyed() && !a.isFinishing() && a.hasWindowFocus()) AetherMode.open(a);
                });
            } catch (Exception e) {
                a.runOnUiThread(()->Toast.makeText(a.getApplicationContext(),
                        "Could not verify Automix models. Retry from MeeTune settings.",Toast.LENGTH_LONG).show());
            } finally { running.set(false); }
        },"AETHER models").start();
    }
    private static void fetch(Context c,int i) throws Exception {
        File dest=new File(c.getFilesDir(),FILES[i]);
        if (dest.length()==SIZES[i]) return;
        HttpsURLConnection conn=(HttpsURLConnection)new URL(BASE+FILES[i]).openConnection();
        conn.setConnectTimeout(12000);
        conn.setReadTimeout(30000);
        File temp=File.createTempFile("automix",".partial",c.getFilesDir());
        try {
            if (conn.getResponseCode()!=200) throw new IOException();
            try (InputStream in=conn.getInputStream()) {
                copyVerified(in,temp,SIZES[i],DIGESTS[i]);
            }
            android.system.Os.rename(temp.getPath(),dest.getPath());
        } finally {
            conn.disconnect();
            if (temp.exists()) temp.delete();
        }
    }
    static void copyVerified(InputStream in, File temp,int size,String expected) throws Exception {
        MessageDigest check=MessageDigest.getInstance("SHA-256");
        try (FileOutputStream out=new FileOutputStream(temp)) {
            byte[] bytes=new byte[65536];
            for(int n;(n=in.read(bytes))!=-1;) {
                if ((size-=n)<0) throw new IOException("Oversized model");
                out.write(bytes,0,n);
                check.update(bytes,0,n);
            }
        }
        StringBuilder hex=new StringBuilder();
        for (byte b:check.digest()) hex.append(String.format(Locale.ROOT,"%02x",b&255));
        if (size!=0 || !expected.contentEquals(hex)) throw new IOException("Invalid model");
    }
}
