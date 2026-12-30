/*
 * Decompiled with CFR 0.152.
 *
 * Could not load the following classes:
 *  com.fasterxml.jackson.databind.JsonNode
 *  com.fasterxml.jackson.databind.ObjectMapper
 *  jakarta.annotation.PreDestroy
 *  org.springframework.beans.factory.annotation.Value
 *  org.springframework.http.HttpStatus
 *  org.springframework.jdbc.core.JdbcTemplate
 *  org.springframework.stereotype.Service
 *  org.springframework.web.multipart.MultipartFile
 */
package campus.melody.service;

import campus.melody.web.BusinessException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PreDestroy;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.CopyOption;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.OpenOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.FileAttribute;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Service
public class MediaStorageService {
    public static final long FORUM_IMAGE_LIMIT = 0x200000L;
    public static final long AVATAR_IMAGE_LIMIT = 0x100000L;
    public static final long VIDEO_LIMIT = 0x6400000L;
    public static final double VIDEO_DURATION_LIMIT_SECONDS = 600.0;
    private static final int AVATAR_MAX_DIMENSION = 256;
    private static final int FORUM_IMAGE_MAX_DIMENSION = 1600;
    private static final long IMAGE_PIXEL_LIMIT = 40000000L;
    private static final Set<String> VIDEO_EXTENSIONS = Set.of("mp4", "mov", "webm", "mkv");
    private static final Pattern SAFE_FILE_NAME = Pattern.compile("[a-f0-9-]{36}\\.(jpg|png|gif|webp|mp4|mov|webm|mkv)");
    private static final Path UPLOAD_ROOT = Path.of("data", "uploads").toAbsolutePath().normalize();
    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;
    private final String ffmpegPath;
    private final String ffprobePath;
    private final ExecutorService processOutputReader = Executors.newCachedThreadPool(runnable -> {
        Thread thread = new Thread(runnable, "campus-media-output");
        thread.setDaemon(true);
        return thread;
    });

    public MediaStorageService(JdbcTemplate jdbcTemplate, ObjectMapper objectMapper, @Value(value="${campus.media.ffmpeg-path:ffmpeg}") String string, @Value(value="${campus.media.ffprobe-path:ffprobe}") String string2) {
        this.jdbc = jdbcTemplate;
        this.mapper = objectMapper;
        this.ffmpegPath = string;
        this.ffprobePath = string2;
    }

    public StoredMedia storeForumImage(MultipartFile multipartFile) {
        return this.storeImage(multipartFile, "forum", 0x200000L, 1600, "Forum images are limited to 2M / \u8bba\u575b\u56fe\u7247\u4e0d\u80fd\u8d85\u8fc7 2M");
    }

    public StoredMedia storeCafeteriaImage(MultipartFile multipartFile) {
        return this.storeImage(multipartFile, "cafeteria", 0x200000L, 1600,
                "Cafeteria images are limited to 2M / 食堂图片不能超过 2M");
    }

    public void discardCafeteriaMedia(String fileName) {
        this.delete("cafeteria", fileName);
    }

    public StoredMedia storeForumVideo(MultipartFile multipartFile) {
        StoredMedia storedMedia;
        if (multipartFile == null || multipartFile.isEmpty()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Choose a non-empty video / \u8bf7\u9009\u62e9\u975e\u7a7a\u89c6\u9891");
        }
        if (multipartFile.getSize() > 0x6400000L) {
            throw MediaStorageService.videoTooLarge();
        }
        Path path = UPLOAD_ROOT.resolve("video").normalize();
        Path path2 = null;
        try {
            JsonNode jsonNode;
            Files.createDirectories(path, new FileAttribute[0]);
            path2 = Files.createTempFile(path, ".upload-", ".video", new FileAttribute[0]);
            multipartFile.transferTo(path2);
            if (Files.size(path2) == 0L || Files.size(path2) > 0x6400000L) {
                throw MediaStorageService.videoTooLarge();
            }
            JsonNode jsonNode2 = this.probe(path2);
            double d = MediaStorageService.duration(jsonNode2, jsonNode = MediaStorageService.firstVideoStream(jsonNode2));
            if (!Double.isFinite(d) || d <= 0.0 || d > 600.0) {
                throw new BusinessException(HttpStatus.BAD_REQUEST, "Videos are limited to 10 minutes / \u89c6\u9891\u65f6\u957f\u4e0d\u80fd\u8d85\u8fc7 10 \u5206\u949f");
            }
            String string = MediaStorageService.videoExtension(jsonNode2, multipartFile.getOriginalFilename());
            String string2 = UUID.randomUUID() + "." + string;
            Path path3 = path.resolve(string2).normalize();
            MediaStorageService.moveIntoPlace(path2, path3);
            path2 = null;
            storedMedia = new StoredMedia(string2, MediaStorageService.videoMime(string));
        }
        catch (IOException iOException) {
            try {
                throw new BusinessException(HttpStatus.INTERNAL_SERVER_ERROR, "Could not save the video / \u89c6\u9891\u6682\u65f6\u65e0\u6cd5\u4fdd\u5b58\uff0c\u8bf7\u7a0d\u540e\u91cd\u8bd5");
            }
            catch (Throwable throwable) {
                MediaStorageService.deleteTemporary(path2);
                throw throwable;
            }
        }
        MediaStorageService.deleteTemporary(path2);
        return storedMedia;
    }

