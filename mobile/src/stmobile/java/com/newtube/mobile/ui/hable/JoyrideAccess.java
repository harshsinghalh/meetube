package com.newtube.mobile.ui.hable;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.widget.Toast;
import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.channels.OverlappingFileLockException;

/** Opens the private consent screen only. No voice text or extras cross into a session. */
final class JoyrideAccess {
    static final String ACTIVITY="inc.fun.joyride.MainActivity";
    private JoyrideAccess(){}

    static boolean compatible(int sdk, String[] abis){
        if(sdk<33 || abis==null)return false;
        for(String abi:abis)if("arm64-v8a".equals(abi)||"armeabi-v7a".equals(abi))return true;
        return false;
    }
    static boolean supported(){
        if(!compatible(Build.VERSION.SDK_INT,Build.SUPPORTED_ABIS))return false;
        try{
            // Local-only variants do not package Joyride. Avoid loading it on older Android.
            Class.forName(ACTIVITY,false,JoyrideAccess.class.getClassLoader());
            return true;
        }catch(ClassNotFoundException | LinkageError absent){return false;}
    }

    static boolean open(Activity host){
        return open(host, false);
    }

    static boolean open(Activity host, boolean playerStart){
        if(!supported() || Hable.blocked(host))return false;
        try{
            var origin=new java.lang.ref.WeakReference<>(host);
            var reply=new android.os.ResultReceiver(new android.os.Handler(android.os.Looper.getMainLooper())) {
                @Override protected void onReceiveResult(int code, android.os.Bundle ignored){
                    Activity activity=origin.get();
                    origin.clear();
                    if(code==1 && activity!=null && !Hable.blocked(activity))
                        Hable.returnFromJoyride(activity);
                }
            };
            Intent request = new Intent().setClassName(host, ACTIVITY)
                    .putExtra("lighting.habble.return", reply);
            // Only an explicit physical player shortcut asks Joyride to present
            // consent. Settings, local voice commands and Recents never do.
            if (playerStart) request.setAction("lighting.joyride.PLAYER_START");
            host.startActivity(request);
            return true;
        }catch(android.content.ActivityNotFoundException | SecurityException unavailable){
            Toast.makeText(host,"Joyride is unavailable on this device",Toast.LENGTH_SHORT).show();
            return false;
        }
    }

    // The independent My OTT process must also yield its microphone. Locks are
    // automatically dropped on process death, unlike a persistent active flag.
    static boolean sharing(Context c){
        if(!supported())return false;
        // Do not reopen a file held by the same process (closing that second
        // descriptor can release all POSIX locks for the file).
        if(Boolean.getBoolean("lighting.joyride.active"))return true;
        File file=new File(c.getNoBackupFilesDir(),"joyride-sharing.lock");
        if(!file.exists())return false;
        try(RandomAccessFile stream=new RandomAccessFile(file,"rw");
                var probe=stream.getChannel().tryLock()){
            return probe==null;
        }catch(IOException | OverlappingFileLockException busy){return true;}
    }
}
