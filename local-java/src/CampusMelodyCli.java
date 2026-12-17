import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.text.Normalizer;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Scanner;

/**
 * 校园点歌系统：本地 Java 程序版（仅依赖 JDK 17+）。
 * 学生名单来自 TXT；点歌记录使用学生姓名的 SHA-256 哈希限制一人一次。
 */
public final class CampusMelodyCli {
    private static final Scanner SCANNER = new Scanner(System.in, StandardCharsets.UTF_8);

    private CampusMelodyCli() {
    }

    public static void main(String[] args) throws Exception {
        Path studentsFile = argumentPath(args, "--students=", Path.of("students.txt"));
        Path dataFile = argumentPath(args, "--data=", Path.of("data", "songs.tsv"));
        Map<String, String> students = StudentDirectory.load(studentsFile);
        SongStore store = SongStore.load(dataFile);

        println("======================================");
        println("        星声校园点歌台 · Java 版");
        println("======================================");
        println("名单：" + studentsFile.toAbsolutePath());
        println("记录：" + dataFile.toAbsolutePath());

        boolean running = true;
        while (running) {
            println("\n请输入学生姓名登录（输入 0 退出）：");
            String input = readLine().trim();
            if (input.equals("0")) {
                break;
            }
            String normalized = NameNormalizer.normalize(input);
            String studentHash = NameHasher.sha256(normalized);
            String studentName = students.get(studentHash);
            if (studentName == null) {
                println("登录失败：该姓名不在学生名单中。");
                continue;
            }

            boolean loggedIn = true;
            while (loggedIn) {
                println("\n当前学生：" + studentName);
                println("1. 提交点歌（每人仅一次）");
                println("2. 查看待播清单");
                println("3. 查看播放历史");
                println("4. 管理播放状态（本地演示）");
                println("5. 退出登录");
                println("0. 退出程序");
                print("请选择：");
                switch (readLine().trim()) {
                    case "1" -> submitSong(store, studentHash, studentName);
                    case "2" -> printSongs(store.songs(false), "待播清单");
                    case "3" -> printSongs(store.songs(true), "播放历史");
                    case "4" -> changePlayedStatus(store);
                    case "5" -> loggedIn = false;
                    case "0" -> {
                        loggedIn = false;
                        running = false;
                    }
                    default -> println("无效选项，请重新输入。");
                }
            }
        }
        println("感谢使用，再见！");
    }

    private static void submitSong(SongStore store, String studentHash, String studentName) throws IOException {
        if (store.hasSubmitted(studentHash)) {
            println("你已提交过歌曲，不能重复点歌。即使退出登录或重启程序，此限制仍然有效。");
            return;
        }
        print("歌曲名称：");
        String songName = readLine().trim();
        print("歌手：");
        String artist = readLine().trim();
        print("留言/祝福（可选）：");
        String message = readLine().trim();
        try {
            validate("歌曲名称", songName, 120, true);
            validate("歌手", artist, 120, true);
            validate("留言", message, 500, false);
        } catch (IllegalArgumentException ex) {
            println(ex.getMessage());
            return;
        }
        Song song = store.add(studentHash, studentName, songName, artist, message);
        println("提交成功！点歌编号：" + song.id() + "，请留意广播站播放安排。");
    }

    private static void changePlayedStatus(SongStore store) throws IOException {
        print("请输入点歌编号：");
        String value = readLine().trim();
        final long id;
        try {
            id = Long.parseLong(value);
        } catch (NumberFormatException ex) {
            println("编号必须是数字。");
            return;
        }
        print("设置为已播放？(y/n)：");
        boolean played = readLine().trim().toLowerCase(Locale.ROOT).equals("y");
        if (store.setPlayed(id, played)) {
            println("状态已更新。");
        } else {
            println("未找到该点歌记录。");
        }
    }

    private static void printSongs(List<Song> songs, String title) {
        println("\n--- " + title + " ---");
        if (songs.isEmpty()) {
            println("暂无记录。");
            return;
        }
        for (Song song : songs) {
            println("#" + song.id() + "  " + song.songName() + " — " + song.artist());
            println("点歌人：" + song.requesterName() + "    时间：" + song.createdAt());
            if (!song.message().isBlank()) {
                println("留言：" + song.message());
            }
        }
    }

    private static void validate(String label, String value, int maxLength, boolean required) {
        if (required && value.isBlank()) {
            throw new IllegalArgumentException(label + "不能为空。");
        }
        if (value.codePointCount(0, value.length()) > maxLength) {
            throw new IllegalArgumentException(label + "最多 " + maxLength + " 个字符。");
        }
        if (value.chars().anyMatch(ch -> Character.isISOControl(ch) && ch != '\n' && ch != '\t')) {
            throw new IllegalArgumentException(label + "包含不可见控制字符。");
        }
    }

    private static Path argumentPath(String[] args, String prefix, Path defaultPath) {
        for (String arg : args) {
            if (arg.startsWith(prefix)) {
                return Path.of(arg.substring(prefix.length()));
            }
        }
        return defaultPath;
    }

    private static String readLine() {
        return SCANNER.hasNextLine() ? SCANNER.nextLine() : "0";
    }

    private static void print(String text) {
        System.out.print(text);
    }

    private static void println(String text) {
        System.out.println(text);
    }

