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
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Scanner;
import java.util.Set;

/**
 * 校园服务单机命令行版，仅依赖 JDK 17。
 * 点歌、志愿报名与候补、论坛置顶均使用本地 TSV 文件持久化。
 */
public final class CampusMelodyCli {
    private static final Scanner SCANNER = new Scanner(System.in, StandardCharsets.UTF_8);
    private static final ZoneId CAMPUS_ZONE = ZoneId.of("Asia/Shanghai");
    private static Set<String> pinOperators = Set.of();
    private static Set<String> volunteerMaintainers = Set.of();

    private static Set<String> configuredNames(String variable) {
        String value = System.getenv().getOrDefault(variable, "");
        return java.util.Arrays.stream(value.split(","))
            .map(NameNormalizer::normalize)
            .filter(name -> !name.isBlank())
            .collect(java.util.stream.Collectors.toUnmodifiableSet());
    }

    private CampusMelodyCli() {}

    public static void main(String[] args) throws Exception {
        if (List.of(args).contains("--self-test")) {
            pinOperators = Set.of("demo-owner", "demo-admin", "demo-reviewer");
            volunteerMaintainers = Set.of("demo-owner");
            runSelfTest();
            return;
        }
        pinOperators = configuredNames("CAMPUS_FORUM_PIN_OPERATORS");
        volunteerMaintainers = configuredNames("CAMPUS_VOLUNTEER_MAINTAINERS");
        Path studentsFile = argumentPath(args, "--students=", Path.of("students.txt"));
        Path teachersFile = argumentPath(args, "--teachers=", Path.of("teachers.txt"));
        Path volunteerStudentsFile = argumentPath(args, "--volunteer-students=", Path.of("volunteer-students.txt"));
        Path songFile = argumentPath(args, "--data=", Path.of("data", "songs.tsv"));
        Path volunteerFile = argumentPath(args, "--volunteer-data=", Path.of("data", "volunteer.tsv"));
        Path forumFile = argumentPath(args, "--forum-data=", Path.of("data", "forum.tsv"));
        String teacherPassword = argumentValue(args, "--teacher-password=", System.getenv().getOrDefault("CAMPUS_TEACHER_PASSWORD", ""));
        int graduationHours = Integer.parseInt(argumentValue(args, "--graduation-hours=", "40"));

        Map<String, String> students = NameDirectory.load(studentsFile, true);
        Map<String, String> teachers = NameDirectory.load(teachersFile, false);
        Map<String, String> volunteerStudents = NameDirectory.load(volunteerStudentsFile, false);
        SongStore songs = SongStore.load(songFile);
        VolunteerStore volunteers = VolunteerStore.load(volunteerFile, graduationHours);
        ForumStore forum = ForumStore.load(forumFile);

        println("======================================");
        println("       校园服务 · 单机 Java 版");
        println("======================================");
        println("学生名单：" + studentsFile.toAbsolutePath());
        println("本地数据：" + songFile.toAbsolutePath().getParent());
        println("毕业所需加拿大义工时长：" + graduationHours + "h");

        while (true) {
            println("\n1. 学生登录（无需密码）");
            println("2. 教师登录（需要教师密码）");
            println("3. 游客浏览");
            println("0. 退出程序");
            print("请选择：");
            switch (readLine().trim()) {
                case "1" -> {
                    Session student = login(students, false, "");
                    if (student != null) {
                        student = student.withVolunteerAccess(hasName(volunteerStudents, student.name()));
                        sessionMenu(student, songs, volunteers, forum);
                    }
                }
                case "2" -> {
                    Session teacher = login(teachers, true, teacherPassword);
                    if (teacher != null) sessionMenu(teacher, songs, volunteers, forum);
                }
                case "3" -> guestMenu(songs, volunteers, forum);
                case "0" -> {
                    println("感谢使用，再见！");
                    return;
                }
                default -> println("无效选项，请重新输入。");
            }
        }
    }

    private static Session login(Map<String, String> directory, boolean teacher, String password) {
        print(teacher ? "教师姓名：" : "学生姓名：");
        String name = readLine().trim();
        String actualName = findName(directory, name);
        if (actualName == null) {
            println("登录失败：该姓名不在对应名单中。");
            return null;
        }
        if (teacher) {
            if (password.isBlank()) {
                println("请先通过 CAMPUS_TEACHER_PASSWORD 或 --teacher-password= 配置教师密码。");
                return null;
            }
            print("教师密码：");
            if (!password.equals(readLine())) {
                println("密码错误。");
                return null;
            }
        }
        println("登录成功：" + actualName);
        return new Session(actualName, NameHasher.sha256(NameNormalizer.normalize(actualName)), teacher, teacher);
    }

