package com.newtube.mobile.meesave;

import android.app.Application;

import org.json.JSONObject;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.ConscryptMode;

import java.io.File;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicInteger;

import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okio.Buffer;

import static com.newtube.mobile.meesave.CobaltProtocol.*;
import static org.junit.Assert.*;

/** A terminal OkHttp interceptor replaces the network. No DNS or public test service. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=33, manifest=Config.NONE, application=Application.class)
@ConscryptMode(ConscryptMode.Mode.OFF)
public class CobaltProviderTest {
    @Rule public final TemporaryFolder temp = new TemporaryFolder();
    static final HttpUrl ROOT = HttpUrl.get("https://transfer.example/");
    static final HttpUrl MEDIA = HttpUrl.get("https://transfer.example/tunnel?id=test");
    static final String HEALTH = "{\"cobalt\":{\"version\":\"11.7.1\",\"services\":[\"youtube\",\"instagram\"]}}";
    private static final String KEY = "Bearer fixture-only";
    private static final String ETAG = "\"fixture\"";

    interface Origin { Response respond(Request request) throws IOException; }

    static CobaltProvider client(Origin origin) {
        OkHttpClient http = new OkHttpClient.Builder().addInterceptor(chain ->
                origin.respond(chain.request())).build();
        return new CobaltProvider(ROOT,KEY,http);
    }

    static Response.Builder response(Request request, int status, String mediaType, byte[] data) {
        return new Response.Builder().protocol(Protocol.HTTP_1_1).request(request).code(status)
                .message("Fixture").body(ResponseBody.create(data,MediaType.get(mediaType)));
    }

    static Response json(Request request, int code, String text) {
        return response(request,code,"application/json",text.getBytes(java.nio.charset.StandardCharsets.UTF_8)).build();
    }

    static class Progress implements DownloadProvider.Progress {
        long count, size;
        public void check() throws IOException {}
        public void bytes(long bytes, long total) throws IOException { count = bytes; size = total; }
    }

    @Test public void keyIsConfinedToThePostAndTunnelIsAnonymous() throws Exception {
        HttpUrl source = source("https://youtu.be/abcdefghijk");
        JSONObject request = request(source,new JSONObject().put("downloadMode","audio"));
        byte[] payload = new byte[123456];
        AtomicInteger calls = new AtomicInteger();
        CobaltProvider provider = client(r -> {
            assertNull(r.header("Cookie"));
            switch (calls.incrementAndGet()) {
                case 1:
                    assertEquals(ROOT,r.url());
                    assertEquals("GET",r.method());
                    assertNull(r.header("Authorization"));
                    return json(r,200,HEALTH);
                case 2:
                    assertEquals(ROOT,r.url());
                    assertEquals("POST",r.method());
                    assertEquals(KEY,r.header("Authorization"));
                    assertEquals("application/json",r.header("Accept"));
                    assertEquals("application/json",r.body().contentType().toString());
                    Buffer buffer = new Buffer();
                    r.body().writeTo(buffer);
                    assertEquals(request.toString(),buffer.readUtf8());
                    return json(r,200,"{\"status\":\"tunnel\",\"url\":\""+MEDIA+"\"}");
                case 3:
                    assertEquals(MEDIA,r.url());
                    assertNull(r.header("Authorization"));
                    assertEquals("identity",r.header("Accept-Encoding"));
                    return response(r,200,"audio/mpeg",payload).build();
                default: throw new AssertionError("Unexpected request");
            }
        });
        assertTrue(provider.capabilities().services.contains("youtube"));
        Plan result = provider.resolve(request);
        File file = temp.newFile();
        Progress monitor = new Progress();
        provider.fetch(result.media.get(0).url,file,monitor);
        assertEquals(3,calls.get());
        assertArrayEquals(payload,Files.readAllBytes(file.toPath()));
        assertEquals(payload.length,monitor.count);
        assertEquals(payload.length,monitor.size);
    }

    @Test public void authenticationAlertsAreSanitizedAndResolvedFrom400Body() {
        CobaltProvider denied = client(req -> json(req,400,
                "{\"status\":\"error\",\"error\":{\"code\":\"error.api.auth.key.not_found\"}}"));
        Problem error = assertThrows(Problem.class,()->denied.resolve(new JSONObject()));
        assertTrue(error.getMessage().contains("Access denied"));
        assertFalse(error.getMessage().contains(KEY));
    }

    @Test public void refuseNonMediaRedirectAndUnexpectedPartialResponse() throws Exception {
        File dest = temp.newFile();
        for (int http : new int[]{206,302,404,429,500,200}) {
            AtomicInteger calls = new AtomicInteger();
            CobaltProvider provider = client(req -> {
                calls.incrementAndGet();
                return response(req,http,http==200 ? "text/html" : "audio/wav",new byte[14])
                        .header("Location","https://untrusted.example/").build();
            });
            assertThrows(IOException.class,()->provider.fetch(MEDIA,dest,new Progress()));
            assertEquals(0,dest.length());
            assertEquals(1,calls.get());
        }
    }

    @Test public void validatesRangesAndRestartsOnChangedUrlOrUnsupportedRange() throws Exception {
        for (int mode : new int[]{0,1,2,3}) {
            File file = temp.newFile();
            byte[] payload = new byte[123456];
            for (int i=0; i<payload.length; i++) payload[i]=(byte)i;
            CobaltProvider interrupted = client(req -> response(req,200,"video/mp4",payload)
                    .header("ETag",ETAG).header("Accept-Ranges","bytes").build());
            Progress pause = new Progress() {
                @Override public void bytes(long count, long total) throws IOException {
                    if (count >= 8192) throw new InterruptedIOException();
                }
            };
            assertThrows(InterruptedIOException.class,()->interrupted.fetch(MEDIA,file,pause));
            int offset = (int)file.length();
            assertTrue(offset > 0 && offset < payload.length);
            CobaltProvider provider = client(req -> {
                if (mode == 1) {
                    assertNull(req.header("Range"));
                    assertNull(req.header("If-Range"));
                } else {
                    assertEquals("bytes="+offset+"-",req.header("Range"));
                    assertEquals(ETAG,req.header("If-Range"));
                }
                if (mode == 1 || mode == 2) return response(req,200,"video/mp4",payload).build();
                return response(req,206,"video/mp4",Arrays.copyOfRange(payload,offset,payload.length))
                        .header("Content-Range","bytes "+offset+"-"+(payload.length-1)+"/"+payload.length)
                        .header("ETag",mode==0 ? ETAG : "\"changed\"").build();
            });
            HttpUrl url = mode == 1 ? ROOT.resolve("/tunnel?id=renewed") : MEDIA;
            if (mode == 3) {
                assertThrows(Problem.class,()->provider.fetch(url,file,new Progress()));
                assertEquals(offset,file.length());
            } else {
                provider.fetch(url,file,new Progress());
                assertArrayEquals(payload,Files.readAllBytes(file.toPath()));
            }
            assertFalse(new File(file.getPath()+".etag").exists());
        }
    }

    @Test public void rejectsWeakAndInconsistentRangeMetadata() {
        assertFalse(CobaltProvider.canAppend(4,4,"W/\"v\"","W/\"v\"","bytes 4-7/8"));
        assertFalse(CobaltProvider.canAppend(4,4,ETAG,ETAG,"bytes 3-7/8"));
        assertFalse(CobaltProvider.canAppend(4,4,ETAG,ETAG,"bytes 4-7/9"));
        assertFalse(CobaltProvider.canAppend(4,4,ETAG,ETAG,null));
        assertFalse(CobaltProvider.canAppend(4,Long.MAX_VALUE,ETAG,ETAG,"bytes 4-7/8"));
        assertTrue(CobaltProvider.canAppend(4,4,ETAG,ETAG,"bytes 4-7/8"));
    }
}
