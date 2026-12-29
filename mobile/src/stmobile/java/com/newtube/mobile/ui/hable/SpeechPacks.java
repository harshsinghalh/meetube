package com.newtube.mobile.ui.hable;

import java.io.*;
import java.net.URL;
import java.security.*;
import java.util.Arrays;
import java.util.zip.GZIPInputStream;
import javax.net.ssl.HttpsURLConnection;

/** Private offline models. Each language has two verified slots and an atomic selector.
 * The caller holds the interprocess model lock during load and mutation. */
final class SpeechPacks {
    static final String REVISION="8bdecc4d2bdd3eb53f3c7961372f8b102ea86dd0";
    private static final String BASE="https://raw.githubusercontent.com/dkaraush/tinyasr/"+REVISION+"/models/";
    static final int EN=1, HI=2, BOTH=3;
    static final Asset ENGLISH=new Asset("en-ru-uk.tzf",33400935,38257705,
            "5215d4e6c90b9c119f1267862d83833ba5b6ea9c28c5df4ebefe4265e26f2f53",
            "78ab8bfdf294829dcc804ec9403283bb9ce4e69483ea59812c49ea5934b7ee69");
    static final Asset HINDI=new Asset("hi-mr-ur.tzf",31845599,42916681,
            "5f537351717b1770462a9d5b5c073e02a8f861b7610afcf517f7b7127cff3840",
            "8b936c34c4aa1857425c016e5e304db87419129d3509835fd539ade5ddd4a133");
    static final Asset VAD=new Asset("silero_vad.onnx",1936861,2204103,
            "4f4fd094f7d05a852d037c5c190c91fd2c0b87047f4f788da63ad7322e7fbc13",
            "f6f4407b41e05e277e7f5cfd9b9ae957b1dfe763c6076a934734c0b448e09b31");

    interface Progress { void bytes(int delta) throws IOException; }
    static final class Asset {
        final String name,zippedHash,hash;
        final int compressed,size;
        Asset(String name,int compressed,int size,String zippedHash,String hash) {
            this.name=name;this.compressed=compressed;this.size=size;this.zippedHash=zippedHash;this.hash=hash;
        }
        void fetch(File dir,Progress progress) throws IOException {
            File part=new File(dir,name+".gz.part");
            if(part.length()>compressed && !part.delete())throw new IOException("Bad partial file");
            // Resume only the exact pinned asset. A server ignoring Range restarts from zero.
            if(part.length()<compressed) {
                HttpsURLConnection con=(HttpsURLConnection)new URL(BASE+name+".gz").openConnection();
                try {
                    con.setInstanceFollowRedirects(false);
                    con.setUseCaches(false);
                    con.setConnectTimeout(12000);
                    con.setReadTimeout(12000);
                    con.setRequestProperty("Accept-Encoding","identity");
                    long pos=part.length();
                    if(pos>0)con.setRequestProperty("Range","bytes="+pos+"-");
                    int status=con.getResponseCode();
                    if(status==200)pos=0;
                    else if(status!=206 || !("bytes "+pos+"-"+(compressed-1)+"/"+compressed)
                            .equals(con.getHeaderField("Content-Range")))throw new IOException("Download unavailable");
                    if(con.getContentLengthLong()>=0 && con.getContentLengthLong()!=compressed-pos)
                        throw new IOException("Unexpected model length");
                    progress.bytes((int)pos);
                    try(InputStream in=con.getInputStream();FileOutputStream out=new FileOutputStream(part,pos>0)){
                        byte[] buf=new byte[32768];
                        for(int n;(n=in.read(buf))!=-1;){
                            if(pos+n>compressed)throw new IOException("Oversize download");
                            progress.bytes(n);
                            out.write(buf,0,n);pos+=n;
                        }
                        if(pos!=compressed)throw new IOException("Incomplete download");
                    }
                } finally { con.disconnect(); }
            } else progress.bytes(compressed);
            try(InputStream input=new FileInputStream(part)){
                extract(input,new File(dir,name),delta->progress.bytes(0));
            } finally {part.delete();}
        }
        void extract(InputStream input,File dst,Progress progress) throws IOException {
            MessageDigest packed=sha(), expanded=sha();
            boolean ok=false;
            // Bound both byte streams, including any padding after the last gzip member.
            class Meter extends FilterInputStream {
                int count;
                Meter(InputStream in){super(in);}
                void record(int n) throws IOException {
                    if(n<=0)return;
                    count+=n;
                    if(count>compressed)throw new IOException("Oversize download");
                    progress.bytes(n);
                }
                @Override public int read()throws IOException{
                    int b=super.read();if(b>=0)record(1);return b;
                }
                @Override public int read(byte[] b,int off,int len)throws IOException{
                    int n=super.read(b,off,len);record(n);return n;
                }
            }
            Meter meter=new Meter(new DigestInputStream(input,packed));
            try {
                try (GZIPInputStream gzip=new GZIPInputStream(meter,32768);
                     FileOutputStream out=new FileOutputStream(dst)) {
                    byte[] buf=new byte[32768];int total=0;
                    for(int n;(n=gzip.read(buf))!=-1;) {
                        if(n>size-total) throw new IOException("Oversize model");
                        expanded.update(buf,0,n);out.write(buf,0,n);total+=n;
                    }
                    if(total!=size || meter.read()!=-1 || meter.count!=compressed ||
                            !hash.equals(hex(expanded.digest())) || !zippedHash.equals(hex(packed.digest())))
                        throw new IOException("Model integrity check failed");
                    out.getFD().sync();
                }
                ok=true;
            } finally { if(!ok)dst.delete(); }
        }
        boolean present(File dir){File f=new File(dir,name);return f.isFile() && f.length()==size;}
        void verify(File dir) throws IOException {
            MessageDigest sum=sha();
            if(!present(dir)) throw new IOException("Pack incomplete");
            try(InputStream in=new DigestInputStream(new FileInputStream(new File(dir,name)),sum)){
                byte[] b=new byte[65536];while(in.read(b)!=-1) { /* streamed */ }
            }
            if(!hex(sum.digest()).equals(hash))throw new IOException("Pack damaged");
        }
    }