    private static void guestMenu(SongStore songs, VolunteerStore volunteers, ForumStore forum) {
        LinkedHashMap<String, MenuAction> actions = new LinkedHashMap<>();
        actions.put("1", MenuAction.of("查看待播清单", () -> printSongs(songs.songs(false), "待播清单")));
        actions.put("2", MenuAction.of("查看播放历史", () -> printSongs(songs.songs(true), "播放历史")));
        actions.put("3", MenuAction.of("浏览 校园论坛", () -> printForum(forum)));
        actions.put("4", MenuAction.of("浏览志愿服务项目", () -> printVolunteerTasks(volunteers)));
        runMenu(actions, "返回");
    }

    private static void sessionMenu(Session session, SongStore songs, VolunteerStore volunteers, ForumStore forum) {
        while (true) {
            LinkedHashMap<String, MenuAction> actions = new LinkedHashMap<>();
            if (!session.teacher()) actions.put("1", MenuAction.of("提交点歌（每人仅一次）", () -> submitSong(songs, session)));
            actions.put("2", MenuAction.of("查看待播清单", () -> printSongs(songs.songs(false), "待播清单")));
            actions.put("3", MenuAction.of("查看播放历史", () -> printSongs(songs.songs(true), "播放历史")));
            actions.put("4", MenuAction.of("浏览 校园论坛", () -> printForum(forum)));
            if (!session.teacher()) actions.put("5", MenuAction.of("发布论坛帖子", () -> createForumPost(forum, session)));
            if (isPinOperator(session.name())) actions.put("6", MenuAction.of("置顶或取消置顶帖子", () -> toggleForumPin(forum, session)));
            if (!session.teacher()) {
                actions.put("7", MenuAction.of("浏览志愿服务项目", () -> printVolunteerTasks(volunteers)));
                actions.put("8", MenuAction.of("报名或加入候补", () -> signupForVolunteer(volunteers, session)));
                actions.put("9", MenuAction.of("取消报名或候补", () -> cancelVolunteer(volunteers, session)));
            } else {
                actions.put("7", MenuAction.of("浏览志愿服务项目", () -> printVolunteerTasks(volunteers)));
            }
            if (session.canVolunteer()) {
                actions.put("10", MenuAction.of("发布志愿服务项目", () -> publishVolunteerTask(volunteers, session)));
                actions.put("11", MenuAction.of("删除志愿服务项目", () -> deleteVolunteerTask(volunteers, session)));
            }
            if (session.teacher()) {
                actions.put("12", MenuAction.of("管理本人项目报名名单", () -> manageVolunteerParticipants(volunteers, session)));
                actions.put("13", MenuAction.of("管理播放状态（本地演示）", () -> changePlayedStatus(songs)));
            }
            println("\n当前用户：" + session.name() + (session.teacher() ? "（教师）" : "（学生）"));
            if (!runMenu(actions, "退出登录")) return;
        }
    }

    private static boolean runMenu(LinkedHashMap<String, MenuAction> actions, String exitLabel) {
        List<String> keys = new ArrayList<>(actions.keySet());
        for (String key : keys) println(key + ". " + actions.get(key).label());
        println("0. " + exitLabel);
        print("请选择：");
        String selected = readLine().trim();
        if (selected.equals("0")) return false;
        MenuAction action = actions.get(selected);
        if (action == null) {
            println("无效选项，请重新输入。");
            return true;
        }
        try {
            action.run();
        } catch (Exception ex) {
            println(ex.getMessage());
        }
        return true;
    }

    private static void submitSong(SongStore store, Session student) throws IOException {
        if (store.hasSubmitted(student.hash())) {
            println("你已提交过歌曲，不能重复点歌。即使退出登录或重启程序，此限制仍然有效。");
            return;
        }
        print("歌曲名称：");
        String songName = readLine().trim();
        print("歌手：");
        String artist = readLine().trim();
        print("留言/祝福（可选）：");
        String message = readLine().trim();
        validate("歌曲名称", songName, 120, true);
        validate("歌手", artist, 120, true);
        validate("留言", message, 500, false);
        Song song = store.add(student.hash(), student.name(), songName, artist, message);
        println("提交成功！点歌编号：" + song.id() + "，请留意广播站播放安排。");
    }

