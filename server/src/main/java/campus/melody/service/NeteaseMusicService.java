/*
 * Decompiled with CFR 0.152.
 *
 * Could not load the following classes:
 *  com.fasterxml.jackson.databind.JsonNode
 *  com.fasterxml.jackson.databind.ObjectMapper
 *  org.springframework.beans.factory.annotation.Value
 *  org.springframework.http.HttpStatus
 *  org.springframework.stereotype.Service
 */
package campus.melody.service;

import campus.melody.web.BusinessException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.StringJoiner;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class NeteaseMusicService {
    private static final String NETEASE_ROOT = "https://music.163.com";
    private static final Pattern LRC_TIME = Pattern.compile("\\[(\\d{1,2}):(\\d{2})(?:[.:](\\d{1,3}))?\\]");
    private final String apiRoot;
    private final HttpClient http;
    private final ObjectMapper objectMapper;

    public NeteaseMusicService(ObjectMapper objectMapper, @Value(value="${netease.api-root:http://127.0.0.1:7300}") String string) {
        this.objectMapper = objectMapper;
        this.apiRoot = string.replaceAll("/+$", "");
        this.http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5L)).followRedirects(HttpClient.Redirect.NORMAL).build();
    }

    public List<Track> search(String string) {
        String string2 = URLEncoder.encode(string.strip(), StandardCharsets.UTF_8);
        JsonNode jsonNode = this.get(this.apiRoot + "/cloudsearch?keywords=" + string2 + "&type=1&offset=0&limit=8").path("result").path("songs");
        ArrayList<Track> arrayList = new ArrayList<Track>();
        if (!jsonNode.isArray()) {
            return arrayList;
        }
        for (JsonNode jsonNode2 : jsonNode) {
            Track track = this.trackFromSearch(jsonNode2);
            if (track == null) continue;
            arrayList.add(track);
        }
        return arrayList;
    }

    public Track track(long l) {
        JsonNode jsonNode = this.get(this.apiRoot + "/song/detail?ids=" + l).path("songs");
        if (!jsonNode.isArray() || jsonNode.isEmpty()) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "Song not found on NetEase Cloud Music / \u672a\u5728\u7f51\u6613\u4e91\u97f3\u4e50\u627e\u5230\u8fd9\u9996\u6b4c\u66f2");
        }
        Track track = this.trackFromDetail(jsonNode.get(0));
        if (track == null) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "Song not found on NetEase Cloud Music / \u672a\u5728\u7f51\u6613\u4e91\u97f3\u4e50\u627e\u5230\u8fd9\u9996\u6b4c\u66f2");
        }
        return track;
    }

    public PlayUrl playUrl(long l) {
        return this.playUrl(l, "");
    }

    public PlayUrl playUrl(long l, String string) {
        String string2;
        JsonNode jsonNode = string == null || string.isBlank() ? this.get(this.apiRoot + "/song/url/v1?id=" + l + "&level=standard&noCookie=true&unblock=false").path("data") : this.post("/song/url/v1", Map.of("id", l, "level", "standard", "cookie", string, "noCookie", true, "unblock", false)).path("data");
        JsonNode jsonNode2 = jsonNode.isArray() && !jsonNode.isEmpty() ? jsonNode.get(0) : null;
        String string3 = string2 = jsonNode2 == null ? null : jsonNode2.path("url").asText(null);
        if (string2 == null || string2.isBlank()) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "This song is unavailable with the current NetEase authorization. Open NetEase for access requirements. / \u5f53\u524d\u7f51\u6613\u4e91\u6388\u6743\u65e0\u6cd5\u64ad\u653e\u6b64\u6b4c\u66f2\uff0c\u8bf7\u524d\u5f80\u7f51\u6613\u4e91\u67e5\u770b\u6536\u542c\u6761\u4ef6");
        }
        boolean bl = jsonNode2.has("freeTrialInfo") && !jsonNode2.path("freeTrialInfo").isNull();
        return new PlayUrl(l, this.secureAudioUrl(string2), jsonNode2.path("time").asLong(0L), jsonNode2.path("expi").asInt(0), bl);
    }

    public Lyrics lyrics(long l) {
        JsonNode jsonNode = this.get(this.apiRoot + "/lyric?id=" + l);
        List<LyricLine> list = this.parseLrc(jsonNode.path("lrc").path("lyric").asText(""));
        if (list.isEmpty()) {
            return new Lyrics(l, List.of());
        }
        LinkedHashMap<Long, String> linkedHashMap = new LinkedHashMap<Long, String>();
        for (LyricLine lyricLine2 : this.parseLrc(jsonNode.path("tlyric").path("lyric").asText(""))) {
            linkedHashMap.putIfAbsent(lyricLine2.timeMs(), lyricLine2.text());
        }
        List<LyricLine> list2 = list.stream().map(lyricLine -> new LyricLine(lyricLine.timeMs(), lyricLine.text(), (String)linkedHashMap.get(lyricLine.timeMs()))).toList();
        return new Lyrics(l, list2);
    }

    public QrLogin createQrLogin() {
        long l = System.currentTimeMillis();
        String string = this.get(this.apiRoot + "/login/qr/key?timestamp=" + l).path("data").path("unikey").asText("").strip();
        if (string.isEmpty() || string.length() > 200) {
            throw new BusinessException(HttpStatus.BAD_GATEWAY, "Could not create a NetEase QR login / \u6682\u65f6\u65e0\u6cd5\u521b\u5efa\u7f51\u6613\u4e91\u626b\u7801\u767b\u5f55");
        }
        Object object = this.get(this.apiRoot + "/login/qr/create?key=" + URLEncoder.encode(string, StandardCharsets.UTF_8) + "&qrimg=true&timestamp=" + l + "&ua=pc").path("data").path("qrimg").asText("").strip();
        if (((String)object).isEmpty() || ((String)object).length() > 200000) {
            throw new BusinessException(HttpStatus.BAD_GATEWAY, "Could not create a NetEase QR login / \u6682\u65f6\u65e0\u6cd5\u521b\u5efa\u7f51\u6613\u4e91\u626b\u7801\u767b\u5f55");
        }
        if (!((String)object).startsWith("data:image/")) {
            object = "data:image/png;base64," + (String)object;
        }
        return new QrLogin(string, (String)object);
    }

    public QrStatus checkQrLogin(String string) {
        JsonNode jsonNode = this.get(this.apiRoot + "/login/qr/check?key=" + URLEncoder.encode(string, StandardCharsets.UTF_8) + "&timestamp=" + System.currentTimeMillis() + "&ua=pc");
        int n = jsonNode.path("code").asInt(0);
        if (n != 803) {
            return new QrStatus(n, "", "");
        }
        String string2 = this.sanitizeAccountCookie(jsonNode.path("cookie").asText(""));
        JsonNode jsonNode2 = this.post("/login/status?timestamp=" + System.currentTimeMillis(), Map.of("cookie", string2));
        String string3 = jsonNode2.path("data").path("profile").path("nickname").asText("").strip();
        return new QrStatus(n, string2, string3);
    }

    private List<LyricLine> parseLrc(String string) {
        ArrayList<LyricLine> arrayList = new ArrayList<LyricLine>();
        if (string == null || string.isBlank()) {
            return arrayList;
        }
        for (String string2 : string.split("\\R")) {
            if (arrayList.size() >= 2000) break;
            Matcher matcher = LRC_TIME.matcher(string2);
            ArrayList<Long> arrayList2 = new ArrayList<Long>();
            while (matcher.find()) {
                long l;
                long l2 = Long.parseLong(matcher.group(1));
                long l3 = Long.parseLong(matcher.group(2));
                String string3 = matcher.group(3);
                long l4 = l = string3 == null ? 0L : Long.parseLong(string3);
                if (string3 != null && string3.length() == 1) {
                    l *= 100L;
                }
                if (string3 != null && string3.length() == 2) {
                    l *= 10L;
                }
                if (l3 >= 60L || l >= 1000L) continue;
                arrayList2.add((l2 * 60L + l3) * 1000L + l);
            }
            String string4 = matcher.replaceAll("").strip();
            if (string4.isEmpty() || string4.length() > 2000) continue;
            for (Long l : arrayList2) {
                arrayList.add(new LyricLine(l, string4, null));
            }
        }
        arrayList.sort((lyricLine, lyricLine2) -> Long.compare(lyricLine.timeMs(), lyricLine2.timeMs()));
        return arrayList;
    }

    private String sanitizeAccountCookie(String string3) {
        LinkedHashMap<String, String> linkedHashMap = new LinkedHashMap<String, String>();
        List<String> list = List.of("MUSIC_U", "MUSIC_A", "__csrf", "NMTID", "deviceId", "os", "appver", "channel", "osver");
        for (String string4 : string3.split(";")) {
            int n2 = string4.indexOf(61);
            if (n2 <= 0) continue;
            String string5 = string4.substring(0, n2).strip();
            String string6 = string4.substring(n2 + 1).strip();
            if (!list.contains(string5) || string6.isEmpty() || string6.length() > 8192 || !string6.chars().noneMatch(n -> n < 32 || n == 127)) continue;
            linkedHashMap.put(string5, string6);
        }
        if (!linkedHashMap.containsKey("MUSIC_U")) {
            throw new BusinessException(HttpStatus.BAD_GATEWAY, "NetEase did not return a valid account authorization / \u7f51\u6613\u4e91\u672a\u8fd4\u56de\u6709\u6548\u8d26\u53f7\u6388\u6743");
        }
        StringJoiner stringJoiner = new StringJoiner("; ");
        linkedHashMap.forEach((string, string2) -> stringJoiner.add(string + "=" + string2));
        return stringJoiner.toString();
    }

    private Track trackFromSearch(JsonNode jsonNode) {
        long l = jsonNode.path("id").asLong(0L);
        if (l <= 0L) {
            return null;
        }
        return new Track(l, jsonNode.path("name").asText("").strip(), this.artists(jsonNode.path("ar")), jsonNode.path("al").path("name").asText("").strip(), this.secureImageUrl(jsonNode.path("al").path("picUrl").asText(null)), jsonNode.path("dt").asLong(0L), jsonNode.path("fee").asInt(0));
    }

    private Track trackFromDetail(JsonNode jsonNode) {
        long l = jsonNode.path("id").asLong(0L);
        if (l <= 0L) {
            return null;
        }
        JsonNode jsonNode2 = jsonNode.has("al") ? jsonNode.path("al") : jsonNode.path("album");
        JsonNode jsonNode3 = jsonNode.has("ar") ? jsonNode.path("ar") : jsonNode.path("artists");
        return new Track(l, jsonNode.path("name").asText("").strip(), this.artists(jsonNode3), jsonNode2.path("name").asText("").strip(), this.secureImageUrl(jsonNode2.path("picUrl").asText(null)), jsonNode.path("dt").asLong(jsonNode.path("duration").asLong(0L)), jsonNode.path("fee").asInt(0));
    }

    private String artists(JsonNode jsonNode) {
        StringJoiner stringJoiner = new StringJoiner(" / ");
        if (jsonNode.isArray()) {
            for (JsonNode jsonNode2 : jsonNode) {
                String string = jsonNode2.path("name").asText("").strip();
                if (string.isEmpty()) continue;
                stringJoiner.add(string);
            }
        }
        return stringJoiner.toString();
    }

    private String secureImageUrl(String string) {
        if (string == null || string.isBlank()) {
            return null;
        }
        try {
            URI uRI = URI.create(string.replaceFirst("^http://", "https://"));
            if (!"https".equals(uRI.getScheme()) || uRI.getHost() == null || !uRI.getHost().equals("music.126.net") && !uRI.getHost().endsWith(".music.126.net")) {
                return null;
            }
            return uRI.toString();
        }
        catch (IllegalArgumentException illegalArgumentException) {
            return null;
        }
    }

    private String secureAudioUrl(String string) {
        try {
            URI uRI = URI.create(string.replaceFirst("^http://", "https://"));
            if (!"https".equals(uRI.getScheme()) || uRI.getHost() == null || !uRI.getHost().equals("music.126.net") && !uRI.getHost().endsWith(".music.126.net")) {
                throw new BusinessException(HttpStatus.BAD_GATEWAY, "NetEase returned an invalid audio address / \u7f51\u6613\u4e91\u8fd4\u56de\u4e86\u65e0\u6548\u97f3\u9891\u5730\u5740");
            }
            return uRI.toString();
        }
        catch (IllegalArgumentException illegalArgumentException) {
            throw new BusinessException(HttpStatus.BAD_GATEWAY, "NetEase returned an invalid audio address / \u7f51\u6613\u4e91\u8fd4\u56de\u4e86\u65e0\u6548\u97f3\u9891\u5730\u5740");
        }
    }

    private JsonNode get(String string) {
        try {
            HttpRequest httpRequest = HttpRequest.newBuilder(URI.create(string)).timeout(Duration.ofSeconds(12L)).header("Accept", "application/json").header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/131 Safari/537.36").header("Referer", "https://music.163.com/").GET().build();
            HttpResponse<String> httpResponse = this.http.send(httpRequest, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (httpResponse.statusCode() != 200) {
                throw new BusinessException(HttpStatus.BAD_GATEWAY, "NetEase Music is temporarily unavailable / \u7f51\u6613\u4e91\u97f3\u4e50\u6682\u65f6\u65e0\u6cd5\u8fde\u63a5");
            }
            return this.objectMapper.readTree(httpResponse.body());
        }
        catch (IOException iOException) {
            throw new BusinessException(HttpStatus.BAD_GATEWAY, "NetEase Music is temporarily unavailable / \u7f51\u6613\u4e91\u97f3\u4e50\u6682\u65f6\u65e0\u6cd5\u8fde\u63a5");
        }
        catch (InterruptedException interruptedException) {
            Thread.currentThread().interrupt();
            throw new BusinessException(HttpStatus.GATEWAY_TIMEOUT, "NetEase Music request timed out / \u7f51\u6613\u4e91\u97f3\u4e50\u8bf7\u6c42\u8d85\u65f6");
        }
    }

    private JsonNode post(String string, Object object) {
        try {
            HttpRequest httpRequest = HttpRequest.newBuilder(URI.create(this.apiRoot + string)).timeout(Duration.ofSeconds(12L)).header("Accept", "application/json").header("Content-Type", "application/json").header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/131 Safari/537.36").header("Referer", "https://music.163.com/").POST(HttpRequest.BodyPublishers.ofString(this.objectMapper.writeValueAsString(object), StandardCharsets.UTF_8)).build();
            HttpResponse<String> httpResponse = this.http.send(httpRequest, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (httpResponse.statusCode() != 200) {
                throw new BusinessException(HttpStatus.BAD_GATEWAY, "NetEase Music is temporarily unavailable / \u7f51\u6613\u4e91\u97f3\u4e50\u6682\u65f6\u65e0\u6cd5\u8fde\u63a5");
            }
            return this.objectMapper.readTree(httpResponse.body());
        }
        catch (IOException iOException) {
            throw new BusinessException(HttpStatus.BAD_GATEWAY, "NetEase Music is temporarily unavailable / \u7f51\u6613\u4e91\u97f3\u4e50\u6682\u65f6\u65e0\u6cd5\u8fde\u63a5");
        }
        catch (InterruptedException interruptedException) {
            Thread.currentThread().interrupt();
            throw new BusinessException(HttpStatus.GATEWAY_TIMEOUT, "NetEase Music request timed out / \u7f51\u6613\u4e91\u97f3\u4e50\u8bf7\u6c42\u8d85\u65f6");
        }
    }

    public record Track(long id, String name, String artist, String album, String coverUrl, long durationMs, int fee) {
    }

    public record PlayUrl(long id, String url, long durationMs, int expiresInSeconds, boolean trial) {
    }

    public record Lyrics(long id, List<LyricLine> lines) {
    }

    public record LyricLine(long timeMs, String text, String translation) {
    }

    public record QrLogin(String key, String qrImage) {
    }

    public record QrStatus(int code, String cookie, String nickname) {
    }
}