    public String updateAvatar(String string2, MultipartFile multipartFile) {
        StoredMedia storedMedia = this.storeImage(multipartFile, "avatar", 0x100000L, 256, "Avatar images are limited to 1M / \u5934\u50cf\u4e0d\u80fd\u8d85\u8fc7 1M");
        List list = this.jdbc.query("SELECT file_name FROM user_avatars WHERE student_hash = ?", (resultSet, n) -> resultSet.getString(1), new Object[]{string2});
        this.jdbc.update("MERGE INTO user_avatars (student_hash, file_name, mime, updated_at) KEY(student_hash) VALUES (?, ?, ?, ?)", new Object[]{string2, storedMedia.fileName(), storedMedia.mime(), Timestamp.from(Instant.now())});
        list.stream().filter(string -> !string.equals(storedMedia.fileName())).forEach(string -> this.delete("avatar", (String)string));
        return this.avatarUrl(string2);
    }

    public void discardForumMedia(String string) {
        if (string == null) {
            return;
        }
        String string2 = string.substring(string.lastIndexOf(46) + 1).toLowerCase(Locale.ROOT);
        if (VIDEO_EXTENSIONS.contains(string2)) {
            this.delete("video", string);
        } else {
            this.delete("forum", string);
        }
    }

    public String avatarUrl(String string) {
        if (string == null || string.isBlank()) {
            return null;
        }
        List list = this.jdbc.query("SELECT file_name FROM user_avatars WHERE student_hash = ?", (resultSet, n) -> resultSet.getString(1), new Object[]{string});
        return list.isEmpty() ? null : "/api/media/avatar/" + (String)list.get(0);
    }

