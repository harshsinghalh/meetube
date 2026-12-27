package com.newtube.mobile.ui.vision;

import android.content.Context;
import android.util.AtomicFile;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.json.JSONObject;
import java.nio.charset.StandardCharsets;

/** Immutable LUT files and an atomic, versioned settings file shared with the My OTT process. */
final class GradeStore {
    static final ExecutorService io=Executors.newSingleThreadExecutor();
    static final ExecutorService math=Executors.newFixedThreadPool(2);
    static final String ACTIVE="meevision-v1";
    static File home(Context c){return c.getNoBackupFilesDir();}
    private static File lut(Context c,String key)throws IOException{
        if(!key.matches("[a-f0-9]{32}"))throw new IOException("Invalid LUT identifier");
        return new File(home(c),"grade-"+key+".cube");
    }
    static Look read(Context c){
        try(DataInputStream in=new DataInputStream(new FileInputStream(new File(home(c),ACTIVE)))){
            return Look.decode(in.readUTF());
        }catch(IOException|IllegalArgumentException ex){return new Look();}
    }
    static void save(Context c,Look value)throws IOException{
        if(!value.lut.isEmpty()&&!lut(c,value.lut).isFile())throw new IOException("Missing LUT");
        AtomicFile f=new AtomicFile(new File(home(c),ACTIVE));
        FileOutputStream out=f.startWrite();
        try{
            new DataOutputStream(out).writeUTF(value.encode());
            f.finishWrite(out);
        }catch(IOException|RuntimeException e){f.failWrite(out);throw e;}
    }
    static String add(Context c,Cube value,String name)throws IOException{
        File[] old=home(c).listFiles((d,n)->n.matches("grade-[a-f0-9]{32}\\.cube"));
        long used=0;if(old!=null)for(File f:old)used+=f.length();
        if(used>96L*1024*1024||old!=null&&old.length>=32)throw new IOException("Library full. Remove an unused LUT.");
        String key=UUID.randomUUID().toString().replace("-","");
        File target=lut(c,key);
        AtomicFile file=new AtomicFile(target);
        FileOutputStream out=file.startWrite();
        try{
            value.write(out);
            file.finishWrite(out);
            try(DataOutputStream title=new DataOutputStream(new FileOutputStream(target+".title"))){
                title.writeUTF(name.replaceAll("[\\p{Cntrl}\\p{Cf}]","").substring(0,Math.min(64,name.replaceAll("[\\p{Cntrl}\\p{Cf}]","").length())));
            }
            return key;
        }catch(IOException|RuntimeException e){file.failWrite(out);file.delete();throw e;}
    }
    static void remove(Context c,String key)throws IOException{
        if(key.equals(read(c).lut))throw new IOException("Switch to another look before deleting this LUT.");
        File f=lut(c,key);
        if(!f.delete())throw new IOException("Could not remove this look");
        new File(f+".title").delete();
    }
    static Map<String,String> library(Context c){
        Map<String,String> names=new LinkedHashMap<>();
        File[] all=home(c).listFiles((d,n)->n.matches("grade-[a-f0-9]{32}\\.cube"));
        if(all!=null){
            Arrays.sort(all,Comparator.comparingLong(File::lastModified).reversed());
            for(File f:all){
                String id=f.getName().substring(6,38),label="Custom "+id.substring(0,5);
                try(DataInputStream in=new DataInputStream(new FileInputStream(f+".title"))){label=in.readUTF();}
                catch(IOException ignored){}
                names.put(id,label);
            }
        }
        return names;
    }
    static Cube load(Context c,String key)throws IOException{
        if(key.isEmpty())return null;
        try(InputStream in=new FileInputStream(lut(c,key))){return Cube.read(in);}
    }
    static void preset(Look v,OutputStream out)throws Exception{
        if(!v.lut.isEmpty())throw new IOException("Export this look as a .cube to include its LUT.");
        JSONObject j=new JSONObject().put("format","MeeVision SDR").put("version",1).put("parameters",v.encode());
        out.write(j.toString(2).getBytes(StandardCharsets.UTF_8));
    }
    static Look preset(InputStream in)throws Exception{
        byte[] buf=new byte[4096];int count=0;
        while(count<buf.length){int n=in.read(buf,count,buf.length-count);if(n<0)break;count+=n;}
        if(count>=buf.length)throw new IOException("Preset exceeds 4 KiB");
        JSONObject json=new JSONObject(new String(buf,0,count,StandardCharsets.UTF_8));
        if(!"MeeVision SDR".equals(json.getString("format"))||json.getInt("version")!=1)throw new IOException("Unknown preset");
        Look look=Look.decode(json.getString("parameters"));
        if(!look.lut.isEmpty())throw new IOException("Presets cannot refer to private files");
        return look;
    }
}
