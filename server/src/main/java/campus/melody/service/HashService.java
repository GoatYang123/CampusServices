package campus.melody.service;

import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;

/** 使用带服务端密钥的 HMAC-SHA-256，避免通过常见姓名直接反查哈希。 */
@Component
public class HashService {
    private final Path dataDirectory;
    private final String configuredSecret;
    private byte[] secret;

    public HashService(@Value("${campus.data-dir}") Path dataDirectory,
                       @Value("${campus.hash-secret:}") String configuredSecret) {
        this.dataDirectory = dataDirectory;
        this.configuredSecret = configuredSecret.strip();
    }

    @PostConstruct
    void initialize() throws IOException {
        if (!configuredSecret.isEmpty()) {
            if (configuredSecret.length() < 32) {
                throw new IllegalStateException("CAMPUS_HASH_SECRET 至少需要 32 个字符");
            }
            secret = configuredSecret.getBytes(StandardCharsets.UTF_8);
            return;
        }
        Files.createDirectories(dataDirectory);
        Path secretFile = dataDirectory.resolve("hash-secret.key");
        if (Files.exists(secretFile)) {
            String stored = Files.readString(secretFile, StandardCharsets.UTF_8).strip();
            secret = Base64.getDecoder().decode(stored);
        } else {
            secret = new byte[32];
            new SecureRandom().nextBytes(secret);
            Files.writeString(secretFile, Base64.getEncoder().encodeToString(secret), StandardCharsets.UTF_8);
            try {
                Files.setPosixFilePermissions(secretFile, PosixFilePermissions.fromString("rw-------"));
            } catch (UnsupportedOperationException ignored) {
                // Windows 文件系统不使用 POSIX 权限。
            }
        }
        if (secret.length < 32) {
            throw new IllegalStateException("哈希密钥长度不足，请检查 data/hash-secret.key");
        }
    }

    public String studentHash(String rawName) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret, "HmacSHA256"));
            byte[] digest = mac.doFinal(NameNormalizer.normalize(rawName).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("当前 JDK 不支持 HMAC-SHA-256", ex);
        }
    }
}