    private static void changePlayedStatus(SongStore store) throws IOException {
        print("请输入点歌编号：");
        long id = parseLong(readLine().trim(), "点歌编号");
        print("设置为已播放？(y/n)：");
        boolean played = readLine().trim().toLowerCase(Locale.ROOT).equals("y");
        println(store.setPlayed(id, played) ? "状态已更新。" : "未找到该点歌记录。");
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
            if (!song.message().isBlank()) println("留言：" + song.message());
        }
    }

    private static void createForumPost(ForumStore forum, Session student) throws IOException {
        print("帖子内容：");
        String content = readLine().trim();
        validate("帖子内容", content, 2000, true);
        ForumPost post = forum.create(student.hash(), student.name(), content);
        println("帖子已发布，编号：" + post.id());
    }

    private static void printForum(ForumStore forum) {
        println("\n--- 校园论坛 ---");
        List<ForumPost> posts = forum.list();
        if (posts.isEmpty()) {
            println("暂无帖子。");
            return;
        }
        for (ForumPost post : posts) {
            println("#" + post.id() + (post.pinned() ? "  [置顶]" : "") + "  " + post.authorName() + "：" + post.content());
            println("发布时间：" + post.createdAt());
        }
    }

    private static void toggleForumPin(ForumStore forum, Session operator) throws IOException {
        print("帖子编号：");
        long id = parseLong(readLine().trim(), "帖子编号");
        print("置顶？(y/n)：");
        boolean pinned = readLine().trim().equalsIgnoreCase("y");
        forum.setPinned(id, operator.name(), pinned);
        println(pinned ? "帖子已置顶。" : "已取消置顶。");
    }

    private static void publishVolunteerTask(VolunteerStore store, Session operator) throws IOException {
        print("服务项目：");
        String title = readLine().trim();
        print("项目说明（可选）：");
        String description = readLine().trim();
        print("服务日期（yyyy-MM-dd）：");
        LocalDate date = LocalDate.parse(readLine().trim());
        print("Canadian hours / 加拿大义工时长：");
        double hours = parseDouble(readLine().trim(), "志愿时长");
        print("需要人数（1–10000）：");
        int capacity = Integer.parseInt(readLine().trim());
        print("自定义奖励（留空为无奖励）：");
        String reward = readLine().trim();
        long id = store.create(title, description, date, hours, reward, operator, capacity);
        println("志愿项目已发布，编号：" + id);
    }

    private static void printVolunteerTasks(VolunteerStore store) {
        println("\n--- 志愿服务项目（毕业要求 " + store.graduationHours + "h Canadian hours） ---");
        List<VolunteerTask> tasks = store.list();
        if (tasks.isEmpty()) {
            println("暂无项目。");
            return;
        }
        for (VolunteerTask task : tasks) {
            println("#" + task.id() + "  " + task.title() + (task.isPast() ? "  [已过期]" : ""));
            println("日期：" + task.serviceDate() + "  时长：" + task.durationHours() + "h Canadian hours");
            println("奖励：" + task.reward() + "  人数：" + store.confirmedCount(task.id()) + "/" + task.capacity() + "  发布者：" + task.authorName());
            if (!task.description().isBlank()) println("说明：" + task.description());
        }
    }

    private static void signupForVolunteer(VolunteerStore store, Session student) throws IOException {
        print("报名项目编号：");
        long taskId = parseLong(readLine().trim(), "项目编号");
        Participation participation = store.signup(taskId, student);
        println(participation.status().equals("CONFIRMED") ? "报名成功，已获得正式名额。" : "项目已满，请等待候补。当前候补第 " + participation.position() + " 位。");
    }

    private static void cancelVolunteer(VolunteerStore store, Session student) throws IOException {
        print("取消报名或候补的项目编号：");
        long taskId = parseLong(readLine().trim(), "项目编号");
        store.cancel(taskId, student);
        println("已取消。正式参与每 180 天最多取消一次，候补可随时取消。");
    }

    private static void manageVolunteerParticipants(VolunteerStore store, Session teacher) throws IOException {
        print("本人项目编号：");
        long taskId = parseLong(readLine().trim(), "项目编号");
        List<Participation> participants = store.participants(taskId, teacher.hash());
        if (participants.isEmpty()) {
            println("暂无报名记录。");
            return;
        }
        for (Participation item : participants) {
            println("#" + item.id() + "  " + item.studentName() + "  " + item.status() + (item.status().equals("WAITLIST") ? "  候补第 " + item.position() + " 位" : ""));
        }
        print("要移除的报名记录编号（留空返回）：");
        String value = readLine().trim();
        if (value.isBlank()) return;
        store.removeParticipant(parseLong(value, "报名记录编号"), teacher.hash());
        println("参与者已移除，最早候补已自动转正（如有）。");
    }

    private static void deleteVolunteerTask(VolunteerStore store, Session operator) throws IOException {
        print("删除项目编号：");
        long taskId = parseLong(readLine().trim(), "项目编号");
        store.delete(taskId, operator);
        println("项目已删除。");
    }

    private static void runSelfTest() throws Exception {
        Path directory = Files.createTempDirectory("campus-cli-self-test");
        SongStore songs = SongStore.load(directory.resolve("songs.tsv"));
        songs.add("a-hash", "Student A", "Test Song", "Test Artist", "Compatibility");
        check(SongStore.load(directory.resolve("songs.tsv")).hasSubmitted("a-hash"), "旧点歌 TSV 格式应正确保存并重新加载");
        Session teacher = new Session("Test Teacher", "teacher-hash", true, true);
        VolunteerStore volunteers = VolunteerStore.load(directory.resolve("volunteer.tsv"), 40);
        long firstTask = volunteers.create("Capacity test", "", LocalDate.now(CAMPUS_ZONE).plusDays(2), 2, "Badge", teacher, 1);
        Session a = new Session("Student A", "a-hash", false, false);
        Session b = new Session("Student B", "b-hash", false, false);
        check(volunteers.signup(firstTask, a).status().equals("CONFIRMED"), "第一人应获得正式名额");
        expectFailure(() -> volunteers.signup(firstTask, a), "重复报名应被拒绝");
        check(volunteers.signup(firstTask, b).status().equals("WAITLIST"), "第二人应进入候补");
        long firstParticipation = volunteers.participants(firstTask, teacher.hash()).get(0).id();
        volunteers.removeParticipant(firstParticipation, teacher.hash());
        check(volunteers.participants(firstTask, teacher.hash()).get(0).studentName().equals("Student B"), "最早候补应自动转正");
        long secondTask = volunteers.create("Cancellation test", "", LocalDate.now(CAMPUS_ZONE).plusDays(3), 1, "NONE", teacher, 1);
        volunteers.signup(secondTask, b);
        volunteers.cancel(secondTask, b);
        long thirdTask = volunteers.create("Cooldown test", "", LocalDate.now(CAMPUS_ZONE).plusDays(4), 1, "NONE", teacher, 1);
        volunteers.signup(thirdTask, b);
        expectFailure(() -> volunteers.cancel(thirdTask, b), "一百八十天内第二次取消应被拒绝");
        Session otherTeacher = new Session("Other Teacher", "other-hash", true, true);
        expectFailure(() -> volunteers.delete(firstTask, otherTeacher), "其他教师不能删除本人以外项目");
        volunteers.delete(thirdTask, new Session("demo-owner", "developer-hash", false, true));
        VolunteerStore reloaded = VolunteerStore.load(directory.resolve("volunteer.tsv"), 40);
        check(reloaded.list().size() == 2, "志愿数据应正确保存并重新加载");

        ForumStore forum = ForumStore.load(directory.resolve("forum.tsv"));
        ForumPost firstPost = forum.create("a-hash", "Student A", "First post");
        ForumPost secondPost = forum.create("b-hash", "Student B", "Second post");
        expectFailure(() -> forum.setPinned(firstPost.id(), "Student A", true), "普通学生不能置顶");
        forum.setPinned(firstPost.id(), "demo-owner", true);
        forum.setPinned(secondPost.id(), "demo-admin", true);
        check(forum.list().get(0).id() == secondPost.id(), "置顶帖子应按置顶时间排序");
        forum.setPinned(firstPost.id(), "demo-reviewer", false);
        check(!forum.list().get(1).pinned(), "取消置顶应生效");
        ForumStore forumReloaded = ForumStore.load(directory.resolve("forum.tsv"));
        check(forumReloaded.list().size() == 2, "论坛数据应正确保存并重新加载");
        println("SELF-TEST PASSED：点歌数据结构兼容，报名、候补、转正、取消限制和三人置顶均通过。目录：" + directory);
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new IllegalStateException(message);
    }

    private static void expectFailure(ThrowingAction action, String message) throws Exception {
        try {
            action.run();
        } catch (IllegalArgumentException | IllegalStateException expected) {
            return; // 只有实际发生业务拒绝才通过，不能把未拒绝误判为成功。
        }
        throw new IllegalStateException(message);
    }

    private static boolean isPinOperator(String name) {
        return pinOperators.contains(NameNormalizer.normalize(name));
    }

    private static boolean hasName(Map<String, String> directory, String name) {
        return findName(directory, name) != null;
    }

    private static String findName(Map<String, String> directory, String input) {
        String normalized = NameNormalizer.normalize(input);
        return directory.get(NameHasher.sha256(normalized));
    }

    private static long parseLong(String value, String label) {
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException(label + "必须是数字。", ex);
        }
    }

    private static double parseDouble(String value, String label) {
        try {
            return Double.parseDouble(value);
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException(label + "必须是数字。", ex);
        }
    }

    private static void validate(String label, String value, int maxLength, boolean required) {
        if (required && value.isBlank()) throw new IllegalArgumentException(label + "不能为空。");
        if (value.codePointCount(0, value.length()) > maxLength) throw new IllegalArgumentException(label + "最多 " + maxLength + " 个字符。");
        if (value.chars().anyMatch(ch -> Character.isISOControl(ch) && ch != '\n' && ch != '\t')) throw new IllegalArgumentException(label + "包含不可见控制字符。");
    }

    private static Path argumentPath(String[] args, String prefix, Path defaultPath) {
        return Path.of(argumentValue(args, prefix, defaultPath.toString()));
    }

    private static String argumentValue(String[] args, String prefix, String fallback) {
        for (String arg : args) if (arg.startsWith(prefix)) return arg.substring(prefix.length());
        return fallback;
    }

    private static String readLine() {
        return SCANNER.hasNextLine() ? SCANNER.nextLine() : "0";
    }

    private static void print(String text) { System.out.print(text); }
    private static void println(String text) { System.out.println(text); }

    private record MenuAction(String label, ThrowingAction action) {
        void run() throws Exception { action.run(); }
        static MenuAction of(String label, ThrowingAction action) {
            return new MenuAction(label, action);
        }
    }

    @FunctionalInterface
    private interface ThrowingAction { void run() throws Exception; }

    private record Session(String name, String hash, boolean teacher, boolean canVolunteer) {
        Session withVolunteerAccess(boolean access) { return new Session(name, hash, teacher, access); }
    }

    private static final class NameDirectory {
        static Map<String, String> load(Path file, boolean required) throws IOException {
            if (!Files.isRegularFile(file)) {
                if (required) throw new IOException("找不到名单：" + file.toAbsolutePath());
                return Map.of();
            }
            Map<String, String> names = new LinkedHashMap<>();
            try (BufferedReader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                String line;
                int lineNumber = 0;
                while ((line = reader.readLine()) != null) {
                    lineNumber++;
                    String name = line.strip().replace("\uFEFF", "");
                    if (name.isEmpty() || name.startsWith("#")) continue;
                    if (name.codePointCount(0, name.length()) > 80) throw new IOException("名单第 " + lineNumber + " 行姓名过长。");
                    String hash = NameHasher.sha256(NameNormalizer.normalize(name));
                    String previous = names.putIfAbsent(hash, name);
                    if (previous != null && !previous.equals(name)) throw new IOException("名单存在规范化后重复的姓名：" + name);
                }
            }
            if (required && names.isEmpty()) throw new IOException("学生名单为空，请每行填写一个学生姓名。");
            return Map.copyOf(names);
        }
    }

    private static final class NameNormalizer {
        static String normalize(String rawName) {
            if (rawName == null) return "";
            String value = Normalizer.normalize(rawName.strip(), Normalizer.Form.NFKC);
            return value.replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
        }
    }

    private static final class NameHasher {
        static String sha256(String value) {
            try {
                byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
                return HexFormat.of().formatHex(digest);
            } catch (NoSuchAlgorithmException ex) {
                throw new IllegalStateException("当前 JDK 不支持 SHA-256", ex);
            }
        }
    }

    private record Song(long id, String studentHash, String requesterName, String songName,
                        String artist, String message, boolean played, Instant createdAt, Instant playedAt) {
        Song withPlayed(boolean newPlayed) {
            return new Song(id, studentHash, requesterName, songName, artist, message, newPlayed, createdAt, newPlayed ? Instant.now() : null);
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
                        if (line.isBlank()) continue;
                        try {
                            String[] fields = line.split("\\t", -1);
                            if (fields.length != 9) throw new IOException("字段数量不正确");
                            Song song = new Song(Long.parseLong(fields[0]), fields[1], Tsv.decode(fields[2]), Tsv.decode(fields[3]), Tsv.decode(fields[4]), Tsv.decode(fields[5]), Boolean.parseBoolean(fields[6]), Instant.parse(fields[7]), fields[8].isEmpty() ? null : Instant.parse(fields[8]));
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

        Song add(String studentHash, String requesterName, String songName, String artist, String message) throws IOException {
            if (hasSubmitted(studentHash)) throw new IllegalStateException("该学生已经点过歌。");
            Song song = new Song(nextId++, studentHash, requesterName, songName, artist, message, false, Instant.now(), null);
            songs.put(song.id(), song);
            save();
            return song;
        }

        boolean setPlayed(long id, boolean played) throws IOException {
            Song song = songs.get(id);
            if (song == null) return false;
            songs.put(id, song.withPlayed(played));
            save();
            return true;
        }

        List<Song> songs(boolean played) {
            return songs.values().stream().filter(song -> song.played() == played).sorted(Comparator.comparing(Song::createdAt)).toList();
        }

        private void save() throws IOException {
            Files.createDirectories(file.toAbsolutePath().getParent());
            Path temp = file.resolveSibling(file.getFileName() + ".tmp");
            try (BufferedWriter writer = Files.newBufferedWriter(temp, StandardCharsets.UTF_8)) {
                for (Song song : songs.values()) {
                    writer.write(String.join("\t", Long.toString(song.id()), song.studentHash(), Tsv.encode(song.requesterName()), Tsv.encode(song.songName()), Tsv.encode(song.artist()), Tsv.encode(song.message()), Boolean.toString(song.played()), song.createdAt().toString(), song.playedAt() == null ? "" : song.playedAt().toString()));
                    writer.newLine();
                }
            }
            moveIntoPlace(temp, file);
        }
    }

    private record VolunteerTask(long id, String title, String description, LocalDate serviceDate,
                                  double durationHours, String reward, String authorName, String authorHash,
                                  int capacity, Instant createdAt) {
        boolean isPast() { return serviceDate.isBefore(LocalDate.now(CAMPUS_ZONE)); }
    }

    private record Participation(long id, long taskId, String studentHash, String studentName,
                                  String status, int position, Instant createdAt, Instant cancelledAt) {
        boolean active() { return !status.equals("CANCELLED"); }
        Participation withStatus(String newStatus, Instant cancelledAt) { return new Participation(id, taskId, studentHash, studentName, newStatus, position, createdAt, cancelledAt); }
    }

    private static final class VolunteerStore {
        private final Path file;
        private final int graduationHours;
        private final Map<Long, VolunteerTask> tasks = new LinkedHashMap<>();
        private final Map<Long, Participation> participations = new LinkedHashMap<>();
        private final Map<String, Instant> cancellations = new LinkedHashMap<>();
        private long nextTaskId = 1;
        private long nextParticipationId = 1;

        private VolunteerStore(Path file, int graduationHours) {
            this.file = file;
            this.graduationHours = graduationHours;
        }

        static VolunteerStore load(Path file, int graduationHours) throws IOException {
            VolunteerStore store = new VolunteerStore(file, graduationHours);
            if (Files.exists(file)) {
                try (BufferedReader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        if (line.isBlank()) continue;
                        String[] f = line.split("\\t", -1);
                        switch (f[0]) {
                            case "T" -> {
                                VolunteerTask task = new VolunteerTask(Long.parseLong(f[1]), Tsv.decode(f[2]), Tsv.decode(f[3]), LocalDate.parse(f[4]), Double.parseDouble(f[5]), Tsv.decode(f[6]), Tsv.decode(f[7]), f[8], Integer.parseInt(f[9]), Instant.parse(f[10]));
                                store.tasks.put(task.id(), task);
                                store.nextTaskId = Math.max(store.nextTaskId, task.id() + 1);
                            }
                            case "P" -> {
                                Participation item = new Participation(Long.parseLong(f[1]), Long.parseLong(f[2]), f[3], Tsv.decode(f[4]), f[5], Integer.parseInt(f[6]), Instant.parse(f[7]), f[8].isEmpty() ? null : Instant.parse(f[8]));
                                store.participations.put(item.id(), item);
                                store.nextParticipationId = Math.max(store.nextParticipationId, item.id() + 1);
                            }
                            case "C" -> store.cancellations.put(f[1], Instant.parse(f[2]));
                            default -> throw new IOException("未知志愿记录类型：" + f[0]);
                        }
                    }
                }
            }
            return store;
        }

        long create(String title, String description, LocalDate date, double hours, String reward, Session operator, int capacity) throws IOException {
            validate("服务项目", title, 120, true);
            validate("项目说明", description, 2000, false);
            if (date.isBefore(LocalDate.now(CAMPUS_ZONE))) throw new IllegalArgumentException("服务日期不能早于今天。");
            if (!Double.isFinite(hours) || hours <= 0 || hours > 1000) throw new IllegalArgumentException("志愿时长必须在 0–1000 小时之间。");
            if (capacity < 1 || capacity > 10000) throw new IllegalArgumentException("项目人数必须在 1–10000 人之间。");
            String savedReward = reward.isBlank() ? "NONE" : reward.strip();
            validate("自定义奖励", savedReward, 120, false);
            VolunteerTask task = new VolunteerTask(nextTaskId++, title.strip(), description.strip(), date, hours, savedReward, operator.name(), operator.hash(), capacity, Instant.now());
            tasks.put(task.id(), task);
            save();
            return task.id();
        }

        synchronized Participation signup(long taskId, Session student) throws IOException {
            VolunteerTask task = requireTask(taskId);
            if (task.isPast()) throw new IllegalStateException("该项目已结束，不能报名。");
            if (findMyParticipation(taskId, student.hash()) != null) throw new IllegalStateException("你已报名或加入该项目候补，不能重复报名。");
            boolean waitlist = confirmedCount(taskId) >= task.capacity();
            int position = waitlist ? participations.values().stream().filter(item -> item.taskId() == taskId && item.status().equals("WAITLIST")).mapToInt(Participation::position).max().orElse(0) + 1 : 0;
            Participation item = new Participation(nextParticipationId++, taskId, student.hash(), student.name(), waitlist ? "WAITLIST" : "CONFIRMED", position, Instant.now(), null);
            participations.put(item.id(), item);
            save();
            return item;
        }

        synchronized void cancel(long taskId, Session student) throws IOException {
            Participation item = findMyParticipation(taskId, student.hash());
            if (item == null || !item.active()) throw new IllegalStateException("你尚未报名该项目。");
            if (item.status().equals("CONFIRMED")) {
                Instant last = cancellations.get(student.hash());
                if (last != null && last.plus(180, ChronoUnit.DAYS).isAfter(Instant.now())) throw new IllegalStateException("每 180 天只能取消一次正式参与，请稍后再试。");
                cancellations.put(student.hash(), Instant.now());
            }
            participations.put(item.id(), item.withStatus("CANCELLED", Instant.now()));
            promoteNextWaitlist(taskId);
            save();
        }

        List<Participation> participants(long taskId, String teacherHash) {
            requireOwnTask(taskId, teacherHash);
            return participations.values().stream().filter(item -> item.taskId() == taskId && item.active()).sorted(Comparator.comparing((Participation item) -> !item.status().equals("CONFIRMED")).thenComparing(Participation::createdAt).thenComparing(Participation::id)).toList();
        }

        synchronized void removeParticipant(long participationId, String teacherHash) throws IOException {
            Participation item = participations.get(participationId);
            if (item == null || !item.active()) throw new IllegalStateException("未找到该报名记录。");
            requireOwnTask(item.taskId(), teacherHash);
            participations.put(item.id(), item.withStatus("CANCELLED", Instant.now()));
            promoteNextWaitlist(item.taskId());
            save();
        }

        void delete(long taskId, Session operator) throws IOException {
            VolunteerTask task = requireTask(taskId);
            boolean developer = volunteerMaintainers.contains(NameNormalizer.normalize(operator.name()));
            if (!developer && !task.authorHash().equals(operator.hash())) throw new IllegalStateException("你只能删除自己创建的志愿项目，指定维护人员可执行维护。");
            tasks.remove(taskId);
            participations.values().removeIf(item -> item.taskId() == taskId);
            save();
        }

        long confirmedCount(long taskId) {
            return participations.values().stream().filter(item -> item.taskId() == taskId && item.status().equals("CONFIRMED")).count();
        }

        List<VolunteerTask> list() {
            return tasks.values().stream().sorted(Comparator.comparing(VolunteerTask::isPast).thenComparing(VolunteerTask::serviceDate).thenComparing(VolunteerTask::id, Comparator.reverseOrder())).toList();
        }

        private Participation findMyParticipation(long taskId, String studentHash) {
            return participations.values().stream().filter(item -> item.taskId() == taskId && item.studentHash().equals(studentHash)).findFirst().orElse(null);
        }

        private VolunteerTask requireTask(long taskId) {
            VolunteerTask task = tasks.get(taskId);
            if (task == null) throw new IllegalArgumentException("未找到志愿项目。");
            return task;
        }

        private void requireOwnTask(long taskId, String teacherHash) {
            if (!requireTask(taskId).authorHash().equals(teacherHash)) throw new IllegalStateException("你只能管理本人项目的报名名单。");
        }

        private void promoteNextWaitlist(long taskId) {
            participations.values().stream().filter(item -> item.taskId() == taskId && item.status().equals("WAITLIST")).min(Comparator.comparing(Participation::position).thenComparing(Participation::createdAt).thenComparing(Participation::id)).ifPresent(item -> participations.put(item.id(), item.withStatus("CONFIRMED", item.cancelledAt())));
        }

        private void save() throws IOException {
            Files.createDirectories(file.toAbsolutePath().getParent());
            Path temp = file.resolveSibling(file.getFileName() + ".tmp");
            try (BufferedWriter writer = Files.newBufferedWriter(temp, StandardCharsets.UTF_8)) {
                for (VolunteerTask task : tasks.values()) writeLine(writer, "T", Long.toString(task.id()), Tsv.encode(task.title()), Tsv.encode(task.description()), task.serviceDate().toString(), Double.toString(task.durationHours()), Tsv.encode(task.reward()), Tsv.encode(task.authorName()), task.authorHash(), Integer.toString(task.capacity()), task.createdAt().toString());
                for (Participation item : participations.values()) writeLine(writer, "P", Long.toString(item.id()), Long.toString(item.taskId()), item.studentHash(), Tsv.encode(item.studentName()), item.status(), Integer.toString(item.position()), item.createdAt().toString(), item.cancelledAt() == null ? "" : item.cancelledAt().toString());
                for (Map.Entry<String, Instant> entry : cancellations.entrySet()) writeLine(writer, "C", entry.getKey(), entry.getValue().toString());
            }
            moveIntoPlace(temp, file);
        }
    }

    private record ForumPost(long id, String authorHash, String authorName, String content,
                              boolean pinned, Instant pinnedAt, Instant createdAt) {
        ForumPost withPinned(boolean newPinned, Instant time) { return new ForumPost(id, authorHash, authorName, content, newPinned, time, createdAt); }
    }

    private static final class ForumStore {
        private final Path file;
        private final Map<Long, ForumPost> posts = new LinkedHashMap<>();
        private long nextId = 1;

        private ForumStore(Path file) { this.file = file; }

        static ForumStore load(Path file) throws IOException {
            ForumStore store = new ForumStore(file);
            if (Files.exists(file)) {
                try (BufferedReader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        if (line.isBlank()) continue;
                        String[] f = line.split("\\t", -1);
                        if (f.length != 7) throw new IOException("论坛记录字段数量不正确");
                        ForumPost post = new ForumPost(Long.parseLong(f[0]), f[1], Tsv.decode(f[2]), Tsv.decode(f[3]), Boolean.parseBoolean(f[4]), f[5].isEmpty() ? null : Instant.parse(f[5]), Instant.parse(f[6]));
                        store.posts.put(post.id(), post);
                        store.nextId = Math.max(store.nextId, post.id() + 1);
                    }
                }
            }
            return store;
        }

        ForumPost create(String authorHash, String authorName, String content) throws IOException {
            ForumPost post = new ForumPost(nextId++, authorHash, authorName, content, false, null, Instant.now());
            posts.put(post.id(), post);
            save();
            return post;
        }

        void setPinned(long id, String operatorName, boolean pinned) throws IOException {
            if (!isPinOperator(operatorName)) throw new IllegalStateException("仅指定维护人员可以置顶或取消置顶。");
            ForumPost post = posts.get(id);
            if (post == null) throw new IllegalArgumentException("未找到该帖子。");
            posts.put(id, post.withPinned(pinned, pinned ? Instant.now() : null));
            save();
        }

        List<ForumPost> list() {
            return posts.values().stream().sorted(Comparator.comparing(ForumPost::pinned, Comparator.reverseOrder()).thenComparing(ForumPost::pinnedAt, Comparator.nullsLast(Comparator.reverseOrder())).thenComparing(ForumPost::createdAt, Comparator.reverseOrder()).thenComparing(ForumPost::id, Comparator.reverseOrder())).toList();
        }

        private void save() throws IOException {
            Files.createDirectories(file.toAbsolutePath().getParent());
            Path temp = file.resolveSibling(file.getFileName() + ".tmp");
            try (BufferedWriter writer = Files.newBufferedWriter(temp, StandardCharsets.UTF_8)) {
                for (ForumPost post : posts.values()) writeLine(writer, Long.toString(post.id()), post.authorHash(), Tsv.encode(post.authorName()), Tsv.encode(post.content()), Boolean.toString(post.pinned()), post.pinnedAt() == null ? "" : post.pinnedAt().toString(), post.createdAt().toString());
            }
            moveIntoPlace(temp, file);
        }
    }

    private static void writeLine(BufferedWriter writer, String... fields) throws IOException {
        writer.write(String.join("\t", fields));
        writer.newLine();
    }

    private static void moveIntoPlace(Path temp, Path file) throws IOException {
        try {
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException ex) {
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static final class Tsv {
        static String encode(String text) { return Base64.getEncoder().encodeToString(text.getBytes(StandardCharsets.UTF_8)); }
        static String decode(String text) { return new String(Base64.getDecoder().decode(text), StandardCharsets.UTF_8); }
    }
}