    private static MessageDigest sha(){
        try{return MessageDigest.getInstance("SHA-256");}
        catch(NoSuchAlgorithmException impossible){throw new AssertionError(impossible);}
    }
    private static String hex(byte[] b) {
        StringBuilder s=new StringBuilder();
        for(byte v:b)s.append(Integer.toHexString(256+(v&255)).substring(1));
        return s.toString();
    }
    static String digest(byte[] data){return hex(sha().digest(data));}
    static Asset asset(int lang){
        if(lang==EN)return ENGLISH;
        if(lang==HI)return HINDI;
        throw new IllegalArgumentException("Unknown language");
    }
    static String code(int lang){return asset(lang)==ENGLISH?"en":"hi";}
    private static File selector(File root,int lang){return new File(root,code(lang)+".current");}
    static int current(File root,int lang){
        try(FileInputStream in=new FileInputStream(selector(root,lang))){
            int n=in.read();return n==0 || n==1?n:-1;
        }catch(IOException absent){return -1;}
    }
    static File slot(File root,int lang,int n){return new File(root,code(lang)+"-"+n);}
    static boolean complete(File dir,int lang){return asset(lang).present(dir) && VAD.present(dir);}
    static boolean ready(File root,int lang) {
        if(lang==BOTH)return ready(root,EN)&&ready(root,HI);
        int n=current(root,lang);
        return n>=0 && complete(slot(root,lang,n),lang);
    }
    static boolean leftovers(File root,int lang){
        for(int n=0;n<2;n++){
            String[] files=slot(root,lang,n).list();
            if(files!=null && files.length!=0)return true;
        }
        return false;
    }
    static boolean previous(File root,int lang){
        int n=current(root,lang);
        return n>=0 && complete(slot(root,lang,1-n),lang);
    }
    static void select(File root,int lang,int n) throws IOException {
        File tmp=new File(root,code(lang)+".new");
        try(FileOutputStream out=new FileOutputStream(tmp)){
            out.write(n);out.getFD().sync();
        }
        if(!tmp.renameTo(selector(root,lang)))throw new IOException("Cannot update model");
    }
    static void erase(File dir,int lang) throws IOException {
        for(Asset a:new Asset[]{asset(lang),VAD}){
            File part=new File(dir,a.name+".gz.part");
            if(part.exists() && !part.delete())throw new IOException("Cannot remove partial");
            File f=new File(dir,a.name);
            if(f.exists()&&!f.delete())throw new IOException("Cannot remove pack");
        }
    }
    /** Validate the revision before passing a file to native code. */
    static long load(File dir,int lang) throws IOException {
        asset(lang).verify(dir);VAD.verify(dir);
        if(!TinyAsrNative.available() || TinyAsrNative.version()!=10)throw new IOException("Unsupported speech engine");
        long model=TinyAsrNative.load(new File(dir,asset(lang).name).getPath(),new File(dir,VAD.name).getPath(),2);
        if(model==0)throw new IOException("Could not read model");
        try{
            if(!Arrays.asList(TinyAsrNative.languages(model)).contains(code(lang)))throw new IOException("Language missing");
            return model;
        }catch(IOException|RuntimeException|LinkageError e){TinyAsrNative.freeModel(model);throw e;}
    }
    static void smokeTest(File dir,int lang) throws IOException {
        long model=load(dir,lang);
        try {
            long s=TinyAsrNative.session(model,code(lang),1,true);
            if(s==0)throw new IOException("No decoder");
            try {
                if(TinyAsrNative.push(s,new short[16000],16000)==null || TinyAsrNative.finish(s)==null)
                    throw new IOException("Speech test failed");
            } finally {TinyAsrNative.freeSession(s);}
        } finally {TinyAsrNative.freeModel(model);}
    }
}
