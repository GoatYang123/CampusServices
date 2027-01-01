package campus.melody.service;

import campus.melody.web.BusinessException;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.Optional;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class StudentPasswordService {
    private static final int ITERATIONS = 600_000;
    private static final HexFormat HEX = HexFormat.of();
    private final SecureRandom random = new SecureRandom();
    private final JdbcTemplate jdbc;

    public StudentPasswordService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public boolean hasPassword(String hash) {
        return Boolean.TRUE.equals(jdbc.queryForObject(
            "SELECT EXISTS (SELECT 1 FROM student_passwords WHERE student_hash = ?)", Boolean.class, hash));
    }

    public void verifyLogin(String hash, String password) {
        find(hash).ifPresent(stored -> {
            if (!stored.matches(password)) {
                throw new BusinessException(HttpStatus.UNAUTHORIZED,
                    "Enter the correct password for this account. / 此账号已设置密码，请输入正确的密码");
            }
        });
    }

    public void create(String hash, String password) {
        Credential next = encode(password);
        try {
            jdbc.update("INSERT INTO student_passwords (student_hash, salt, password_hash, iterations) VALUES (?, ?, ?, ?)",
                hash, next.salt(), next.digest(), ITERATIONS);
        } catch (DuplicateKeyException duplicate) {
            throw conflict();
        }
    }

    public void save(String hash, String currentPassword, String newPassword) {
        Optional<Credential> previous = find(hash);
        if (previous.isEmpty()) {
            create(hash, newPassword);
            return;
        }
        if (!previous.get().matches(currentPassword)) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "Incorrect current password. / 当前密码不正确");
        }
        Credential next = encode(newPassword);
        int changed = jdbc.update("""
            UPDATE student_passwords SET salt = ?, password_hash = ?, iterations = ?
            WHERE student_hash = ? AND password_hash = ?
            """, next.salt(), next.digest(), ITERATIONS, hash, previous.get().digest());
        if (changed != 1) throw conflict();
    }

    private BusinessException conflict() {
        return new BusinessException(HttpStatus.CONFLICT,
            "Password changed. Refresh and try again. / 密码已更新，请刷新后重试");
    }

    public void remove(String hash) {
        jdbc.update("DELETE FROM student_passwords WHERE student_hash = ?", hash);
    }

    private Optional<Credential> find(String hash) {
        return jdbc.query("SELECT salt, password_hash, iterations FROM student_passwords WHERE student_hash = ?",
            (rs, i) -> new Credential(rs.getString(1), rs.getString(2), rs.getInt(3)), hash).stream().findFirst();
    }

    private Credential encode(String password) {
        if (password == null || password.isBlank() || password.length() < 8 || password.length() > 128) {
            throw new BusinessException(HttpStatus.BAD_REQUEST,
                "Use 8–128 characters, not just spaces. / 密码需为 8–128 个字符，不能全为空格");
        }
        byte[] salt = new byte[16];
        random.nextBytes(salt);
        return new Credential(HEX.formatHex(salt), HEX.formatHex(derive(password, salt, ITERATIONS)), ITERATIONS);
    }

    private static byte[] derive(String password, byte[] salt, int iterations) {
        PBEKeySpec key = new PBEKeySpec(password.toCharArray(), salt, iterations, 256);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(key).getEncoded();
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Password hashing unavailable", ex);
        } finally {
            key.clearPassword();
        }
    }

    private record Credential(String salt, String digest, int iterations) {
        boolean matches(String password) {
            return password != null && !password.isEmpty() && MessageDigest.isEqual(
                HEX.parseHex(digest), derive(password, HEX.parseHex(salt), iterations));
        }
    }
}
