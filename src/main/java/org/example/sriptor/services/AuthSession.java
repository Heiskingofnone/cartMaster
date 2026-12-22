package org.example.sriptor.services;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.Properties;
import java.util.prefs.Preferences;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

public final class AuthSession {
    private static final AuthSession INSTANCE = new AuthSession();
    private static final String PREF_NODE = "org/example/sriptor/auth";
    private static final String PREF_KEY = "session-key-v1";
    private static final String PREF_LAST_EMAIL = "last-signed-in-email";

    private String accessToken;
    private String refreshToken;
    private Instant expiresAt;
    private UserInfo currentUser;

    private AuthSession() {
        load();
    }

    public static AuthSession getInstance() {
        return INSTANCE;
    }

    public synchronized boolean isAuthenticated() {
        return accessToken != null && !accessToken.isBlank() && !isTokenExpired();
    }

    public synchronized boolean isTokenExpired() {
        return expiresAt == null || Instant.now().isAfter(expiresAt);
    }

    public synchronized String getAuthorizationHeader() {
        return accessToken == null || accessToken.isBlank() ? null : "Bearer " + accessToken;
    }

    public synchronized String getAccessToken() { return accessToken; }
    public synchronized String getRefreshToken() { return refreshToken; }
    public synchronized Instant getExpiresAt() { return expiresAt; }
    public synchronized UserInfo getCurrentUser() { return currentUser; }

    public synchronized void saveSession(String accessToken, String refreshToken, Instant expiresAt, UserInfo user) {
        this.accessToken = accessToken;
        this.refreshToken = refreshToken;
        this.expiresAt = expiresAt;
        this.currentUser = user;
        if (user != null && user.email() != null && !user.email().isBlank()) {
            Preferences.userRoot().node(PREF_NODE).put(PREF_LAST_EMAIL, user.email().trim());
        }
        persist();
    }

    public synchronized void setLastSignedInEmail(String email) {
        if (email == null) return;
        Preferences.userRoot().node(PREF_NODE).put(PREF_LAST_EMAIL, email.trim());
    }

    public synchronized String getLastSignedInEmail() {
        return Preferences.userRoot().node(PREF_NODE).get(PREF_LAST_EMAIL, "");
    }

    public synchronized void clearSession() {
        accessToken = null;
        refreshToken = null;
        expiresAt = null;
        currentUser = null;
        try {
            Files.deleteIfExists(sessionFile());
        } catch (IOException ignored) {
        }
    }

    public synchronized void reload() {
        load();
    }

    private void persist() {
        try {
            Properties props = new Properties();
            put(props, "accessToken", accessToken);
            put(props, "refreshToken", refreshToken);
            put(props, "expiresAt", expiresAt == null ? null : expiresAt.toString());
            if (currentUser != null) {
                put(props, "user.id", currentUser.id());
                put(props, "user.fullName", currentUser.fullName());
                put(props, "user.email", currentUser.email());
            }
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            props.store(out, null);
            byte[] encrypted = encrypt(out.toByteArray());
            Path file = sessionFile();
            Files.createDirectories(file.getParent());
            Path temp = file.resolveSibling(file.getFileName() + ".tmp");
            Files.write(temp, encrypted);
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException | GeneralSecurityException ignored) {
            // Persistence failure must not change the in-memory session or active sale state.
        }
    }

    private void load() {
        try {
            Path file = sessionFile();
            if (!Files.exists(file)) return;
            byte[] decrypted = decrypt(Files.readAllBytes(file));
            Properties props = new Properties();
            props.load(new java.io.ByteArrayInputStream(decrypted));
            accessToken = props.getProperty("accessToken");
            refreshToken = props.getProperty("refreshToken");
            String expires = props.getProperty("expiresAt");
            expiresAt = expires == null ? null : Instant.parse(expires);
            String id = props.getProperty("user.id");
            String fullName = props.getProperty("user.fullName");
            String email = props.getProperty("user.email");
            currentUser = id == null && fullName == null && email == null
                    ? null : new UserInfo(id, fullName, email);
        } catch (IOException | GeneralSecurityException | RuntimeException ignored) {
            clearSession();
        }
    }

    private Path sessionFile() {
        return Path.of(System.getProperty("user.home"), ".cartmaster", "auth-session.dat");
    }

    private SecretKey key() throws GeneralSecurityException {
        Preferences prefs = Preferences.userRoot().node(PREF_NODE);
        String encoded = prefs.get(PREF_KEY, null);
        byte[] keyBytes;
        if (encoded == null) {
            KeyGenerator generator = KeyGenerator.getInstance("AES");
            generator.init(256);
            keyBytes = generator.generateKey().getEncoded();
            prefs.put(PREF_KEY, Base64.getEncoder().encodeToString(keyBytes));
        } else {
            keyBytes = Base64.getDecoder().decode(encoded);
        }
        return new SecretKeySpec(keyBytes, "AES");
    }

    private byte[] encrypt(byte[] plain) throws GeneralSecurityException {
        byte[] iv = new byte[12];
        new SecureRandom().nextBytes(iv);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, key(), new GCMParameterSpec(128, iv));
        byte[] encrypted = cipher.doFinal(plain);
        ByteBuffer buffer = ByteBuffer.allocate(Integer.BYTES + iv.length + encrypted.length);
        buffer.putInt(iv.length).put(iv).put(encrypted);
        return buffer.array();
    }

    private byte[] decrypt(byte[] stored) throws GeneralSecurityException {
        ByteBuffer buffer = ByteBuffer.wrap(stored);
        int ivLength = buffer.getInt();
        if (ivLength < 12 || ivLength > 32 || buffer.remaining() < ivLength) {
            throw new GeneralSecurityException("Invalid encrypted session");
        }
        byte[] iv = new byte[ivLength];
        buffer.get(iv);
        byte[] encrypted = new byte[buffer.remaining()];
        buffer.get(encrypted);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(128, iv));
        return cipher.doFinal(encrypted);
    }

    private static void put(Properties props, String name, String value) {
        if (value != null) props.setProperty(name, value);
    }

    public record UserInfo(String id, String fullName, String email) {
        public String displayName() {
            return fullName == null || fullName.isBlank() ? email : fullName;
        }
    }
}

