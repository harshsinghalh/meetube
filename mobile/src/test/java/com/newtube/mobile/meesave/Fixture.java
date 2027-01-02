package com.newtube.mobile.meesave;

import org.json.JSONObject;

import java.io.File;
import java.io.InputStream;
import java.net.Proxy;
import java.net.UnknownHostException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.concurrent.TimeUnit;

import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManagerFactory;
import javax.net.ssl.X509TrustManager;

import okhttp3.Dns;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;

import static com.newtube.mobile.meesave.CobaltProtocol.*;

/**
 * Standalone JVM integration test, run only inside the isolated backend fixture network.
 * Package-private transport injection is confined to this test source set. The Android
 * production client rejects nonpublic DNS addresses and uses the system trust store.
 */
public final class Fixture {
    private static String stage = "setup";
    private static final String TEST_HOST = "edge.test";
    private static final String ORIGIN = "https://edge.test:8443/";
    private static final String OWNED = "https://streamable.com/aurora";

    public static void main(String[] args) {
        try {
            require(args.length == 1 && ORIGIN.equals(args[0]));
            run();
        } catch (Exception | AssertionError error) {
            System.err.println("MeeSave fixture failed at "+stage+" ("+error.getClass().getSimpleName()+")");
            System.exit(1);
        }
    }

    private static OkHttpClient tls() throws Exception {
        X509Certificate leaf;
        try (InputStream stream = Files.newInputStream(new File("/run/secrets/tls_chain").toPath())) {
            leaf = (X509Certificate)CertificateFactory.getInstance("X.509").generateCertificate(stream);
        }
        leaf.checkValidity();
        KeyStore ca = KeyStore.getInstance(KeyStore.getDefaultType());
        ca.load(null);
        ca.setCertificateEntry("fixture",leaf);
        TrustManagerFactory factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        factory.init(ca);
        X509TrustManager manager = (X509TrustManager)factory.getTrustManagers()[0];
        SSLContext ssl = SSLContext.getInstance("TLS");
        ssl.init(null,new X509TrustManager[]{manager},null);
        return new OkHttpClient.Builder()
                .proxy(Proxy.NO_PROXY)
                .sslSocketFactory(ssl.getSocketFactory(),manager)
                .dns(host -> {
                    if (!TEST_HOST.equals(host)) throw new UnknownHostException();
                    return Dns.SYSTEM.lookup(host);
                })
                .connectTimeout(10,TimeUnit.SECONDS)
                .readTimeout(20,TimeUnit.SECONDS)
                .followRedirects(false).followSslRedirects(false)
                .retryOnConnectionFailure(false)
                .addInterceptor(chain -> {
                    if (chain.request().url().encodedPath().equals("/tunnel"))
                        require(chain.request().header("Authorization")==null);
                    return chain.proceed(chain.request());
                }).build();
    }

    private static void run() throws Exception {
        HttpUrl root = endpoint(ORIGIN);
        String keys = new String(Files.readAllBytes(new File("/run/secrets/client_keys").toPath()),StandardCharsets.UTF_8);
        String authorization = InstanceKey.authorization(new JSONObject(keys).keys().next());
        require(authorization.startsWith("Api-Key "));
        OkHttpClient http = tls();
        DownloadProvider provider = new CobaltProvider(root,authorization,http);
        stage = "capabilities";
        Health health = provider.capabilities();
        require(health.services.contains("streamable"));
        System.out.println("MeeSave TLS capabilities passed with Cobalt "+health.version);
        stage = "missing credential";
        try {
            new CobaltProvider(root,"",http).resolve(request(source(OWNED),new JSONObject()));
            throw new AssertionError();
        } catch (Problem denied) { require(denied.getMessage().contains("Access denied")); }
        System.out.println("MeeSave unauthenticated POST correctly denied");
        for (String mode : new String[]{"video","mp3","wav"}) {
            stage = mode+" resolve";
            JSONObject options = new JSONObject();
            if (!"video".equals(mode)) options.put("downloadMode","audio").put("audioFormat",mode);
            Plan plan = provider.resolve(request(source(OWNED),options));
            require(!plan.picker && plan.processing == null && plan.media.size()==1);
            stage = mode+" tunnel";
            File staged = File.createTempFile("owned-",".part");
            try {
                provider.fetch(plan.media.get(0).url,staged,new DownloadProvider.Progress() {
                    @Override public void check() {}
                    @Override public void bytes(long count, long total) { require(count>0 && count<2_000_000); }
                });
                stage = mode+" verify";
                require(staged.length()>32 && staged.length()<2_000_000);
                byte[] data = Files.readAllBytes(staged.toPath());
                String header = new String(data,0,16,StandardCharsets.ISO_8859_1);
                if ("video".equals(mode)) {
                    require(header.startsWith("ftyp",4));
                    StringBuilder hex = new StringBuilder();
                    for (byte b : MessageDigest.getInstance("SHA-256").digest(data))
                        hex.append(String.format(java.util.Locale.ROOT,"%02x",b&255));
                    require(hex.toString().equals(System.getenv("EXPECTED_SHA256")));
                } else if ("mp3".equals(mode)) {
                    require(header.startsWith("ID3") || (data[0]&255)==255 && (data[1]&224)==224);
                } else {
                    require(header.startsWith("RIFF") && header.startsWith("WAVE",8));
                    if (data[4]==-1 && data[5]==-1 && data[6]==-1 && data[7]==-1)
                        MediaVerifier.finalizePcm(staged);
                    byte[] fixed = Files.readAllBytes(staged.toPath());
                    require(ByteBuffer.wrap(fixed).order(ByteOrder.LITTLE_ENDIAN).getInt(4)==fixed.length-8);
                }
                System.out.println("MeeSave "+mode+" verified, "+data.length+" bytes");
            } finally {
                Files.deleteIfExists(staged.toPath());
                Files.deleteIfExists(new File(staged.getPath()+".etag").toPath());
            }
        }
    }

    private static void require(boolean condition) {
        if (!condition) throw new AssertionError();
    }

    private Fixture() {}
}
