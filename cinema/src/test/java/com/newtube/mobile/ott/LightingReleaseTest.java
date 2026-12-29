package com.newtube.mobile.ott;

import android.app.Application;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.ConscryptMode;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,application=Application.class)
@ConscryptMode(ConscryptMode.Mode.OFF)
public class LightingReleaseTest {
    static final String NAME="MeeTube-Lighting-1.0.23.apk";
    static final String SUM="ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad";
    private static JSONObject entry(String tag,boolean preview) throws Exception {
        return new JSONObject().put("draft",false).put("prerelease",preview).put("tag_name",tag)
                .put("url","https://example.invalid/not-an-update");
    }

    private static LightingRelease build() throws Exception {
        return LightingRelease.newer(new JSONArray().put(entry("lighting-1.0.23-1",true)),10022);
    }

    @Test public void independentChannelsIgnoreForeignDraftReplayedAndUnorderedTags() throws Exception {
        JSONArray feed=new JSONArray().put(entry("lighting-1.0.24-7",true))
                .put(entry("lighting-1.0.24-4",true)).put(entry("lighting-1.0.23-1",false))
                .put(entry("lighting-preview-1.0.25-1",false)).put(entry("lighting-1.0.26-1",true).put("draft",true))
                .put("junk").put(new JSONObject()).put(entry("lighting-1.0.23-1\n",false));
        for(int i=0;i<10000;i++) {
            String tag=new String[]{"v3.9.5","lighting-apk-1.0.99-1","lighting-1.0.99-0","lighting-1.0.023-1",
                    "lighting-1.0.99-1/asset","lighting-preview-1.0.30-1?other","cinema-v4.1"}[i%7];
            feed.put(entry(tag,false));
        }
        assertEquals("lighting-preview-1.0.25-1",LightingRelease.newer(feed,10022,true).tag);
        assertEquals("lighting-1.0.23-1",LightingRelease.newer(feed,10022,false).tag);
        assertNull(LightingRelease.newer(feed,10023,false));
        assertNull(LightingRelease.newer(feed,10025,true));
        feed.remove(3);
        assertEquals("lighting-1.0.24-7",LightingRelease.newer(feed,10022,true).tag);
    }

    @Test public void eachArchitectureHasExactlyOneArtifact() throws Exception {
        LightingRelease r=build();
        assertEquals(10023,r.code);
        assertTrue(r.preview);
        assertEquals("https://raw.githubusercontent.com/harshsinghalh/meetube/refs/tags/lighting-apk-1.0.23-1/"+NAME,r.downloadUrl("arm64-v8a"));
        for(String abi:new String[]{"armeabi-v7a","x86_64"})
            assertTrue(r.downloadUrl(abi).endsWith("1.0.23-"+abi+".apk"));
        assertThrows(SecurityException.class,()->r.downloadUrl("x86"));
        assertThrows(SecurityException.class,()->r.downloadUrl("../"));
    }

    @Test public void partialWritesAreTruncatedBeforeEachFallbackAndCorruptionBlocksInstall() throws Exception {
        LightingRelease r=build();
        File file=File.createTempFile("lighting-",".apk");
        try {
            String sums=SUM+"  "+NAME+"\n";
            for(int iteration=0;iteration<100;iteration++) {
                int route=iteration%3;
                r.transfer("arm64-v8a",file,(url,out,max)->{
                    assertTrue(url.startsWith("https://raw.githubusercontent.com/"+LightingRelease.PROJECT+"/")
                        || url.startsWith("https://github.com/"+LightingRelease.PROJECT+"/"));
                    if(url.endsWith("SHA256SUMS")) {out.write(sums.getBytes());return;}
                    if(url.endsWith(".apk")) {
                        if(route==0 || (route==1 && url.contains("/releases/download/"))) {
                            out.write("abc".getBytes());return;
                        }
                        out.write("incomplete".getBytes());
                        throw new IOException();
                    }
                    assertTrue(url.matches(".*[.]part[123]"));
                    out.write('a'+Integer.parseInt(url.substring(url.length()-1))-1);
                });
                assertArrayEquals("abc".getBytes(),Files.readAllBytes(file.toPath()));
            }
            assertThrows(SecurityException.class,()->r.transfer("arm64-v8a",file,(url,out,max)->
                    out.write((url.endsWith("SHA256SUMS") ? sums : "modified").getBytes())));
            for(String bad:new String[]{"",sums+sums,sums.replace(NAME,"other.apk"),"bad  "+NAME})
                assertThrows(SecurityException.class,()->LightingRelease.checksum(bad,NAME));
        } finally { file.delete(); }
    }

    @Test public void matchingHostRequiresNativeModulesAndProtocol() throws Exception {
        File file=File.createTempFile("lighting-",".apk");
        String[] names={"lib/arm64-v8a/libquickjs.so","lib/arm64-v8a/libhabble_asr.so","assets/skydive/peer.mjs"};
        try {
            for(int length=0;length<=names.length;length++) {
                try(ZipOutputStream zip=new ZipOutputStream(Files.newOutputStream(file.toPath()))) {
                    for(int i=0;i<length;i++) {zip.putNextEntry(new ZipEntry(names[i]));zip.closeEntry();}
                }
                assertEquals(length==3,LightingRelease.containsHost(file,"arm64-v8a"));
                assertFalse(LightingRelease.containsHost(file,"x86_64"));
            }
        } finally {file.delete();}
    }
}
