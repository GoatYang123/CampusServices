/*
 * Decompiled with CFR 0.152.
 *
 * Could not load the following classes:
 *  jakarta.annotation.PostConstruct
 *  org.springframework.beans.factory.annotation.Value
 *  org.springframework.stereotype.Component
 */
package campus.melody.service;

import campus.melody.service.NameNormalizer;
import jakarta.annotation.PostConstruct;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.OpenOption;
import java.nio.file.Path;
import java.nio.file.attribute.FileAttribute;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class HashService {
    private final Path dataDirectory;
    private final String configuredSecret;
    private byte[] secret;

    public HashService(@Value(value="${campus.data-dir}") Path dataDirectory, @Value(value="${campus.hash-secret:}") String configuredSecret) {
        this.dataDirectory = dataDirectory;
        this.configuredSecret = configuredSecret.strip();
    }

    @PostConstruct
    void initialize() throws IOException {
        if (!this.configuredSecret.isEmpty()) {
            if (this.configuredSecret.length() < 32) {
                throw new IllegalStateException("CAMPUS_HASH_SECRET \u81f3\u5c11\u9700\u8981 32 \u4e2a\u5b57\u7b26");
            }
            this.secret = this.configuredSecret.getBytes(StandardCharsets.UTF_8);
            return;
        }
        Files.createDirectories(this.dataDirectory, new FileAttribute[0]);
        Path secretFile = this.dataDirectory.resolve("hash-secret.key");
        if (Files.exists(secretFile, new LinkOption[0])) {
            String stored = Files.readString(secretFile, StandardCharsets.UTF_8).strip();
            this.secret = Base64.getDecoder().decode(stored);
        } else {
            this.secret = new byte[32];
            new SecureRandom().nextBytes(this.secret);
            Files.writeString(secretFile, (CharSequence)Base64.getEncoder().encodeToString(this.secret), StandardCharsets.UTF_8, new OpenOption[0]);
            try {
                Files.setPosixFilePermissions(secretFile, PosixFilePermissions.fromString("rw-------"));
            }
            catch (UnsupportedOperationException unsupportedOperationException) {
                // empty catch block
            }
        }
        if (this.secret.length < 32) {
            throw new IllegalStateException("\u54c8\u5e0c\u5bc6\u94a5\u957f\u5ea6\u4e0d\u8db3\uff0c\u8bf7\u68c0\u67e5 data/hash-secret.key");
        }
    }

    public String studentHash(String rawName) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(this.secret, "HmacSHA256"));
            byte[] digest = mac.doFinal(NameNormalizer.normalize(rawName).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        }
        catch (GeneralSecurityException ex) {
            throw new IllegalStateException("\u5f53\u524d JDK \u4e0d\u652f\u6301 HMAC-SHA-256", ex);
        }
    }
}
