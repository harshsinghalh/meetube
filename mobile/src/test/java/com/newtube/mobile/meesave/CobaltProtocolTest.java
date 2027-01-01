package com.newtube.mobile.meesave;

import android.app.Application;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.ConscryptMode;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import okhttp3.HttpUrl;

import static com.newtube.mobile.meesave.CobaltProtocol.*;
import static org.junit.Assert.*;

/** No network access. Host names are inputs to the parser only. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=33, manifest=Config.NONE, application=Application.class)
@ConscryptMode(ConscryptMode.Mode.OFF)
public class CobaltProtocolTest {
    private final HttpUrl root = HttpUrl.get("https://transfer.example/");
    private final String media = "https://transfer.example/tunnel?id=1";

    @Test public void configuredInstanceMustHaveUnambiguousApprovedOrigin() throws Exception {
        for (String value : new String[]{"http://transfer.example", "file:///tmp","https://a@transfer.example/",
                "https://transfer.example/@evil","https://cobalt.tools", "https://api.cobalt.tools/",
                "https://cobalt.tools./","https://transfer.example?auth=no","https://transfer.example#x",
                "https://transfer.example:","https://transfer.example\\@victim.example",
                "https://127.0.0.1","https://[::1]","https://localhost","https://internal.local",
                "https://transfer.example/\r\nAuthorization:value"})
            assertThrows(value,Problem.class,()->endpoint(value));
        assertEquals(root,endpoint("HTTPS://TRANSFER.EXAMPLE"));
        assertEquals(9443,endpoint("https://transfer.example:9443").port());
    }

    @Test public void mixedPublicAndPrivateDnsAnswersFailClosed() throws Exception {
        InetAddress global = InetAddress.getByName("93.184.216.34");
        assertTrue(publicAddress(global));
        assertTrue(publicAddress(InetAddress.getByName("2606:4700:4700::1111")));
        for (String value : new String[]{"127.0.0.1","0.0.0.0","169.254.169.254","198.18.1.3","224.0.0.1",
                "10.1.2.3","192.168.0.3","172.31.255.255","100.93.0.1","192.0.2.3","fc00::ab",
                "fe80::ab","::1","::ffff:127.0.0.1","64:ff9b::a00:1","2001:db8::1","2002:a00:1::"})
            assertThrows(value,UnknownHostException.class,()->CobaltProvider.publicOnly(
                    Arrays.asList(global,InetAddress.getByName(value))));
    }

    @Test public void publicSourceSanitizesTrackingAndPrivateCapabilities() throws Exception {
        assertEquals("https://music.youtube.com/watch?v=abcdefghijk",
                source("https://music.youtube.com/watch?v=abcdefghijk&si=tracker#x").toString());
        assertEquals("youtube",MeeSave.platform("https://youtu.be/abcdefghijk"));
        assertEquals("twitch clips",MeeSave.platform("https://clips.twitch.tv/owned"));
        for (String value : new String[]{"http://youtube.com/x","https://youtube.com.example/x",
                "https://evil.tiktok.com/x","https://youtu.be:8443/x","https://youtube.com/",
                "https://soundcloud.com/author/track/s-private","https://vimeo.com/123/private",
                "https://x.com/i/bookmarks","https://youtu.be/x?%74oken=private",
                "https://youtube.com/watch?v=x&v=y","https://youtu.be/x%2Fprivate"})
            assertNull(value,MeeSave.platform(value));
    }

    @Test public void strictRequestAndCredentialPolicy() throws Exception {
        HttpUrl source = source("https://youtu.be/abcdefghijk");
        JSONObject body = request(source,new JSONObject().put("audioBitrate","256")
                .put("localProcessing","preferred").put("disableMetadata",true)
                .put("subtitleLang","en").put("downloadMode","audio"));
        assertTrue(body.getBoolean("alwaysProxy"));
        assertEquals("preferred",body.getString("localProcessing"));
        assertEquals("256",body.getString("audioBitrate"));
        assertEquals(source.toString(),body.getString("url"));
        assertThrows(Problem.class,()->request(source,new JSONObject().put("alwaysProxy",false)));
        assertThrows(Problem.class,()->request(source,new JSONObject().put("downloadMode","unknown")));
        assertThrows(Problem.class,()->request(source,new JSONObject().put("audioBitrate",320)));
        assertThrows(Problem.class,()->request(source,new JSONObject().put("url","https://other.example/")));
        assertThrows(Problem.class,()->request(source("https://youtu.be/"+"a".repeat(1024)),new JSONObject()));
        assertEquals("Api-Key 00000000-0000-0000-0000-0000000000ab",
                InstanceKey.authorization("00000000-0000-0000-0000-0000000000AB"));
        String uuid = "00000000-0000-0000-0000-0000000000ab";
        assertEquals("Api-Key "+uuid, InstanceKey.authorization("Api-Key "+uuid));
        assertEquals("Api-Key "+uuid, InstanceKey.authorization("api-key "+uuid));
        assertThrows(Problem.class,()->InstanceKey.authorization("Api-Key Bearer 12345678"));
        assertThrows(Problem.class,()->InstanceKey.authorization("Api-Key "+uuid+"\r\nExtra:value"));
        assertThrows(Problem.class,()->InstanceKey.authorization("Bearer 12345678\nExtra:value"));
    }

    @Test public void sameOriginTunnelsOnlyEvenForRedirectOrEmbeddedAudio() throws Exception {
        for (String value : new String[]{"https://transfer.example:8443/tunnel?a=b",
                "https://other.example/tunnel?a=b","https://transfer.example/tunnel",
                "https://transfer.example/api?a=b","http://transfer.example/tunnel?a=b"}) {
            JSONObject redirect = new JSONObject().put("status","redirect").put("url",value);
            assertThrows(Problem.class,()->response(root,redirect));
        }
        JSONObject picker = new JSONObject().put("status","picker").put("picker",new JSONArray()
                .put(new JSONObject().put("type","photo").put("url",media))
                .put(new JSONObject().put("type","video").put("url",media))).put("audio",media);
        assertEquals(Arrays.asList("photo","video","audio"),response(root,picker).labels());
        picker.put("audio","https://untrusted.example/a");
        assertThrows(Problem.class,()->response(root,picker));
    }

    @Test public void processingPreservesMetadataAndSubtitleRequirements() throws Exception {
        JSONObject output = new JSONObject().put("type","video/mp4").put("filename","test.mp4");
        JSONObject merge = new JSONObject().put("status","local-processing").put("type","merge")
                .put("output",output).put("tunnel",new JSONArray().put(media).put(media));
        assertEquals("merge",response(root,merge).processing);
        output.put("subtitles",true);
        assertEquals("server",response(root,merge).processing);
        output.put("subtitles",false).put("metadata",new JSONObject().put("title","test"));
        assertEquals("server",response(root,merge).processing);
    }

    @Test public void boundedJsonAndSanitizedErrors() throws Exception {
        for (String raw : new String[]{"{'bad':true}","[".repeat(13) + "]".repeat(13),"a".repeat(262145)})
            assertThrows(IOException.class,()->CobaltProvider.readJson(
                    new ByteArrayInputStream(raw.getBytes(StandardCharsets.UTF_8))));
        assertTrue(error(400,new JSONObject().put("code","error.api.auth.key.not_found"))
                .getMessage().contains("Access denied"));
        assertTrue(error(429,null).getMessage().contains("Rate limited"));
        assertFalse(MeeSave.message(new IOException(media)).contains(media));
        assertFalse(error(400,new JSONObject().put("code",media)).getMessage().contains(media));
    }
}
