package com.newtube.mobile.meesave;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.Environment;
import android.os.ParcelFileDescriptor;
import android.provider.MediaStore;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.OutputStream;

/** API 29+ scoped publication. No filesystem paths or URIs from the provider.
 * The journal stores the pending URI before copying the verified media payload. */
final class MediaFiles {
    enum Status { MISSING, PENDING, PUBLISHED }
    static final String SUBDIR = "/MeeTube/MeeSave/";
    private final ContentResolver resolver;
    private final String packageName;

    MediaFiles(Context context) {
        resolver=context.getContentResolver();
        packageName=context.getPackageName();
    }

    static boolean valid(Uri uri) {
        return uri != null && uri.toString().matches(
                "content://media/external(?:_primary)?/(?:audio|video|images)/media/[0-9]+");
    }

    static String folder(String mime) {
        if (mime.startsWith("audio/")) return Environment.DIRECTORY_MUSIC+SUBDIR;
        if (mime.startsWith("image/")) return Environment.DIRECTORY_PICTURES+SUBDIR;
        return Environment.DIRECTORY_MOVIES+SUBDIR;
    }

    Uri create(String name, String mime) throws IOException {
        if (android.os.Build.VERSION.SDK_INT < 29) throw new IOException();
        String volume = MediaStore.VOLUME_EXTERNAL_PRIMARY;
        Uri collection = mime.startsWith("audio/") ? MediaStore.Audio.Media.getContentUri(volume)
                : mime.startsWith("image/") ? MediaStore.Images.Media.getContentUri(volume)
                : MediaStore.Video.Media.getContentUri(volume);
        ContentValues values = new ContentValues();
        values.put(MediaStore.MediaColumns.DISPLAY_NAME,name);
        values.put(MediaStore.MediaColumns.MIME_TYPE,mime);
        values.put(MediaStore.MediaColumns.RELATIVE_PATH,folder(mime));
        values.put(MediaStore.MediaColumns.IS_PENDING,1);
        Uri uri=resolver.insert(collection,values);
        if (!valid(uri)) throw new IOException("Unable to allocate media");
        return uri;
    }

    void copy(File source, Uri pending, DownloadProvider.Progress control) throws IOException {
        if (!valid(pending)) throw new IOException();
        ParcelFileDescriptor fd=resolver.openFileDescriptor(pending,"w");
        if (fd==null) throw new IOException();
        try (OutputStream out=new ParcelFileDescriptor.AutoCloseOutputStream(fd);
             FileInputStream in=new FileInputStream(source)) {
            byte[] buffer=new byte[128*1024];
            long written=0;
            for (int n; (n=in.read(buffer))!=-1;) {
                control.check();
                out.write(buffer,0,n);
                written+=n;
            }
            out.flush();
            fd.getFileDescriptor().sync();
            if (written!=source.length() || fd.getStatSize()!=written) throw new IOException("Incomplete storage write");
        }
    }

    void publish(Uri uri) throws IOException {
        if (android.os.Build.VERSION.SDK_INT < 29) throw new IOException();
        if (!valid(uri)) throw new IOException();
        ContentValues values=new ContentValues();
        values.put(MediaStore.MediaColumns.IS_PENDING,0);
        if (resolver.update(uri,values,null,null)!=1) throw new IOException("Could not publish");
    }

    Status status(Uri uri) throws IOException {
        if (android.os.Build.VERSION.SDK_INT < 29) throw new IOException();
        if (!valid(uri)) throw new IOException();
        try (Cursor cursor=resolver.query(uri, new String[]{MediaStore.MediaColumns.IS_PENDING,
                MediaStore.MediaColumns.OWNER_PACKAGE_NAME,MediaStore.MediaColumns.RELATIVE_PATH},
                null,null,null)) {
            if (cursor==null) throw new IOException("Cannot inspect media");
            if (!cursor.moveToFirst()) return Status.MISSING;
            String path=cursor.getString(2);
            if (!packageName.equals(cursor.getString(1)) || path==null || !path.endsWith(SUBDIR))
                throw new CobaltProtocol.Problem("The file was moved. Manage it in Files.");
            return cursor.getInt(0)==1 ? Status.PENDING : Status.PUBLISHED;
        }
    }

    void remove(Uri uri, boolean includePublished) throws IOException {
        Status current=status(uri);
        if (current==Status.MISSING || current==Status.PUBLISHED && !includePublished) return;
        if (resolver.delete(uri,null,null)!=1) throw new IOException("Cannot remove file");
    }
}
