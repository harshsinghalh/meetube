package com.newtube.mobile.ott;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.os.Binder;
import android.os.Bundle;
import android.os.Process;
import com.euthopiar.StudioCatalog;

/** Private, write-only bridge. The main process owns the My OTT store. No cross-process preference files. */
public final class OttStyleProvider extends ContentProvider {
    @Override public boolean onCreate() { return true; }
    @Override public Bundle call(String method, String arg, Bundle data) {
        if (Binder.getCallingUid() != Process.myUid()) throw new SecurityException("Private settings");
        Bundle reply = new Bundle();
        if ("save".equals(method) && data != null && getContext() != null) {
            Bundle checked = StudioCatalog.filter(data);
            if (checked.size() != data.size() || checked.isEmpty()) return reply;
            SharedPreferences.Editor edit = new OttStore(getContext()).settings.edit();
            for (String key : checked.keySet()) {
                Object value = checked.get(key);
                if (value instanceof Boolean) edit.putBoolean(key,(Boolean)value);
                if (value instanceof Integer) edit.putInt(key,(Integer)value);
            }
            // Calls come from the studio I/O dispatcher. Acknowledge only after disk persistence.
            reply.putBoolean("saved",edit.commit());
        }
        return reply;
    }

    @Override public Cursor query(Uri u,String[] p,String q,String[] a,String s) { return null; }
    @Override public String getType(Uri u) { return null; }
    @Override public Uri insert(Uri u,ContentValues v) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri u,String q,String[] a) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri u,ContentValues v,String q,String[] a) { throw new UnsupportedOperationException(); }
}