    private static final class StudentDirectory {
        static Map<String, String> load(Path file) throws IOException {
            if (!Files.isRegularFile(file)) {
                throw new IOException("找不到学生名单：" + file.toAbsolutePath());
            }
            Map<String, String> students = new LinkedHashMap<>();
            try (BufferedReader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                String line;
                int lineNumber = 0;
                while ((line = reader.readLine()) != null) {
                    lineNumber++;
                    String name = line.strip().replace("\uFEFF", "");
                    if (name.isEmpty() || name.startsWith("#")) {
                        continue;
                    }
                    if (name.codePointCount(0, name.length()) > 80) {
                        throw new IOException("名单第 " + lineNumber + " 行姓名过长。");
                    }
                    String hash = NameHasher.sha256(NameNormalizer.normalize(name));
                    String previous = students.putIfAbsent(hash, name);
                    if (previous != null && !previous.equals(name)) {
                        throw new IOException("名单第 " + lineNumber + " 行规范化后与其他姓名重复：" + name);
                    }
                }
            }
            if (students.isEmpty()) {
                throw new IOException("学生名单为空，请每行填写一个学生姓名。");
            }
            return Map.copyOf(students);
        }
    }

    private static final class NameNormalizer {
        static String normalize(String rawName) {
            if (rawName == null) {
                return "";
            }
            String normalized = Normalizer.normalize(rawName.strip(), Normalizer.Form.NFKC);
            normalized = normalized.replaceAll("\\s+", " ");
            return normalized.toLowerCase(Locale.ROOT);
        }
    }

    private static final class NameHasher {
        static String sha256(String value) {
            try {
                byte[] digest = MessageDigest.getInstance("SHA-256")
                        .digest(value.getBytes(StandardCharsets.UTF_8));
                return HexFormat.of().formatHex(digest);
            } catch (NoSuchAlgorithmException ex) {
                throw new IllegalStateException("当前 JDK 不支持 SHA-256", ex);
            }
        }
    }

    private record Song(long id, String studentHash, String requesterName, String songName,
                        String artist, String message, boolean played, Instant createdAt,
                        Instant playedAt) {
        Song withPlayed(boolean newPlayed) {
            return new Song(id, studentHash, requesterName, songName, artist, message,
                    newPlayed, createdAt, newPlayed ? Instant.now() : null);
        }
    }

    private static final class SongStore {
        private final Path file;
        private final Map<Long, Song> songs;
        private long nextId = 1;

        private SongStore(Path file, Map<Long, Song> songs) {
            this.file = file;
            this.songs = songs;
            this.nextId = songs.keySet().stream().mapToLong(Long::longValue).max().orElse(0) + 1;
        }

        static SongStore load(Path file) throws IOException {
            Map<Long, Song> songs = new LinkedHashMap<>();
            if (Files.exists(file)) {
                try (BufferedReader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                    String line;
                    int lineNumber = 0;
                    while ((line = reader.readLine()) != null) {
                        lineNumber++;
                        if (line.isBlank()) {
                            continue;
                        }
                        try {
                            String[] fields = line.split("\\t", -1);
                            if (fields.length != 9) {
                                throw new IOException("字段数量不正确");
                            }
                            Song song = new Song(
                                    Long.parseLong(fields[0]), fields[1], decode(fields[2]),
                                    decode(fields[3]), decode(fields[4]), decode(fields[5]),
                                    Boolean.parseBoolean(fields[6]), Instant.parse(fields[7]),
                                    fields[8].isEmpty() ? null : Instant.parse(fields[8]));
                            songs.put(song.id(), song);
                        } catch (Exception ex) {
                            throw new IOException("点歌记录第 " + lineNumber + " 行已损坏", ex);
                        }
                    }
                }
            }
            return new SongStore(file, songs);
        }

        boolean hasSubmitted(String studentHash) {
            return songs.values().stream().anyMatch(song -> song.studentHash().equals(studentHash));
        }

        Song add(String studentHash, String requesterName, String songName,
                 String artist, String message) throws IOException {
            if (hasSubmitted(studentHash)) {
                throw new IllegalStateException("该学生已经点过歌。");
            }
            Song song = new Song(nextId++, studentHash, requesterName, songName, artist,
                    message, false, Instant.now(), null);
            songs.put(song.id(), song);
            save();
            return song;
        }

        boolean setPlayed(long id, boolean played) throws IOException {
            Song song = songs.get(id);
            if (song == null) {
                return false;
            }
            songs.put(id, song.withPlayed(played));
            save();
            return true;
        }

        List<Song> songs(boolean played) {
            return songs.values().stream()
                    .filter(song -> song.played() == played)
                    .sorted(Comparator.comparing(Song::createdAt))
                    .toList();
        }

        private void save() throws IOException {
            Files.createDirectories(file.toAbsolutePath().getParent());
            Path temp = file.resolveSibling(file.getFileName() + ".tmp");
            try (BufferedWriter writer = Files.newBufferedWriter(temp, StandardCharsets.UTF_8)) {
                for (Song song : songs.values()) {
                    writer.write(String.join("\t",
                            Long.toString(song.id()), song.studentHash(), encode(song.requesterName()),
                            encode(song.songName()), encode(song.artist()), encode(song.message()),
                            Boolean.toString(song.played()), song.createdAt().toString(),
                            song.playedAt() == null ? "" : song.playedAt().toString()));
                    writer.newLine();
                }
            }
            try {
                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING,
                        StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException ex) {
                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
            }
        }

        private static String encode(String text) {
            return Base64.getEncoder().encodeToString(text.getBytes(StandardCharsets.UTF_8));
        }

        private static String decode(String text) {
            return new String(Base64.getDecoder().decode(text), StandardCharsets.UTF_8);
        }
    }
}
