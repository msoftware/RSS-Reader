package de.example.reader.notify;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * Verschlüsselt Zugangsdaten mit AES-GCM (Abschnitt 9 und FA-E.3.1). Der Schlüssel kommt aus der
 * Umgebungsvariable {@code READER_SECRET} oder aus {@code <data-dir>/secret.key}, die beim ersten Start
 * entsteht (Dateirechte 600, soweit das Dateisystem sie kennt).
 */
@Component
public class SecretCipher {

    private static final Logger log = LoggerFactory.getLogger(SecretCipher.class);
    private static final String PREFIX = "v1:";
    private static final int IV_LENGTH = 12;
    private static final int TAG_BITS = 128;

    private final SecureRandom random = new SecureRandom();
    private final SecretKeySpec key;

    public SecretCipher(@Value("${reader.data-dir}") String dataDir, @Value("${reader.secret:}") String secret) {
        this.key = new SecretKeySpec(secret.isBlank() ? loadOrCreateKey(Path.of(dataDir, "secret.key")) : derive(secret),
                "AES");
    }

    public String encrypt(String plain) {
        try {
            byte[] iv = new byte[IV_LENGTH];
            random.nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
            byte[] encrypted = cipher.doFinal(plain.getBytes(StandardCharsets.UTF_8));
            ByteBuffer buffer = ByteBuffer.allocate(iv.length + encrypted.length).put(iv).put(encrypted);
            return PREFIX + Base64.getEncoder().encodeToString(buffer.array());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Verschlüsseln fehlgeschlagen", e);
        }
    }

    /**
     * Entschlüsselt einen mit {@link #encrypt} erzeugten Wert.
     *
     * @throws IllegalStateException wenn der Wert mit einem anderen Schlüssel verschlüsselt wurde
     */
    public String decrypt(String stored) {
        if (stored == null || !stored.startsWith(PREFIX)) {
            throw new IllegalStateException("Unbekanntes Format");
        }
        try {
            byte[] data = Base64.getDecoder().decode(stored.substring(PREFIX.length()));
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, data, 0, IV_LENGTH));
            byte[] plain = cipher.doFinal(data, IV_LENGTH, data.length - IV_LENGTH);
            return new String(plain, StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            throw new IllegalStateException("Entschlüsseln fehlgeschlagen (anderer Schlüssel?)", e);
        }
    }

    private static byte[] derive(String secret) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(secret.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    private byte[] loadOrCreateKey(Path file) {
        try {
            if (Files.exists(file)) {
                byte[] decoded = Base64.getDecoder().decode(Files.readString(file).strip());
                if (decoded.length != 32) {
                    throw new IllegalStateException("Ungültige Schlüsseldatei: " + file);
                }
                return decoded;
            }
            Files.createDirectories(file.toAbsolutePath().getParent());
            byte[] created = new byte[32];
            random.nextBytes(created);
            Files.writeString(file, Base64.getEncoder().encodeToString(created));
            restrictPermissions(file);
            log.info("Neuer Schlüssel für Zugangsdaten angelegt: {}", file.toAbsolutePath());
            return created;
        } catch (IOException e) {
            throw new UncheckedIOException("Schlüsseldatei nicht lesbar: " + file, e);
        }
    }

    private static void restrictPermissions(Path file) {
        try {
            Files.setPosixFilePermissions(file, PosixFilePermissions.fromString("rw-------"));
        } catch (UnsupportedOperationException | IOException e) {
            // Windows: kein POSIX; die Datei liegt im Datenverzeichnis des Nutzers
            var f = file.toFile();
            boolean ok = f.setReadable(false, false) && f.setReadable(true, true)
                    && f.setWritable(false, false) && f.setWritable(true, true);
            if (!ok) {
                log.debug("Dateirechte für {} nicht einschränkbar", file);
            }
        }
    }
}