    public MediaContent load(String string, String string2) {
        boolean bl = string.equals("forum") || string.equals("avatar") || string.equals("cafeteria");
        boolean bl2 = string.equals("video");
        String string3 = string2.substring(string2.lastIndexOf(46) + 1).toLowerCase(Locale.ROOT);
        if (!bl && !bl2 || !SAFE_FILE_NAME.matcher(string2).matches() || bl2 && !VIDEO_EXTENSIONS.contains(string3) || bl && VIDEO_EXTENSIONS.contains(string3)) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "Media not found / \u5a92\u4f53\u6587\u4ef6\u4e0d\u5b58\u5728");
        }
        Path path = UPLOAD_ROOT.resolve(string).resolve(string2).normalize();
        if (!path.startsWith(UPLOAD_ROOT.resolve(string)) || !Files.isRegularFile(path, new LinkOption[0])) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "Media not found / \u5a92\u4f53\u6587\u4ef6\u4e0d\u5b58\u5728");
        }
        try {
            String string4 = switch (string3) {
                case "jpg" -> "image/jpeg";
                case "png" -> "image/png";
                case "gif" -> "image/gif";
                case "webp" -> "image/webp";
                default -> MediaStorageService.videoMime(string3);
            };
            return new MediaContent(path, string4, Files.size(path));
        }
        catch (IOException iOException) {
            throw new BusinessException(HttpStatus.INTERNAL_SERVER_ERROR, "Could not read the media / \u5a92\u4f53\u6587\u4ef6\u6682\u65f6\u65e0\u6cd5\u8bfb\u53d6");
        }
    }

    private static String videoExtension(JsonNode jsonNode, String string) {
        String string2;
        String string3 = jsonNode.path("format").path("format_name").asText("").toLowerCase(Locale.ROOT);
        String string4 = string2 = string == null ? "" : string.toLowerCase(Locale.ROOT);
        if (string3.contains("mp4") || string3.contains("mov")) {
            return string2.endsWith(".mov") ? "mov" : "mp4";
        }
        if (string3.contains("webm") && string2.endsWith(".webm")) {
            return "webm";
        }
        if (string3.contains("matroska")) {
            return "mkv";
        }
        throw new BusinessException(HttpStatus.BAD_REQUEST, "Use MP4, MOV, WebM or MKV video / \u8bf7\u4e0a\u4f20 MP4\u3001MOV\u3001WebM \u6216 MKV \u89c6\u9891");
    }

    private static String videoMime(String string) {
        return switch (string) {
            case "mp4" -> "video/mp4";
            case "mov" -> "video/quicktime";
            case "webm" -> "video/webm";
            case "mkv" -> "video/x-matroska";
            default -> throw new BusinessException(HttpStatus.BAD_REQUEST, "Unsupported video format / \u4e0d\u652f\u6301\u7684\u89c6\u9891\u683c\u5f0f");
        };
    }

    private StoredMedia storeImage(MultipartFile multipartFile, String string, long l, int n, String string2) {
        StoredMedia storedMedia;
        if (multipartFile == null || multipartFile.isEmpty()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Choose a non-empty image / \u8bf7\u9009\u62e9\u975e\u7a7a\u56fe\u7247");
        }
        if (multipartFile.getSize() > l) {
            throw new BusinessException(HttpStatus.PAYLOAD_TOO_LARGE, string2);
        }
        Path path = UPLOAD_ROOT.resolve(string).normalize();
        Path path2 = null;
        Path path3 = null;
        Path path4 = null;
        try {
            Files.createDirectories(path, new FileAttribute[0]);
            path2 = Files.createTempFile(path, ".upload-", ".image", new FileAttribute[0]);
            multipartFile.transferTo(path2);
            long l2 = Files.size(path2);
            if (l2 == 0L || l2 > l) {
                throw new BusinessException(HttpStatus.PAYLOAD_TOO_LARGE, string2);
            }
            ImageType.detect(path2);
            JsonNode jsonNode = this.probe(path2);
            JsonNode jsonNode2 = MediaStorageService.firstVideoStream(jsonNode);
            long l3 = jsonNode2.path("width").asLong();
            long l4 = jsonNode2.path("height").asLong();
            if (l3 <= 0L || l4 <= 0L || l3 > 30000L || l4 > 30000L || l3 * l4 > 40000000L) {
                throw new BusinessException(HttpStatus.BAD_REQUEST, "Image dimensions are too large / \u56fe\u7247\u50cf\u7d20\u5c3a\u5bf8\u8fc7\u5927\uff0c\u8bf7\u7f29\u5c0f\u540e\u91cd\u8bd5");
            }
            String string3 = jsonNode2.path("pix_fmt").asText("");
            boolean bl = string3.contains("a") || string3.equals("pal8");
            String string4 = bl ? "png" : "jpg";
            String string5 = bl ? "image/png" : "image/jpeg";
            String string6 = UUID.randomUUID() + "." + string4;
            path3 = path.resolve(".render-" + UUID.randomUUID() + "." + string4).normalize();
            path4 = path.resolve(string6).normalize();
            ArrayList<String> arrayList = new ArrayList<String>(List.of(this.ffmpegPath, "-hide_banner", "-loglevel", "error", "-nostdin", "-y", "-i", path2.toString(), "-map", "0:v:0", "-frames:v", "1", "-an", "-sn", "-dn", "-vf", "scale=w='min(iw," + n + ")':h='min(ih," + n + ")':force_original_aspect_ratio=decrease:force_divisible_by=2"));
            if (string4.equals("png")) {
                arrayList.addAll(List.of("-c:v", "png", "-compression_level", "9"));
            } else {
                arrayList.addAll(List.of("-c:v", "mjpeg", "-q:v", "3"));
            }
            arrayList.add(path3.toString());
            this.run(arrayList, 60L, TimeUnit.SECONDS, "The image could not be compressed / \u56fe\u7247\u538b\u7f29\u5931\u8d25\uff0c\u8bf7\u66f4\u6362\u56fe\u7247\u540e\u91cd\u8bd5");
            JsonNode jsonNode3 = MediaStorageService.firstVideoStream(this.probe(path3));
            if (jsonNode3.path("width").asInt() <= 0 || jsonNode3.path("height").asInt() <= 0 || jsonNode3.path("width").asInt() > n || jsonNode3.path("height").asInt() > n) {
                throw new BusinessException(HttpStatus.INTERNAL_SERVER_ERROR, "The compressed image has invalid dimensions / \u538b\u7f29\u540e\u7684\u56fe\u7247\u5c3a\u5bf8\u5f02\u5e38");
            }
            MediaStorageService.moveIntoPlace(path3, path4);
            storedMedia = new StoredMedia(string6, string5);
        }
        catch (IOException iOException) {
            try {
                throw new BusinessException(HttpStatus.INTERNAL_SERVER_ERROR, "Could not save the image / \u56fe\u7247\u6682\u65f6\u65e0\u6cd5\u4fdd\u5b58\uff0c\u8bf7\u7a0d\u540e\u91cd\u8bd5");
            }
            catch (Throwable throwable) {
                MediaStorageService.deleteTemporary(path2);
                MediaStorageService.deleteTemporary(path3);
                throw throwable;
            }
        }
        MediaStorageService.deleteTemporary(path2);
        MediaStorageService.deleteTemporary(path3);
        return storedMedia;
    }

    private JsonNode probe(Path path) {
        String string = this.run(List.of(this.ffprobePath, "-v", "error", "-show_entries", "stream=codec_type,codec_name,width,height,duration,pix_fmt:format=duration,format_name", "-of", "json", path.toString()), 30L, TimeUnit.SECONDS, "The file is not a valid supported media file / \u6587\u4ef6\u4e0d\u662f\u6709\u6548\u7684\u53d7\u652f\u6301\u5a92\u4f53\u683c\u5f0f");
        try {
            return this.mapper.readTree(string);
        }
        catch (Exception exception) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Could not inspect the uploaded media / \u65e0\u6cd5\u8bc6\u522b\u4e0a\u4f20\u7684\u5a92\u4f53\u6587\u4ef6");
        }
    }

    private static JsonNode firstVideoStream(JsonNode jsonNode) {
        for (JsonNode jsonNode2 : jsonNode.path("streams")) {
            if (!"video".equals(jsonNode2.path("codec_type").asText())) continue;
            return jsonNode2;
        }
        throw new BusinessException(HttpStatus.BAD_REQUEST, "No image or video stream was found / \u672a\u627e\u5230\u6709\u6548\u7684\u56fe\u7247\u6216\u89c6\u9891\u753b\u9762");
    }

    private static double duration(JsonNode jsonNode, JsonNode jsonNode2) {
        String string = jsonNode.path("format").path("duration").asText("");
        if (string.isBlank() || string.equals("N/A")) {
            string = jsonNode2.path("duration").asText("");
        }
        try {
            return Double.parseDouble(string);
        }
        catch (NumberFormatException numberFormatException) {
            return Double.NaN;
        }
    }

    private String run(List<String> list, long l, TimeUnit timeUnit, String string) {
        Process process;
        try {
            process = new ProcessBuilder(list).redirectErrorStream(true).start();
        }
        catch (IOException iOException) {
            throw new BusinessException(HttpStatus.SERVICE_UNAVAILABLE, "Media processing is unavailable. Please contact the administrator. / \u5a92\u4f53\u5904\u7406\u7ec4\u4ef6\u4e0d\u53ef\u7528\uff0c\u8bf7\u8054\u7cfb\u7ba1\u7406\u5458");
        }
        Future<String> future = this.processOutputReader.submit(() -> new String(process.getInputStream().readNBytes(65537), StandardCharsets.UTF_8));
        try {
            if (!process.waitFor(l, timeUnit)) {
                process.destroyForcibly();
                process.waitFor(10L, TimeUnit.SECONDS);
                throw new BusinessException(HttpStatus.REQUEST_TIMEOUT, "Media processing timed out. Please try a smaller file. / \u5a92\u4f53\u5904\u7406\u8d85\u65f6\uff0c\u8bf7\u5c1d\u8bd5\u66f4\u5c0f\u7684\u6587\u4ef6");
            }
            String string2 = future.get(10L, TimeUnit.SECONDS);
            if (process.exitValue() != 0) {
                throw new BusinessException(HttpStatus.BAD_REQUEST, string);
            }
            String string3 = string2;
            return string3;
        }
        catch (BusinessException businessException) {
            throw businessException;
        }
        catch (Exception exception) {
            process.destroyForcibly();
            throw new BusinessException(HttpStatus.INTERNAL_SERVER_ERROR, "Media processing failed / \u5a92\u4f53\u5904\u7406\u5931\u8d25\uff0c\u8bf7\u7a0d\u540e\u91cd\u8bd5");
        }
        finally {
            future.cancel(true);
        }
    }

    private static void moveIntoPlace(Path path, Path path2) throws IOException {
        try {
            Files.move(path, path2, StandardCopyOption.ATOMIC_MOVE);
        }
        catch (AtomicMoveNotSupportedException atomicMoveNotSupportedException) {
            Files.move(path, path2, new CopyOption[0]);
        }
    }

    private void delete(String string, String string2) {
        if (string2 == null || !SAFE_FILE_NAME.matcher(string2).matches()) {
            return;
        }
        try {
            Files.deleteIfExists(UPLOAD_ROOT.resolve(string).resolve(string2).normalize());
        }
        catch (IOException iOException) {
            // empty catch block
        }
    }

    private static void deleteTemporary(Path path) {
        if (path == null) {
            return;
        }
        try {
            Files.deleteIfExists(path);
        }
        catch (IOException iOException) {
            // empty catch block
        }
    }

    private static BusinessException videoTooLarge() {
        return new BusinessException(HttpStatus.PAYLOAD_TOO_LARGE, "Videos are limited to 100M / \u89c6\u9891\u4e0d\u80fd\u8d85\u8fc7 100M");
    }

    @PreDestroy
    void shutdown() {
        this.processOutputReader.shutdownNow();
    }

    public record StoredMedia(String fileName, String mime) {
    }

    public record MediaContent(Path path, String mime, long size) {
    }

    private static enum ImageType {
        JPEG,
        PNG,
        GIF,
        WEBP;


        static ImageType detect(Path path) throws IOException {
            byte[] byArray;
            try (InputStream inputStream = Files.newInputStream(path, new OpenOption[0]);){
                byArray = inputStream.readNBytes(16);
            }
            if (ImageType.startsWith(byArray, 0, 255, 216, 255)) {
                return JPEG;
            }
            if (ImageType.startsWith(byArray, 0, 137, 80, 78, 71, 13, 10, 26, 10)) {
                return PNG;
            }
            if (ImageType.ascii(byArray, 0, "GIF87a") || ImageType.ascii(byArray, 0, "GIF89a")) {
                return GIF;
            }
            if (ImageType.ascii(byArray, 0, "RIFF") && ImageType.ascii(byArray, 8, "WEBP")) {
                return WEBP;
            }
            throw new BusinessException(HttpStatus.BAD_REQUEST, "The file is not a valid JPG, PNG, GIF or WebP image / \u6587\u4ef6\u4e0d\u662f\u6709\u6548\u7684 JPG\u3001PNG\u3001GIF \u6216 WebP \u56fe\u7247");
        }

        private static boolean startsWith(byte[] byArray, int n, int ... nArray) {
            if (byArray.length < n + nArray.length) {
                return false;
            }
            for (int i = 0; i < nArray.length; ++i) {
                if ((byArray[n + i] & 0xFF) == nArray[i]) continue;
                return false;
            }
            return true;
        }

        private static boolean ascii(byte[] byArray, int n, String string) {
            if (byArray.length < n + string.length()) {
                return false;
            }
            for (int i = 0; i < string.length(); ++i) {
                if ((byArray[n + i] & 0xFF) == string.charAt(i)) continue;
                return false;
            }
            return true;
        }
    }
}
