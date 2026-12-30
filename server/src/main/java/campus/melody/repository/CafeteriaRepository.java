package campus.melody.repository;

import campus.melody.model.CafeteriaCommentPhrase;
import campus.melody.model.CafeteriaMenu;
import campus.melody.model.CafeteriaModerationItem;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public class CafeteriaRepository {
    private static final RowMapper<CafeteriaMenu> MENU_MAPPER = (rs, rowNum) -> new CafeteriaMenu(
            rs.getLong("id"),
            rs.getDate("menu_date").toLocalDate(),
            mediaUrl(rs.getString("source_file_name")),
            rs.getString("raw_text"),
            rs.getTimestamp("updated_at").toInstant(),
            List.of());

    private final NamedParameterJdbcTemplate jdbc;

    public CafeteriaRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<CafeteriaMenu> findMenuByDate(LocalDate date) {
        return jdbc.query("SELECT id, menu_date, source_file_name, raw_text, updated_at FROM cafeteria_menus WHERE menu_date = :date",
                new MapSqlParameterSource("date", java.sql.Date.valueOf(date)), MENU_MAPPER).stream().findFirst();
    }

    public Optional<CafeteriaMenu> findMenuById(long id) {
        return jdbc.query("SELECT id, menu_date, source_file_name, raw_text, updated_at FROM cafeteria_menus WHERE id = :id",
                new MapSqlParameterSource("id", id), MENU_MAPPER).stream().findFirst();
    }

    public List<DishRow> findDishes(long menuId) {
        return jdbc.getJdbcTemplate().query(
                "SELECT id, name, meal, item_order FROM cafeteria_dishes WHERE menu_id = ? ORDER BY item_order, id",
                (rs, rowNum) -> new DishRow(rs.getLong("id"), rs.getString("name"), rs.getString("meal"), rs.getInt("item_order")), menuId);
    }

    public List<PhotoRow> findApprovedPhotos(long menuId) {
        return jdbc.getJdbcTemplate().query("""
                        SELECT p.id, p.dish_id, p.student_name, p.file_name, p.created_at
                        FROM cafeteria_photos p
                        JOIN cafeteria_dishes d ON d.id = p.dish_id
                        WHERE d.menu_id = ? AND p.moderation_status = 'APPROVED'
                        ORDER BY p.created_at DESC, p.id DESC
                        """,
                (rs, rowNum) -> new PhotoRow(rs.getLong("dish_id"), new CafeteriaMenu.Photo(
                        rs.getLong("id"), rs.getString("student_name"), mediaUrl(rs.getString("file_name")),
                        rs.getTimestamp("created_at").toInstant())), menuId);
    }

    public List<CommentRow> findApprovedComments(long menuId) {
        return jdbc.getJdbcTemplate().query("""
                        SELECT c.id, c.dish_id, c.student_name, c.content, c.created_at
                        FROM cafeteria_comments c
                        JOIN cafeteria_dishes d ON d.id = c.dish_id
                        WHERE d.menu_id = ? AND c.moderation_status = 'APPROVED'
                        ORDER BY c.created_at ASC, c.id ASC
                        """,
                (rs, rowNum) -> new CommentRow(rs.getLong("dish_id"), new CafeteriaMenu.Comment(
                        rs.getLong("id"), rs.getString("student_name"), rs.getString("content"),
                        rs.getTimestamp("created_at").toInstant())), menuId);
    }

    public long insertMenu(LocalDate date, String sourceFileName, String sourceMime, String rawText, String admin) {
        Timestamp now = Timestamp.from(Instant.now());
        KeyHolder keys = new GeneratedKeyHolder();
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("date", java.sql.Date.valueOf(date))
                .addValue("fileName", sourceFileName)
                .addValue("mime", sourceMime)
                .addValue("rawText", rawText)
                .addValue("admin", admin)
                .addValue("now", now);
        jdbc.update("""
                INSERT INTO cafeteria_menus
                    (menu_date, source_file_name, source_mime, raw_text, created_by, created_at, updated_at)
                VALUES (:date, :fileName, :mime, :rawText, :admin, :now, :now)
                """, params, keys, new String[]{"id"});
        return requiredKey(keys);
    }

    public long insertDish(long menuId, String name, String meal, int itemOrder) {
        KeyHolder keys = new GeneratedKeyHolder();
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("menuId", menuId)
                .addValue("name", name)
                .addValue("meal", meal)
                .addValue("itemOrder", itemOrder);
        jdbc.update("INSERT INTO cafeteria_dishes (menu_id, name, meal, item_order) VALUES (:menuId, :name, :meal, :itemOrder)",
                params, keys, new String[]{"id"});
        return requiredKey(keys);
    }

    public void updateDish(long dishId, String name, String meal, int itemOrder) {
        jdbc.getJdbcTemplate().update("UPDATE cafeteria_dishes SET name = ?, meal = ?, item_order = ? WHERE id = ?",
                name, meal, itemOrder, dishId);
        jdbc.getJdbcTemplate().update("UPDATE cafeteria_menus SET updated_at = ? WHERE id = (SELECT menu_id FROM cafeteria_dishes WHERE id = ?)",
                Timestamp.from(Instant.now()), dishId);
    }

    public void moveDishOrdersToTemporary(long menuId) {
        jdbc.getJdbcTemplate().update("UPDATE cafeteria_dishes SET item_order = -id WHERE menu_id = ?", menuId);
    }

    public List<String> deleteDish(long dishId) {
        List<String> files = jdbc.getJdbcTemplate().query("SELECT file_name FROM cafeteria_photos WHERE dish_id = ?",
                (rs, rowNum) -> rs.getString(1), dishId);
        jdbc.getJdbcTemplate().update("DELETE FROM cafeteria_dishes WHERE id = ?", dishId);
        return files;
    }

    public void touchMenu(long menuId) {
        jdbc.getJdbcTemplate().update("UPDATE cafeteria_menus SET updated_at = ? WHERE id = ?",
                Timestamp.from(Instant.now()), menuId);
    }

    public boolean dishExists(long dishId) {
        Integer count = jdbc.getJdbcTemplate().queryForObject("SELECT COUNT(*) FROM cafeteria_dishes WHERE id = ?", Integer.class, dishId);
        return count != null && count > 0;
    }

    public long insertPhoto(long dishId, String studentHash, String studentName, String fileName, String mime,
                            String status, String reason, Double confidence, String model) {
        KeyHolder keys = new GeneratedKeyHolder();
        Timestamp now = Timestamp.from(Instant.now());
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("dishId", dishId).addValue("hash", studentHash).addValue("name", studentName)
                .addValue("fileName", fileName).addValue("mime", mime).addValue("status", status)
                .addValue("reason", reason).addValue("confidence", confidence).addValue("model", model)
                .addValue("moderatedBy", "APPROVED".equals(status) ? "AI" : null)
                .addValue("moderatedAt", "APPROVED".equals(status) ? now : null)
                .addValue("now", now);
        jdbc.update("""
                INSERT INTO cafeteria_photos
                    (dish_id, student_hash, student_name, file_name, mime, moderation_status,
                     moderation_reason, moderation_confidence, moderation_model, moderated_at, moderated_by, created_at)
                VALUES (:dishId, :hash, :name, :fileName, :mime, :status,
                        :reason, :confidence, :model, :moderatedAt, :moderatedBy, :now)
                """, params, keys, new String[]{"id"});
        return requiredKey(keys);
    }

    public long insertComment(long dishId, String studentHash, String studentName, String content,
                              String status, String reason, Double confidence, String model) {
        KeyHolder keys = new GeneratedKeyHolder();
        Timestamp now = Timestamp.from(Instant.now());
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("dishId", dishId).addValue("hash", studentHash).addValue("name", studentName)
                .addValue("content", content).addValue("status", status).addValue("reason", reason)
                .addValue("confidence", confidence).addValue("model", model)
                .addValue("moderatedBy", "APPROVED".equals(status)
                        ? (model != null && model.startsWith("SYSTEM_") ? "SYSTEM" : "AI") : null)
                .addValue("moderatedAt", "APPROVED".equals(status) ? now : null).addValue("now", now);
        jdbc.update("""
                INSERT INTO cafeteria_comments
                    (dish_id, student_hash, student_name, content, moderation_status,
                     moderation_reason, moderation_confidence, moderation_model, moderated_at, moderated_by, created_at)
                VALUES (:dishId, :hash, :name, :content, :status,
                        :reason, :confidence, :model, :moderatedAt, :moderatedBy, :now)
                """, params, keys, new String[]{"id"});
        return requiredKey(keys);
    }

    public List<CafeteriaModerationItem> findPending() {
        return jdbc.getJdbcTemplate().query("""
                SELECT * FROM (
                    SELECT 'PHOTO' AS kind, p.id, p.dish_id, d.name AS dish_name, m.menu_date,
                           p.student_name, CAST(NULL AS VARCHAR(200)) AS content, p.file_name,
                           p.moderation_reason, p.created_at
                    FROM cafeteria_photos p
                    JOIN cafeteria_dishes d ON d.id = p.dish_id
                    JOIN cafeteria_menus m ON m.id = d.menu_id
                    WHERE p.moderation_status = 'PENDING_REVIEW'
                    UNION ALL
                    SELECT 'COMMENT' AS kind, c.id, c.dish_id, d.name AS dish_name, m.menu_date,
                           c.student_name, c.content, CAST(NULL AS VARCHAR(64)) AS file_name,
                           c.moderation_reason, c.created_at
                    FROM cafeteria_comments c
                    JOIN cafeteria_dishes d ON d.id = c.dish_id
                    JOIN cafeteria_menus m ON m.id = d.menu_id
                    WHERE c.moderation_status = 'PENDING_REVIEW'
                ) pending
                ORDER BY created_at ASC, id ASC
                """, (rs, rowNum) -> new CafeteriaModerationItem(
                rs.getString("kind"), rs.getLong("id"), rs.getLong("dish_id"), rs.getString("dish_name"),
                rs.getDate("menu_date").toLocalDate(), rs.getString("student_name"), rs.getString("content"),
                mediaUrl(rs.getString("file_name")), rs.getString("moderation_reason"),
                rs.getTimestamp("created_at").toInstant()));
    }

    public boolean review(String kind, long id, String status, String reason, String moderator) {
        String table = switch (kind) {
            case "PHOTO" -> "cafeteria_photos";
            case "COMMENT" -> "cafeteria_comments";
            default -> throw new IllegalArgumentException("Unsupported moderation kind");
        };
        return jdbc.getJdbcTemplate().update("UPDATE " + table + " SET moderation_status = ?, moderation_reason = ?, "
                        + "moderation_model = 'HUMAN', moderated_at = ?, moderated_by = ? "
                        + "WHERE id = ? AND moderation_status = 'PENDING_REVIEW'",
                status, reason, Timestamp.from(Instant.now()), moderator, id) == 1;
    }

    public List<CafeteriaCommentPhrase> findPhrases() {
        return jdbc.getJdbcTemplate().query(
                "SELECT id, content, item_order FROM cafeteria_comment_phrases WHERE enabled = TRUE ORDER BY item_order, id",
                (rs, rowNum) -> new CafeteriaCommentPhrase(rs.getLong("id"), rs.getString("content"), rs.getInt("item_order")));
    }

    public void insertPhrase(String content, int itemOrder) {
        jdbc.getJdbcTemplate().update("INSERT INTO cafeteria_comment_phrases (content, item_order, enabled) VALUES (?, ?, TRUE)",
                content, itemOrder);
    }

    public boolean disablePhrase(long id) {
        return jdbc.getJdbcTemplate().update("UPDATE cafeteria_comment_phrases SET enabled = FALSE WHERE id = ? AND enabled = TRUE", id) == 1;
    }

    private static String mediaUrl(String fileName) {
        return fileName == null || fileName.isBlank() ? null : "/api/media/cafeteria/" + fileName;
    }

    private static long requiredKey(KeyHolder keys) {
        Number key = keys.getKey();
        if (key == null) throw new IllegalStateException("Database did not return a cafeteria record ID");
        return key.longValue();
    }

    public record DishRow(long id, String name, String meal, int itemOrder) {}
    public record PhotoRow(long dishId, CafeteriaMenu.Photo photo) {}
    public record CommentRow(long dishId, CafeteriaMenu.Comment comment) {}
}
