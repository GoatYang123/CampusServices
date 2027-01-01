/*
 * Decompiled with CFR 0.152.
 *
 * Could not load the following classes:
 *  com.fasterxml.jackson.databind.ObjectMapper
 *  jakarta.annotation.PostConstruct
 *  org.springframework.dao.DuplicateKeyException
 *  org.springframework.http.HttpStatus
 *  org.springframework.jdbc.core.JdbcTemplate
 *  org.springframework.stereotype.Service
 */
package campus.melody.service;

import campus.melody.repository.ForumRepository;
import campus.melody.repository.OperationLogRepository;
import campus.melody.web.BusinessException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UpdateLogService {
    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;
    private final OperationLogRepository logs;
    private final ForumRepository forumPosts;

    public UpdateLogService(JdbcTemplate jdbcTemplate, ObjectMapper objectMapper,
        OperationLogRepository operationLogRepository, ForumRepository forumPosts) {
        this.jdbc = jdbcTemplate;
        this.mapper = objectMapper;
        this.logs = operationLogRepository;
        this.forumPosts = forumPosts;
    }

    @PostConstruct
    public void seed() {
        this.insertOrUpgradeSeed(this.previousRelease());
        this.insertOrUpgradeSeed(this.currentRelease());
        this.insertOrUpgradeSeed(this.newRelease());
        this.insertOrUpgradeSeed(this.latestRelease());
        this.insertOrUpgradeSeed(this.animationRelease());
        this.insertOrUpgradeSeed(this.bugfixRelease());
        this.insertOrUpgradeSeed(this.releaseExperienceRelease());
        this.insertOrUpgradeSeed(this.volunteerRelease());
        this.insertOrUpgradeSeed(this.appearanceRelease());
        this.insertOrUpgradeSeed(this.genericDistributionRelease());
        this.insertOrUpgradeSeed(this.cafeteriaRelease());
        this.insertOrUpgradeSeed(this.accountRelease());
        this.publishDeveloperRelease(this.accountRelease());
    }

    public PublicRelease latest() {
        return this.query("SELECT payload FROM update_logs ORDER BY release_date DESC, id DESC LIMIT 1").get(0).publicView();
    }

    public List<Release> history() {
        return this.query("SELECT payload FROM update_logs ORDER BY release_date DESC, id DESC LIMIT 100");
    }

    @Transactional
    public Release publish(Release release, String string) {
        Release release2 = this.validate(release);
        try {
            this.insert(release2);
        }
        catch (DuplicateKeyException duplicateKeyException) {
            throw new BusinessException(HttpStatus.CONFLICT, "This version already exists / \u8be5\u7248\u672c\u53f7\u5df2\u5b58\u5728");
        }
        this.logs.add(string, "\u53d1\u5e03\u7f51\u7ad9\u66f4\u65b0\u8bb0\u5f55", release2.version());
        this.publishDeveloperRelease(release2);
        return release2;
    }

    private void publishDeveloperRelease(Release release) {
        if (this.forumPosts.releasePostExists(release.version())) return;
        StringBuilder content = new StringBuilder("版本更新｜")
            .append(release.version()).append('\n')
            .append(release.releaseDate()).append("\n\n");
        for (Item item : release.items()) {
            String block = item.titleEn() + "\n" + item.descriptionEn() + "\n\n"
                + item.titleZh() + "：" + item.descriptionZh() + "\n\n";
            if (content.length() + block.length() > 1900) {
                content.append("…");
                break;
            }
            content.append(block);
        }
        // 版本帖只使用用户日志纯文本，不包含 HTML、脚本或外部网址。
        this.forumPosts.insertReleasePost(release.version(), content.toString().strip());
    }

    private List<Release> query(String string) {
        return this.jdbc.query(string, (resultSet, n) -> this.read(resultSet.getString(1)));
    }

    private Release read(String string) {
        try {
            return (Release)this.mapper.readValue(string, Release.class);
        }
        catch (Exception exception) {
            throw new IllegalStateException("Invalid update history payload", exception);
        }
    }

    private void insertOrUpgradeSeed(Release release) {
        List list = this.jdbc.queryForList("SELECT payload FROM update_logs WHERE version = ?", String.class, new Object[]{release.version()});
        if (list.isEmpty()) {
            this.insert(release);
            return;
        }
        Release release2 = this.read((String)list.get(0));
        if (release2.technicalItems() == null || release2.technicalItems().isEmpty()
                || "1.3.3.1220".equals(release.version()) || "1.3.4.1222".equals(release.version())
                || "1.3.5".equals(release.version()) || "1.3.6".equals(release.version())
                || "1.3.6.1225V2".equals(release.version())) {
            try {
                this.jdbc.update("UPDATE update_logs SET payload = ? WHERE version = ?", new Object[]{this.mapper.writeValueAsString((Object)release), release.version()});
            }
            catch (Exception exception) {
                throw new IllegalStateException("Could not upgrade update history", exception);
            }
        }
    }

    private void insert(Release release) {
        try {
            this.jdbc.update("INSERT INTO update_logs (version, release_date, payload, created_at) VALUES (?, ?, ?, ?)", new Object[]{release.version(), Date.valueOf(release.releaseDate()), this.mapper.writeValueAsString((Object)release), Timestamp.from(Instant.now())});
        }
        catch (DuplicateKeyException duplicateKeyException) {
            throw duplicateKeyException;
        }
        catch (Exception exception) {
            throw new IllegalStateException("Could not save update history", exception);
        }
    }

    private Release validate(Release release) {
        if (release == null || release.version() == null || !release.version().matches("[0-9A-Za-z.-]{1,40}") || release.releaseDate() == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Enter a valid version and release date / \u8bf7\u8f93\u5165\u6709\u6548\u7684\u7248\u672c\u53f7\u548c\u53d1\u5e03\u65e5\u671f");
        }
        List<Item> list = this.validateItems(release.items(), "User-facing", "\u7528\u6237\u8bf4\u660e", false);
        List<Item> list2 = this.validateItems(release.technicalItems(), "Technical", "\u6280\u672f\u65e5\u5fd7", true);
        return new Release(release.version().strip(), release.releaseDate(), list, list2);
    }

    private List<Item> validateItems(List<Item> list, String string, String string2, boolean chineseOnly) {
        if (list == null || list.isEmpty() || list.size() > 30) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, string + " releases need 1\u201330 update items / \u6bcf\u6b21\u66f4\u65b0\u7684" + string2 + "\u9700\u586b\u5199 1\u201330 \u6761\u5185\u5bb9");
        }
        return list.stream().map(item -> {
            if (item == null || this.blank(item.titleZh(), 120) || this.blank(item.descriptionZh(), 2000)
                    || (!chineseOnly && (this.blank(item.titleEn(), 120) || this.blank(item.descriptionEn(), 2000)))) {
                throw new BusinessException(HttpStatus.BAD_REQUEST, "Every " + string.toLowerCase() + " item needs titles and descriptions within the length limits / \u6bcf\u6761" + string2 + "\u90fd\u9700\u586b\u5199\u957f\u5ea6\u5408\u89c4\u7684\u6807\u9898\u548c\u8bf4\u660e");
            }
            // 技术日志只保存中文字段，用户日志继续保存中英双语。
            return chineseOnly
                ? new Item(null, null, item.titleZh().strip(), item.descriptionZh().strip())
                : new Item(item.titleEn().strip(), item.descriptionEn().strip(), item.titleZh().strip(), item.descriptionZh().strip());
        }).toList();
    }

    private boolean blank(String string, int n) {
        return string == null || string.isBlank() || string.length() > n;
    }

    private Release previousRelease() {
        return new Release("1.3.1.1217", LocalDate.of(2026, 12, 17), List.of(new Item("A safer way to sign in", "Student sign-in, registration and GPA access now include a quick human-verification step.", "\u66f4\u5b89\u5168\u7684\u767b\u5f55\u65b9\u5f0f", "\u5b66\u751f\u767b\u5f55\u3001\u6ce8\u518c\u548c GPA \u767b\u5f55\u65b0\u589e\u4eba\u673a\u9a8c\u8bc1\uff0c\u4f7f\u7528\u66f4\u5b89\u5fc3\u3002"), new Item("More welcoming campus conversations", "New posts and reposts are reviewed before publication, with uncertain content passed to a human reviewer.", "\u66f4\u53cb\u597d\u7684\u6821\u56ed\u4ea4\u6d41", "\u65b0\u5e16\u5b50\u548c\u8f6c\u53d1\u4f1a\u5148\u7ecf\u8fc7\u5ba1\u6838\uff0c\u65e0\u6cd5\u786e\u5b9a\u7684\u5185\u5bb9\u5c06\u4ea4\u7531\u4eba\u5de5\u590d\u6838\u3002"), new Item("Student moderators", "Administrators can invite students to help review pending posts and maintain a friendly forum.", "\u5b66\u751f\u5ba1\u6838\u5458", "\u7ba1\u7406\u5458\u53ef\u9080\u8bf7\u5b66\u751f\u534f\u52a9\u5904\u7406\u5f85\u5ba1\u5e16\u5b50\uff0c\u5171\u540c\u7ef4\u62a4\u53cb\u597d\u7684\u8bba\u575b\u73af\u5883\u3002"), new Item("Welcome to Campus Forum", "The student home is now a shared campus forum where students can publish posts and join conversations.", "\u6b22\u8fce\u6765\u5230 Campus \u8bba\u575b", "\u5b66\u751f\u9996\u9875\u5347\u7ea7\u4e3a\u6821\u56ed\u8bba\u575b\uff0c\u767b\u5f55\u540e\u5373\u53ef\u53d1\u5e03\u5e16\u5b50\u3001\u53c2\u4e0e\u4ea4\u6d41\u3002"), new Item("Like, comment and repost", "Appreciate a post, leave a comment, or share it with your own message. Activity is saved for everyone to see.", "\u70b9\u8d5e\u3001\u8bc4\u8bba\u548c\u8f6c\u53d1", "\u652f\u6301\u70b9\u8d5e\u3001\u8bc4\u8bba\u548c\u5e26\u7559\u8a00\u8f6c\u53d1\uff0c\u4e92\u52a8\u5185\u5bb9\u4f1a\u4fdd\u5b58\u5e76\u540c\u6b65\u5c55\u793a\u3002"), new Item("Melody, one tap away", "The complete song-request experience now has its own place in the top navigation.", "\u70b9\u6b4c\u53f0\u4e00\u952e\u76f4\u8fbe", "\u70b9\u6b4c\u53f0\u79fb\u81f3\u9876\u90e8\u83dc\u5355\uff0c\u70b9\u6b4c\u3001\u6295\u7968\u4e0e\u64ad\u653e\u8bb0\u5f55\u90fd\u53ef\u76f4\u63a5\u524d\u5f80\u3002"), new Item("Consistent navigation, everywhere", "Forum and Melody are easier to reach across campus services, with the ICP filing shown on every page.", "\u5168\u7ad9\u7edf\u4e00\u5bfc\u822a", "\u5404\u6821\u56ed\u670d\u52a1\u5747\u53ef\u65b9\u4fbf\u524d\u5f80\u8bba\u575b\u548c\u70b9\u6b4c\u53f0\uff0c\u5907\u6848\u53f7\u4e5f\u5728\u6240\u6709\u9875\u9762\u7edf\u4e00\u663e\u793a\u3002")), List.of(new Item("Server-verified Turnstile", "Cloudflare Turnstile protects student sign-in, registration and GPA sign-in. Tokens are verified server-side before access is granted.", "\u670d\u52a1\u7aef\u6821\u9a8c Turnstile", "\u5b66\u751f\u767b\u5f55\u3001\u6ce8\u518c\u548c GPA \u767b\u5f55\u63a5\u5165 Cloudflare Turnstile\uff0c\u6240\u6709\u4ee4\u724c\u5747\u7531\u670d\u52a1\u7aef\u6821\u9a8c\u540e\u653e\u884c\u3002"), new Item("AI moderation with human fallback", "DeepSeek V4.1 Flash reviews new posts and reposts. Uncertain or unavailable AI results are routed to human moderation.", "AI \u5ba1\u6838\u4e0e\u4eba\u5de5\u515c\u5e95", "\u65b0\u5e16\u5b50\u548c\u8f6c\u53d1\u7531 DeepSeek V4.1 Flash \u5ba1\u6838\uff0c\u4e0d\u786e\u5b9a\u6216 AI \u4e0d\u53ef\u7528\u65f6\u81ea\u52a8\u8f6c\u4ea4\u4eba\u5de5\u5ba1\u6838\u3002"), new Item("Forum moderator authorization", "Administrators can grant per-student forum moderation permission for pending-post review and published-content removal.", "\u8bba\u575b\u5ba1\u6838\u6743\u9650\u63a7\u5236", "\u652f\u6301\u6309\u5b66\u751f\u6388\u4e88\u8bba\u575b\u5ba1\u6838\u6743\u9650\uff0c\u83b7\u6743\u5b66\u751f\u53ef\u5904\u7406\u5f85\u5ba1\u5e16\u5b50\u5e76\u5220\u9664\u5df2\u53d1\u5e03\u5185\u5bb9\u3002"), new Item("Persistent forum interactions", "Posts, likes, comments and reposts are persisted and synchronized across users.", "\u8bba\u575b\u4e92\u52a8\u6301\u4e45\u5316", "\u5e16\u5b50\u3001\u70b9\u8d5e\u3001\u8bc4\u8bba\u548c\u8f6c\u53d1\u5747\u6301\u4e45\u4fdd\u5b58\u5e76\u8de8\u7528\u6237\u540c\u6b65\u3002")));
    }

    private Release currentRelease() {
        return new Release("1.3.1.1218", LocalDate.of(2026, 12, 18), List.of(new Item("Browse without signing in", "Guests can browse forum posts, upcoming songs and broadcast history. Sign-in is only needed to participate.", "\u6e38\u5ba2\u6d4f\u89c8", "\u672a\u767b\u5f55\u7528\u6237\u4e5f\u53ef\u4ee5\u6d4f\u89c8\u8bba\u575b\u3001\u5f85\u64ad\u6e05\u5355\u548c\u64ad\u653e\u5386\u53f2\uff0c\u53c2\u4e0e\u4e92\u52a8\u65f6\u518d\u767b\u5f55\u5373\u53ef\u3002"), new Item("Sign in from the top right", "Student access now opens from a compact dialog in the upper-right navigation.", "\u53f3\u4e0a\u89d2\u767b\u5f55", "\u5b66\u751f\u767b\u5f55\u5165\u53e3\u79fb\u81f3\u9875\u9762\u53f3\u4e0a\u89d2\uff0c\u767b\u5f55\u7a97\u53e3\u4e0d\u518d\u963b\u6321\u5185\u5bb9\u6d4f\u89c8\u3002"), new Item("Forum images", "Signed-in students can attach one image up to 2M to a new post. Image posts require human review.", "\u8bba\u575b\u56fe\u7247", "\u767b\u5f55\u5b66\u751f\u53d1\u5e16\u65f6\u53ef\u6dfb\u52a0\u4e00\u5f20\u4e0d\u8d85\u8fc7 2M \u7684\u56fe\u7247\uff0c\u56fe\u7247\u5e16\u5b50\u5c06\u7531\u5ba1\u6838\u5458\u4eba\u5de5\u5ba1\u6838\u3002"), new Item("Custom avatars", "Students can change their avatar from the account area. Avatar images are limited to 1M.", "\u81ea\u5b9a\u4e49\u5934\u50cf", "\u5b66\u751f\u53ef\u5728\u8d26\u6237\u533a\u57df\u66f4\u6362\u5934\u50cf\uff0c\u5934\u50cf\u56fe\u7247\u4e0d\u5f97\u8d85\u8fc7 1M\u3002"), new Item("Focused update notes", "The public dialog shows only the latest release. Previous releases remain available in the station console.", "\u7cbe\u7b80\u66f4\u65b0\u65e5\u5fd7", "\u7528\u6237\u7aef\u4ec5\u663e\u793a\u6700\u8fd1\u4e00\u6b21\u66f4\u65b0\uff0c\u5386\u53f2\u7248\u672c\u66f4\u65b0\u8bb0\u5f55\u4fdd\u7559\u5728\u7ba1\u7406\u540e\u53f0\u3002"), new Item("Dedicated station access", "The administration entry has been removed from student navigation and remains available only through its independent URL.", "\u72ec\u7acb\u540e\u53f0\u5165\u53e3", "\u7528\u6237\u4f7f\u7528\u533a\u4e0d\u518d\u663e\u793a\u7ba1\u7406\u540e\u53f0\u5165\u53e3\uff0c\u7ba1\u7406\u5458\u901a\u8fc7\u72ec\u7acb\u7f51\u5740\u767b\u5f55\u3002")), List.of(new Item("Guest read access", "Forum posts, pending songs and played-song history support anonymous reads; posting, voting and other mutations still require authentication.", "\u6e38\u5ba2\u53ea\u8bfb\u8bbf\u95ee\u63a7\u5236", "\u8bba\u575b\u5e16\u5b50\u3001\u5f85\u64ad\u6b4c\u66f2\u548c\u64ad\u653e\u5386\u53f2\u652f\u6301\u533f\u540d\u8bfb\u53d6\uff0c\u53d1\u5e16\u3001\u6295\u7968\u7b49\u5199\u64cd\u4f5c\u4ecd\u9700\u8ba4\u8bc1\u3002"), new Item("Media validation and moderation", "Forum attachments accept JPG, PNG, GIF and WebP up to 2M; avatars are limited to 1M. Image posts require human moderation.", "\u5a92\u4f53\u6821\u9a8c\u4e0e\u4eba\u5de5\u5ba1\u6838", "\u8bba\u575b\u9644\u4ef6\u652f\u6301\u6700\u5927 2M \u7684 JPG\u3001PNG\u3001GIF\u3001WebP\uff0c\u5934\u50cf\u6700\u5927 1M\uff0c\u56fe\u7247\u5e16\u5b50\u8fdb\u5165\u4eba\u5de5\u5ba1\u6838\u6d41\u7a0b\u3002"), new Item("Latest-only public projection", "The public release endpoint exposes only the newest release while the authenticated admin endpoint retains the release archive.", "\u516c\u5f00\u6700\u65b0\u7248\u672c\u4e0e\u540e\u53f0\u5f52\u6863", "\u516c\u5f00\u66f4\u65b0\u63a5\u53e3\u4ec5\u8fd4\u56de\u6700\u65b0\u7248\u672c\uff0c\u7ba1\u7406\u540e\u53f0\u901a\u8fc7\u8ba4\u8bc1\u63a5\u53e3\u8bfb\u53d6\u5b8c\u6574\u5386\u53f2\u5f52\u6863\u3002"), new Item("Separated admin entry", "The student navigation no longer exposes the administration route; administrators continue through the independent console URL.", "\u540e\u53f0\u5165\u53e3\u9694\u79bb", "\u5b66\u751f\u5bfc\u822a\u79fb\u9664\u7ba1\u7406\u5165\u53e3\uff0c\u7ba1\u7406\u5458\u7ee7\u7eed\u4f7f\u7528\u72ec\u7acb\u540e\u53f0\u7f51\u5740\u767b\u5f55\u3002")));
    }

    private Release newRelease() {
        return new Release("1.3.2.1219", LocalDate.of(2026, 12, 19), List.of(new Item("Stay signed in for 14 days", "Sign in once and keep using campus services for up to 14 days. You can sign out at any time from the account menu.", "14 \u5929\u5185\u4fdd\u6301\u767b\u5f55", "\u767b\u5f55\u4e00\u6b21\u5373\u53ef\u5728\u6700\u957f 14 \u5929\u5185\u7ee7\u7eed\u4f7f\u7528\u6821\u56ed\u670d\u52a1\uff0c\u4e5f\u53ef\u4ee5\u968f\u65f6\u4ece\u7528\u6237\u83dc\u5355\u9000\u51fa\u3002"), new Item("Choose how cookies are used", "Pick necessary-only or accept all. Your choice is remembered on this device, and no advertising tracker currently runs.", "\u81ea\u4e3b\u9009\u62e9 Cookie", "\u53ef\u4ec5\u4fdd\u7559\u5fc5\u8981 Cookie \u6216\u540c\u610f\u5168\u90e8\uff0c\u9009\u62e9\u4f1a\u4fdd\u5b58\u5728\u5f53\u524d\u8bbe\u5907\u4e2d\uff0c\u76ee\u524d\u4e0d\u4f1a\u8fd0\u884c\u5e7f\u544a\u8ddf\u8e2a\u3002"), new Item("Faster images and easy previews", "Avatars and forum images are automatically optimized during upload. Select any forum image to open a larger preview.", "\u56fe\u7247\u66f4\u8f7b\uff0c\u67e5\u770b\u66f4\u65b9\u4fbf", "\u5934\u50cf\u548c\u8bba\u575b\u56fe\u7247\u4e0a\u4f20\u65f6\u4f1a\u81ea\u52a8\u4f18\u5316\u5927\u5c0f\uff0c\u70b9\u51fb\u5e16\u5b50\u56fe\u7247\u5373\u53ef\u67e5\u770b\u5927\u56fe\u3002"), new Item("Share authorized videos", "Students with video permission can add a video to a post. Videos are optimized for smoother playback, and other students see a clear permission prompt.", "\u83b7\u6743\u5b66\u751f\u53ef\u5206\u4eab\u89c6\u9891", "\u83b7\u5f97\u89c6\u9891\u6743\u9650\u7684\u5b66\u751f\u53ef\u4ee5\u5728\u5e16\u5b50\u4e2d\u6dfb\u52a0\u89c6\u9891\uff0c\u89c6\u9891\u4f1a\u4f18\u5316\u4ee5\u4fbf\u6d41\u7545\u64ad\u653e\uff0c\u672a\u6388\u6743\u5b66\u751f\u5c06\u770b\u5230\u660e\u786e\u7684\u6743\u9650\u63d0\u793a\u3002"), new Item("A school-centered identity", "An original school-building and book emblem replaces the music-note mark in the brand area and browser icon.", "\u6821\u56ed\u98ce\u683c\u6807\u8bc6", "\u54c1\u724c\u533a\u57df\u4e0e\u6d4f\u89c8\u5668\u56fe\u6807\u5df2\u66f4\u6362\u4e3a\u539f\u521b\u7684\u5b66\u6821\u5efa\u7b51\u4e0e\u4e66\u672c\u6807\u8bc6\uff0c\u4e0d\u518d\u4f7f\u7528\u97f3\u7b26\u3002"), new Item("Your song, your story", "The Melody welcome message now reads \u201cYour song, your story\uff01\u201d and \u201c\u4f60\u7684\u6b4c\uff0c\u4f60\u7684\u6545\u4e8b\uff01\u201d.", "\u4f60\u7684\u6b4c\uff0c\u4f60\u7684\u6545\u4e8b", "\u70b9\u6b4c\u53f0\u6807\u8bed\u5df2\u66f4\u65b0\u4e3a\u201cYour song, your story\uff01\u201d\u4e0e\u201c\u4f60\u7684\u6b4c\uff0c\u4f60\u7684\u6545\u4e8b\uff01\u201d\u3002"), new Item("Clearer update notes", "Release notes now focus on changes you can see and use. Technical implementation details are kept separately for administrators.", "\u66f4\u6613\u8bfb\u7684\u66f4\u65b0\u65e5\u5fd7", "\u7528\u6237\u66f4\u65b0\u65e5\u5fd7\u73b0\u5728\u53ea\u4ecb\u7ecd\u80fd\u770b\u89c1\u3001\u80fd\u4f7f\u7528\u7684\u53d8\u5316\uff0c\u6280\u672f\u5b9e\u73b0\u7ec6\u8282\u5355\u72ec\u4fdd\u5b58\u5728\u7ba1\u7406\u540e\u53f0\u3002")), List.of(new Item("Persistent token authentication", "CAMPUS_AUTH is a host-only persistent cookie with a 14-day absolute lifetime. Production uses Secure, HttpOnly, SameSite=Lax and Path=/; only SHA-256 token hashes are stored. Logout and replacement logins revoke prior tokens.", "\u6301\u4e45\u4ee4\u724c\u8ba4\u8bc1", "CAMPUS_AUTH \u4f7f\u7528 host-only \u6301\u4e45 Cookie\uff0c\u7edd\u5bf9\u6709\u6548\u671f 14 \u5929\uff1b\u751f\u4ea7\u73af\u5883\u542f\u7528 Secure\u3001HttpOnly\u3001SameSite=Lax \u4e0e Path=/\uff0c\u6570\u636e\u5e93\u4ec5\u4fdd\u5b58 SHA-256 \u4ee4\u724c\u54c8\u5e0c\uff0c\u9000\u51fa\u53ca\u91cd\u65b0\u767b\u5f55\u4f1a\u64a4\u9500\u65e7\u4ee4\u724c\u3002"), new Item("Cookie consent and browser storage", "Necessary-only and accept-all consent states are stored in localStorage alongside temporary frontend data. Tracking and advertising categories are reserved without loading third-party advertising scripts.", "Cookie \u540c\u610f\u4e0e\u6d4f\u89c8\u5668\u5b58\u50a8", "\u5fc5\u8981 Cookie\uff0f\u5168\u90e8\u540c\u610f\u7684\u9009\u62e9\u53ca\u524d\u7aef\u4e34\u65f6\u6570\u636e\u4f7f\u7528 localStorage\uff1b\u8ddf\u8e2a\u4e0e\u5e7f\u544a\u7c7b\u522b\u4ec5\u9884\u7559\uff0c\u4e0d\u52a0\u8f7d\u7b2c\u4e09\u65b9\u5e7f\u544a\u811a\u672c\u3002"), new Item("Server-side image pipeline", "Forum images are capped at 2M and avatars at 1M. Uploaded media is decoded and re-encoded server-side, with maximum dimensions of 1600\u00d71600 for forum images and 256\u00d7256 for avatars. Public posts use compact previews and a click-to-expand viewer.", "\u670d\u52a1\u7aef\u56fe\u7247\u5904\u7406\u7ba1\u7ebf", "\u8bba\u575b\u56fe\u7247\u9650\u5236 2M\u3001\u5934\u50cf\u9650\u5236 1M\uff1b\u670d\u52a1\u7aef\u89e3\u7801\u5e76\u91cd\u65b0\u7f16\u7801\uff0c\u8bba\u575b\u56fe\u6700\u5927 1600\u00d71600\u3001\u5934\u50cf\u6700\u5927 256\u00d7256\uff0c\u516c\u5f00\u5e16\u5b50\u91c7\u7528\u9884\u89c8\u56fe\u548c\u70b9\u51fb\u653e\u5927\u67e5\u770b\u5668\u3002"), new Item("Authorized video transcoding", "Per-student video-uploader authorization gates attachments at 200M and 10 minutes. FFmpeg produces H.264/AAC MP4 at height 780 with even width; image and video attachments are mutually exclusive and media posts require moderation.", "\u6388\u6743\u89c6\u9891\u8f6c\u7801", "\u6309\u5b66\u751f\u63a7\u5236\u89c6\u9891\u53d1\u5e03\u6743\u9650\uff0c\u9644\u4ef6\u9650\u5236 200M\u300110 \u5206\u949f\uff1bFFmpeg \u8f93\u51fa\u9ad8\u5ea6 780\u3001\u5bbd\u5ea6\u4e3a\u5076\u6570\u7684 H.264/AAC MP4\uff0c\u56fe\u7247\u4e0e\u89c6\u9891\u4e92\u65a5\uff0c\u5a92\u4f53\u5e16\u5b50\u4ecd\u9700\u5ba1\u6838\u3002"), new Item("Bounded Range streaming", "Video responses support Accept-Ranges, 206 Content-Range and 416 for invalid ranges. RangeInputStream uses skipNBytes and bounded reads through InputStreamResource, avoiding whole-file heap buffering and the ResourceRegion converter failure.", "\u6709\u754c Range \u6d41\u5f0f\u64ad\u653e", "\u89c6\u9891\u54cd\u5e94\u652f\u6301 Accept-Ranges\u3001206 Content-Range \u53ca\u975e\u6cd5 Range \u7684 416\uff1bRangeInputStream \u901a\u8fc7 skipNBytes \u4e0e\u6709\u754c\u8bfb\u53d6\u914d\u5408 InputStreamResource\uff0c\u907f\u514d\u6574\u6587\u4ef6\u5806\u5185\u5b58\u7f13\u51b2\u53ca ResourceRegion \u8f6c\u6362\u5668\u5f02\u5e38\u3002"), new Item("Dual-channel release logging", "Release payloads now persist separate user-facing items and technicalItems. The public latest-release endpoint returns a user-only projection; complete technical logs and the release archive require administrator authentication.", "\u53cc\u901a\u9053\u66f4\u65b0\u65e5\u5fd7", "\u66f4\u65b0\u8bb0\u5f55\u5206\u522b\u6301\u4e45\u5316\u7528\u6237\u8bf4\u660e items \u4e0e\u4e13\u4e1a\u6280\u672f\u65e5\u5fd7 technicalItems\uff1b\u516c\u5f00\u6700\u65b0\u7248\u672c\u63a5\u53e3\u4ec5\u8fd4\u56de\u7528\u6237\u89c6\u56fe\uff0c\u5b8c\u6574\u6280\u672f\u65e5\u5fd7\u548c\u5386\u53f2\u5f52\u6863\u5747\u9700\u7ba1\u7406\u5458\u8ba4\u8bc1\u3002"), new Item("Admin console layout normalization", "The administration console now shares the main site's brand, navigation, typography, surfaces and controls. Student permission actions use a fixed three-column grid with bilingual labels and consistent permission badges; existing authorization behavior is unchanged.", "\u7ba1\u7406\u540e\u53f0\u5e03\u5c40\u89c4\u8303\u5316", "\u7ba1\u7406\u540e\u53f0\u4e0e\u4e3b\u7ad9\u7edf\u4e00\u54c1\u724c\u3001\u5bfc\u822a\u3001\u5b57\u4f53\u3001\u5361\u7247\u53ca\u63a7\u4ef6\u6837\u5f0f\uff1b\u5b66\u751f\u6743\u9650\u64cd\u4f5c\u533a\u91c7\u7528\u56fa\u5b9a\u4e09\u5217\u7f51\u683c\u3001\u53cc\u8bed\u6807\u7b7e\u548c\u7edf\u4e00\u6743\u9650\u6807\u8bc6\uff0c\u65e2\u6709\u6388\u6743\u903b\u8f91\u4fdd\u6301\u4e0d\u53d8\u3002"), new Item("Nginx media timeouts", "Upload body size is capped at 210M at the reverse proxy, with proxy read and send timeouts set to 600 seconds to accommodate bounded server-side transcoding.", "Nginx \u5a92\u4f53\u8d85\u65f6\u914d\u7f6e", "\u53cd\u5411\u4ee3\u7406\u8bf7\u6c42\u4f53\u4e0a\u9650\u4e3a 210M\uff0c\u4ee3\u7406\u8bfb\u53d6\u4e0e\u53d1\u9001\u8d85\u65f6\u5747\u8bbe\u4e3a 600 \u79d2\uff0c\u4ee5\u8986\u76d6\u670d\u52a1\u7aef\u6709\u754c\u8f6c\u7801\u8017\u65f6\u3002")));
    }

    private Release latestRelease() {
        return new Release("1.3.3.1220", LocalDate.of(2026, 12, 20), List.of(new Item("Search NetEase Cloud Music", "Search by song or artist and choose a result before submitting your request. The selected song, artist and cover are attached automatically.", "\u7f51\u6613\u4e91\u641c\u6b4c\u70b9\u6b4c", "\u53ef\u6309\u6b4c\u66f2\u6216\u6b4c\u624b\u641c\u7d22\u7f51\u6613\u4e91\u97f3\u4e50\uff0c\u9009\u62e9\u7ed3\u679c\u540e\u81ea\u52a8\u5e26\u5165\u6b4c\u66f2\u3001\u6b4c\u624b\u548c\u5c01\u9762\uff0c\u518d\u63d0\u4ea4\u70b9\u6b4c\u3002"), new Item("A player that stays with you", "The player stays at the bottom across Forum, Melody and GPA. Open synchronized lyrics, select a line to seek, or scan the official NetEase QR code to listen with your own account entitlements.", "\u5168\u7ad9\u56fa\u5b9a\u64ad\u653e\u5668\u4e0e\u6b4c\u8bcd", "\u64ad\u653e\u5668\u5728\u8bba\u575b\u3001\u70b9\u6b4c\u53f0\u548c GPA \u9875\u9762\u90fd\u56fa\u5b9a\u4e8e\u5e95\u90e8\uff0c\u652f\u6301\u540c\u6b65\u6b4c\u8bcd\u548c\u70b9\u51fb\u6b4c\u8bcd\u8df3\u8f6c\uff1b\u4e5f\u53ef\u626b\u63cf\u7f51\u6613\u4e91\u5b98\u65b9\u4e8c\u7ef4\u7801\uff0c\u4f7f\u7528\u81ea\u5df1\u7684\u8d26\u53f7\u6743\u9650\u6536\u542c\u3002"), new Item("Clear sign-in requirements", "Guests can still browse playlists and history. Searching, requesting and in-site playback are available after student sign-in. VIP songs play as full tracks or previews according to NetEase authorization, with previews clearly labeled.", "\u767b\u5f55\u6743\u9650\u66f4\u6e05\u6670", "\u6e38\u5ba2\u4ecd\u53ef\u6d4f\u89c8\u6e05\u5355\u548c\u5386\u53f2\uff0c\u641c\u7d22\u3001\u70b9\u6b4c\u548c\u7ad9\u5185\u64ad\u653e\u9700\u5b66\u751f\u767b\u5f55\uff1bVIP \u6b4c\u66f2\u6309\u7f51\u6613\u4e91\u6388\u6743\u64ad\u653e\u5b8c\u6574\u6216\u8bd5\u542c\u5185\u5bb9\uff0c\u8bd5\u542c\u4f1a\u660e\u786e\u6807\u6ce8\u3002")), List.of(new Item("NetEase metadata and playback resolution", "NeteaseMusicService delegates search, song details and standard-quality playback resolution to a host-only NeteaseCloudMusicApi service on port 7300. General unblock is disabled; official full-track or preview URLs are accepted according to account authorization, with freeTrialInfo exposed as a trial flag. Playback hosts remain restricted to music.126.net and upgraded to HTTPS; no audio downloading or caching is added.", "\u7f51\u6613\u4e91\u5143\u6570\u636e\u4e0e\u64ad\u653e\u89e3\u6790", "NeteaseMusicService \u5c06\u641c\u7d22\u3001\u6b4c\u66f2\u8be6\u60c5\u548c\u6807\u51c6\u97f3\u8d28\u64ad\u653e\u89e3\u6790\u59d4\u6258\u7ed9\u4ec5\u76d1\u542c\u672c\u673a 7300 \u7aef\u53e3\u7684 NeteaseCloudMusicApi\uff1b\u5173\u95ed\u901a\u7528\u89e3\u9501\uff0c\u6309\u8d26\u53f7\u6388\u6743\u63a5\u53d7\u5b98\u65b9\u5b8c\u6574\u6216\u8bd5\u542c\u5730\u5740\uff0c\u5e76\u5c06 freeTrialInfo \u6620\u5c04\u4e3a\u8bd5\u542c\u6807\u8bc6\u3002\u64ad\u653e\u57df\u540d\u4ecd\u4ec5\u9650 music.126.net \u5e76\u5347\u7ea7\u4e3a HTTPS\uff0c\u4e0d\u65b0\u589e\u97f3\u9891\u4e0b\u8f7d\u6216\u7f13\u5b58\u3002"), new Item("Server-verified track identity", "Submissions carry a NetEase song ID. The server reloads the authoritative title, artists, cover and duration before inserting netease_song_id, cover_url and duration_ms, so clients cannot attach arbitrary cover URLs or mismatched metadata.", "\u670d\u52a1\u7aef\u6838\u9a8c\u6b4c\u66f2\u8eab\u4efd", "\u70b9\u6b4c\u63d0\u4ea4\u643a\u5e26\u7f51\u6613\u4e91\u6b4c\u66f2 ID\uff0c\u670d\u52a1\u7aef\u91cd\u65b0\u8bfb\u53d6\u6743\u5a01\u6807\u9898\u3001\u6b4c\u624b\u3001\u5c01\u9762\u548c\u65f6\u957f\u540e\u5199\u5165 netease_song_id\u3001cover_url\u3001duration_ms\uff0c\u9632\u6b62\u4efb\u610f\u5c01\u9762\u5730\u5740\u6216\u4e0d\u5339\u914d\u5143\u6570\u636e\u3002"), new Item("Authenticated music endpoints and global player", "Search, lyrics, play-url and NetEase account endpoints require a student session. The body-level fixed dock survives service navigation and adds time-synchronized LRC lyrics with optional translations and click-to-seek. Official QR login stores only sanitized account cookies in the server-side session, sends no credential to the browser and uses per-student authorization for playback. Signing out stops playback; leaving Melody does not.", "\u8ba4\u8bc1\u97f3\u4e50\u63a5\u53e3\u4e0e\u5168\u5c40\u64ad\u653e\u5668", "\u641c\u7d22\u3001\u6b4c\u8bcd\u3001\u64ad\u653e\u5730\u5740\u53ca\u7f51\u6613\u4e91\u8d26\u53f7\u63a5\u53e3\u5747\u8981\u6c42\u5b66\u751f\u4f1a\u8bdd\uff1b\u6302\u8f7d\u4e8e body \u7684\u56fa\u5b9a\u64ad\u653e\u5668\u8de8\u670d\u52a1\u4fdd\u6301\uff0c\u652f\u6301 LRC \u540c\u6b65\u6b4c\u8bcd\u3001\u53ef\u9009\u7ffb\u8bd1\u53ca\u70b9\u51fb\u8df3\u8f6c\u3002\u5b98\u65b9\u626b\u7801\u767b\u5f55\u4ec5\u5728\u670d\u52a1\u7aef\u4f1a\u8bdd\u4fdd\u5b58\u767d\u540d\u5355\u8d26\u53f7 Cookie\uff0c\u4e0d\u5411\u6d4f\u89c8\u5668\u4e0b\u53d1\u51ed\u8bc1\uff0c\u5e76\u6309\u5b66\u751f\u8d26\u53f7\u6388\u6743\u64ad\u653e\uff1b\u9000\u51fa\u5b66\u751f\u767b\u5f55\u505c\u6b62\u64ad\u653e\uff0c\u79bb\u5f00\u70b9\u6b4c\u53f0\u4e0d\u518d\u505c\u6b62\u3002")));
    }

    private Release animationRelease() {
        return new Release("1.3.4.1222", LocalDate.of(2026, 12, 22),
                List.of(
                        new Item("Buttons that respond", "Primary actions, tabs and icon controls now have gentle press feedback and a subtle click ripple, making every interaction easier to feel.", "更灵敏的按钮反馈", "主要按钮、标签页和图标控件新增轻微按压反馈与点击波纹，让每一次操作都更加直观。"),
                        new Item("Smoother page changes", "Forum, Melody, GPA, sign-in, registration and station tabs now transition with a short, soft movement. Lists arrive in a gentle sequence.", "更平滑的页面切换", "论坛、点歌台、GPA、登录、注册和后台标签页新增简短柔和的过渡动画，列表内容也会按顺序自然进入。"),
                        new Item("Motion that respects you", "If your device asks for reduced motion, all new transitions and click ripples are disabled automatically while every feature remains available.", "尊重你的动态效果偏好", "如果设备开启了减少动态效果，所有新增过渡和点击波纹都会自动关闭，现有功能仍可完整使用。"),
                        new Item("Personal information, your way", "Open your account menu to view and edit your age, birth date and personal signature. Your age is calculated automatically, and your information stays private to you.", "个人信息由你掌握", "在账户菜单中即可查看和编辑年龄、生日与个性签名，年龄自动计算，所有信息仅本人可见。"),
                        new Item("Faster administration with multi-select", "Select multiple songs to approve, reject or delete together. Select multiple students to grant or revoke forum and video permissions, or remove them together.", "多选让管理更高效", "可批量通过、拒绝或删除歌曲，也可批量授予或收回学生的论坛与视频权限，或统一删除学生。"),
                        new Item("Documentation that stays current", "The README now covers current features, setup, testing, deployment, configuration, privacy and the private version archive.", "项目文档全面更新", "README 已涵盖当前功能、启动、测试、部署、配置、隐私说明和私有版本仓库。")),
                List.of(
                        new Item("Shared motion helpers", "A shared motion.js module drives short view transitions, staggered list entrances and pointer ripples across the student site, GPA and station console.", "统一动画辅助模块", "通过共享 motion.js 为学生端、GPA 和管理后台提供简短的视图过渡、列表错峰进入和点击波纹。"),
                        new Item("Transform-only animation and reduced motion", "Animations use only opacity and transforms within 280ms, without changing layout or business logic. The prefers-reduced-motion media query and runtime checks disable decorative motion.", "仅使用透明度与变换的动画", "动画仅使用透明度与位移缩放，时长不超过 280ms，不改变布局或业务逻辑，并通过 prefers-reduced-motion 与运行时检查关闭装饰性动画。"),
                        new Item("Private student profiles", "A dedicated student_profiles table stores optional birth dates and signatures per student hash. Age is derived server-side in the Asia/Shanghai timezone, with validation and self-only profile endpoints.", "私密学生资料", "通过 student_profiles 按学生哈希保存可选生日与个性签名，服务端按 Asia/Shanghai 时区计算年龄，资料接口仅限本人访问并校验输入。"),
                        new Item("Validated bulk endpoints", "Song bulk actions are capped at 100 IDs and student bulk actions at 200 names. Requests are deduplicated and roster-validated, and deleting students always leaves at least one roster member.", "经过校验的批量接口", "歌曲批量操作最多 100 项、学生最多 200 项，自动去重并校验名单有效性，删除学生时始终至少保留一名名单成员。"),
                        new Item("Project documentation and release archive", "README documents the Java 17, Spring Boot, H2 and vanilla JavaScript architecture, environment variables, test commands and version tags without exposing credentials.", "项目文档与版本归档", "README 记录 Java 17、Spring Boot、H2 与原生 JavaScript 架构、环境变量、测试命令和版本标签，不包含任何凭据。")));
    }

    private Release bugfixRelease() {
        return new Release("1.3.4.1222V2", LocalDate.of(2026, 12, 23),
                List.of(new Item("Fixed known issues", "Fixed known issues.", "修复了已知问题", "修复了已知问题")),
                List.of(
                        new Item(null, null, "登录与注册验证恢复", "人机验证改为仅在可见面板中渲染；脚本加载失败可重新初始化，过期或错误实例会清理重建，成功后移除隐藏实例，失败后生成新挑战。"),
                        new Item(null, null, "投稿审核状态回传", "会话接口新增当前学生的投稿审核状态，用户端据服务端状态展示等待审核或“你的投稿已通过，静候佳音”，在线会话轮询也会同步更新。"),
                        new Item(null, null, "功能切换过渡修复", "论坛、点歌台和 GPA 使用带方向的左右进入与退出滑动，支持快速连续切换清理、布局恢复及减少动态效果设置。"),
                        new Item(null, null, "技术日志中文化", "技术日志编辑器、服务端校验和后台展示统一只使用中文字段，公开用户日志继续保持中英双语。")));
    }

    private Release releaseExperienceRelease() {
        return new Release("1.3.4.1222V3", LocalDate.of(2026, 12, 23),
                List.of(new Item("Updates without interruption", "Version notices now appear in the lower-left corner instead of interrupting your current task. The developer also posts each release in the forum.", "版本更新方式优化", "版本提醒改为左下角显示，不再打断当前操作；每次更新也会由“开发者”同步发布到论坛。")),
                List.of(
                        new Item(null, null, "非模态版本提醒", "自动版本提醒改为左下角非模态卡片，支持关闭和查看详情；手动打开版本更新时仍展示完整窗口，英文 Updates 保持不变，中文统一为版本更新。"),
                        new Item(null, null, "开发者版本帖", "发布记录与当前版本启动时自动创建开发者纯文本帖子，按版本标记去重，即使历史帖子已删除也不重复补发；内容不包含 HTML、脚本或外部网址。"),
                        new Item(null, null, "后台品牌与操作列修复", "移除后台顶部主站链接并居中品牌标识；歌曲表格设置横向滚动和操作列最小宽度，按钮整列排列，避免文字重叠。"),
                        new Item(null, null, "动态内容安全", "版本提醒和版本帖继续使用 DOM 文本节点与服务端纯文本，不拼接动态 HTML 或未经验证的网址。")));
    }

    private Release volunteerRelease() {
        return new Release("1.3.5", LocalDate.of(2026, 12, 23),
                List.of(new Item("Volunteer service, together", "Browse service projects, dates, Canadian hours and custom rewards. Students can sign up for limited places or join an ordered waitlist, with confirmed-participation cancellation available once every 180 days. Teachers and authorized students can publish projects, and teachers can manage their own participant lists.", "志愿服务专栏上线", "顶部导航新增志愿服务，可查看项目、日期、加拿大义工时长和自定义奖励；学生可报名有限名额或按顺序加入候补，每 180 天可取消一次正式参与；教师和被授权的学生可发布项目，教师可管理本人项目的报名名单。")),
                List.of(
                        new Item(null, null, "志愿任务数据与权限", "新增 volunteer_tasks 与 volunteer_student_access 数据表，公开任务列表，教师或授权学生可创建项目；发布者与开发者维护权限按创建者身份校验。"),
                        new Item(null, null, "志愿报名与候补", "新增 volunteer_participations 与 volunteer_cancellations 数据表，支持人数容量、正式报名、顺序候补、空位自动转正、教师移除参与者及学生一百八十天取消冷却；相关写接口均校验学生身份与跨站请求令牌。"),
                        new Item(null, null, "教师名单与登录", "新增 teachers 表和 UTF-8 TXT 一键导入接口，教师使用独立密码登录并获得默认学生审核员、视频发布和志愿任务权限；学生登录仍无需密码。"),
                        new Item(null, null, "志愿导航与动画", "志愿服务位于顶部导航第三位，复用现有左右进入与退出切换动画，并支持学生、教师及管理员会话共存。"),
                        new Item(null, null, "毕业时长后台配置", "app_settings 新增 volunteer_graduation_hours，默认 40 小时，管理员可在网站设置中修改并实时展示到志愿服务页面。")));
    }

    private Release appearanceRelease() {
        return new Release("1.3.6", LocalDate.of(2026, 12, 24),
                List.of(new Item("Appearance improvements",
                        "Optimized the site appearance.",
                        "优化了外观",
                        "优化了外观")),
                List.of(
                        new Item(null, null, "全站液态玻璃", "默认浅色主站、登录与规则弹窗、独立 GPA、音乐播放器和管理后台统一使用液态玻璃材质，并补充浅色与深色主题的按钮文字、边框和焦点语义变量。"),
                        new Item(null, null, "动态皮肤渲染", "新增原生 Canvas 2D 动态背景，分别绘制星月流星、极光飘雪、烟花灯笼和柳树小桥流水；动画按约三十帧节流，像素比上限为一点五，切换时清理旧画布与动画循环，减少动态效果模式使用稳定静帧。"),
                        new Item(null, null, "后台皮肤配置", "app_settings 新增 site_skin 字段，旧数据默认升级为 LIGHT；管理后台提供五张预览卡和下拉框双向联动，公开设置接口同步返回当前皮肤，主站与独立 GPA 共用配置。"),
                        new Item(null, null, "响应式与发布资源", "核验桌面与手机布局、表单可读性、画布清理和减少动态效果回退，更新静态资源版本号及完整项目文档。")));
    }

    private Release genericDistributionRelease() {
        return new Release("1.3.6.1225V2", LocalDate.of(2026, 12, 25),
                List.of(new Item("Open-source, ready to adapt",
                        "Campus Services now uses neutral branding, while organization-specific settings stay private.",
                        "通用开源发行版",
                        "公开发行版使用通用品牌，学校或组织的个性化配置由部署方私有维护。")),
                List.of(
                        new Item(null, null, "通用品牌与隐私边界", "公开代码移除学校或组织专属名称、域名、备案信息、联系方式、口号和搜索站长验证文件，统一使用 Campus Services 通用品牌。"),
                        new Item(null, null, "部署特权与生产源码分离", "真实维护身份、教师密码和完整学校生产源码仅保存在私有仓库；公开版只通过私密环境变量注入部署权限，未配置时默认不授予特权。"),
                        new Item(null, null, "发行验证", "通用发行版通过四十六项 Maven 测试、前端语法检查和单机自检，发布包再次扫描个性化配置与真实部署资产。")));
    }

    private Release accountRelease() {
        return new Release("1.3.8", LocalDate.of(2027, 1, 1),
                List.of(new Item("Accounts and forum",
                        "Improved sign-in, registration and the forum layout.",
                        "账号与论坛", "完善了登录和注册，优化了论坛的显示界面")),
                List.of(new Item(null, null, "学生密码", "新注册时设置密码。已在名单中且没有密码的学生可登录后补设。")));
    }

    private Release cafeteriaRelease() {
        return new Release("1.3.7", LocalDate.of(2026, 12, 30),
                List.of(new Item("New feature", "Cafeteria menu", "发布新功能", "食堂菜单")),
                List.of(
                        new Item(null, null, "每周菜单表格与周视图", "管理员按周通过表格录入七天菜品，支持逐行增删、整周保存和删除确认，不再使用菜单图片 OCR；学生端按周切换日期，旧每日读取接口保持兼容。"),
                        new Item(null, null, "菜品图片与评价", "保留学生菜品实拍、图集、单层评价、快捷评价词和人工复核，图片与评论按既有审核流程处理。"),
                        new Item(null, null, "主页与栏目可用性", "新增默认主页和五套自研动态背景，五个业务栏目可分别下架与恢复，下架后隐藏入口并保留历史数据。"),
                        new Item(null, null, "通用发行与隐私边界", "保留环境变量注入的管理员、超级管理员和维护权限，不包含学校品牌、真实域名、备案、私有地址、个人联系方式或生产配置。")));
    }

    public record Release(String version, LocalDate releaseDate, List<Item> items, List<Item> technicalItems) {
        public PublicRelease publicView() {
            return new PublicRelease(this.version, this.releaseDate, this.items);
        }
    }

    public record PublicRelease(String version, LocalDate releaseDate, List<Item> items) {
    }

    public record Item(String titleEn, String descriptionEn, String titleZh, String descriptionZh) {
    }
}
