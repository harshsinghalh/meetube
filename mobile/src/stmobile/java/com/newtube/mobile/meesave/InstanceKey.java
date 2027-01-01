package com.newtube.mobile.meesave;

import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.Arrays;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** A credential is bound to both the originating profile and the exact instance.
 * No plaintext fallback if the Android key was removed or the device is locked. */
final class InstanceKey {
    private static final String PREFIX = "meetube.meesave.";
    private final String alias;

    InstanceKey(String scope) { alias = PREFIX+scope; }

    static String authorization(String text) throws CobaltProtocol.Problem {
        if (text.isEmpty()) return "";
        if (text.regionMatches(true, 0, "Api-Key ", 0, 8)) text = text.substring(8);
        else if (text.matches("Bearer [a-zA-Z0-9._~+/=-]{8,248}")) return text;
        if (text.matches("(?i)[0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12}")) return "Api-Key "+text.toLowerCase(java.util.Locale.ROOT);
        throw new CobaltProtocol.Problem("Use the API key issued by your instance or a Bearer token.");
    }

    private static KeyStore vault() throws Exception {
        KeyStore vault = KeyStore.getInstance("AndroidKeyStore");
        vault.load(null);
        return vault;
    }

    private SecretKey key(boolean create) throws Exception {
        SecretKey found = (SecretKey) vault().getKey(alias,null);
        if (found != null || !create) return found;
        KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder(alias,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setKeySize(256)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build());
        return generator.generateKey();
    }

    String seal(String url, String value) throws Exception {
        String header = authorization(value);
        if (header.isEmpty()) return "";
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, key(true));
        cipher.updateAAD(url.getBytes(StandardCharsets.UTF_8));
        byte[] iv = cipher.getIV();
        if (iv.length != 12) throw new IllegalStateException();
        byte[] data = cipher.doFinal(header.getBytes(StandardCharsets.UTF_8));
        byte[] combined = Arrays.copyOf(iv,iv.length+data.length);
        System.arraycopy(data,0,combined,iv.length,data.length);
        return Base64.encodeToString(combined,Base64.NO_WRAP);
    }

    String open(String url, String stored) throws Exception {
        if (stored.isEmpty()) return "";
        byte[] combined = Base64.decode(stored, Base64.NO_WRAP);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE,key(false),new GCMParameterSpec(128,combined,0,12));
        cipher.updateAAD(url.getBytes(StandardCharsets.UTF_8));
        return new String(cipher.doFinal(combined,12,combined.length-12),StandardCharsets.UTF_8);
    }

    void clear() {
        try { vault().deleteEntry(alias); }
        catch (Exception ignored) { /* The encrypted value was deleted separately. */ }
    }
}
