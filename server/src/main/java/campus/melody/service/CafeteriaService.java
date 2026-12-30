package campus.melody.service;

import campus.melody.model.CafeteriaCommentPhrase;
import campus.melody.model.CafeteriaMenu;
import campus.melody.model.CafeteriaModerationItem;
import campus.melody.model.CafeteriaWeek;
import campus.melody.repository.CafeteriaRepository;
import campus.melody.repository.OperationLogRepository;
import campus.melody.web.BusinessException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
public class CafeteriaService {
    public static final String APPROVED = "APPROVED";
    public static final String PENDING_REVIEW = "PENDING_REVIEW";
    public static final String REJECTED = "REJECTED";
    private static final ZoneId CAMPUS_ZONE = ZoneId.of("Asia/Shanghai");
    private static final List<String> MEALS = List.of("BREAKFAST", "LUNCH", "DINNER");

    private final CafeteriaRepository cafeteria;
    private final CafeteriaAiService visionAi;
    private final OperationLogRepository logs;

    public CafeteriaService(CafeteriaRepository cafeteria, CafeteriaAiService visionAi, OperationLogRepository logs) {
        this.cafeteria = cafeteria;
        this.visionAi = visionAi;
        this.logs = logs;
    }

    public CafeteriaMenu menu(LocalDate date) {
        LocalDate selected = date == null ? LocalDate.now(CAMPUS_ZONE) : date;
        return cafeteria.findMenuByDate(selected).map(this::withPublicContent).orElse(null);
    }

    public CafeteriaMenu requireMenu(long id) {
        return cafeteria.findMenuById(id).map(this::withPublicContent)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "Menu not found / 未找到该菜单"));
    }

    public CafeteriaWeek week(LocalDate date) {
        LocalDate selected = date == null ? LocalDate.now(CAMPUS_ZONE) : date;
        LocalDate weekStart = selected.with(DayOfWeek.MONDAY);
        List<CafeteriaMenu> days = new ArrayList<>(7);
        for (int i = 0; i < 7; i++) {
            LocalDate menuDate = weekStart.plusDays(i);
            days.add(cafeteria.findMenuByDate(menuDate).map(this::withPublicContent)
                    .orElseGet(() -> emptyMenu(menuDate)));
        }
        return new CafeteriaWeek(weekStart, weekStart.plusDays(6), List.copyOf(days));
    }

    @Transactional
    public WeekSaveResult saveWeek(LocalDate weekStart, List<DayInput> input, String admin) {
        if (weekStart == null || weekStart.getDayOfWeek() != DayOfWeek.MONDAY) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Week start must be a Monday / 每周菜单必须从周一开始");
        }
        validateMenuDate(weekStart);
        validateMenuDate(weekStart.plusDays(6));
        if (input == null || input.size() != 7) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Provide all seven days / 请完整填写周一至周日的菜单");
        }
        List<String> removedFiles = new ArrayList<>();
        int totalDishes = 0;
        for (int i = 0; i < 7; i++) {
            DayInput day = input.get(i);
            LocalDate expectedDate = weekStart.plusDays(i);
            if (day == null || !expectedDate.equals(day.menuDate())) {
                throw new BusinessException(HttpStatus.BAD_REQUEST,
                        "Week days must be consecutive from Monday / 七天日期必须从周一开始连续填写");
            }
            List<DishInput> dishes = mealDishes(day);
            totalDishes += dishes.size();
            var existing = cafeteria.findMenuByDate(expectedDate);
            if (existing.isPresent()) {
                removedFiles.addAll(updateDishInputs(existing.get().id(), dishes));
            } else if (!dishes.isEmpty()) {
                long menuId;
                try {
                    menuId = cafeteria.insertMenu(expectedDate, null, null, null, admin);
                } catch (DuplicateKeyException ex) {
                    throw new BusinessException(HttpStatus.CONFLICT,
                            "This week was changed by another administrator. Reload and try again. / 本周菜单已被其他管理员修改，请重新读取后再保存");
                }
                for (int j = 0; j < dishes.size(); j++) {
                    DishInput dish = dishes.get(j);
                    cafeteria.insertDish(menuId, dish.name(), dish.meal(), j);
                }
            }
        }
        logs.add(admin, "表格保存每周菜单", weekStart + " 至 " + weekStart.plusDays(6) + " · " + totalDishes + " 道菜");
        return new WeekSaveResult(week(weekStart), List.copyOf(removedFiles));
    }

    @Transactional
    public List<String> updateDishes(long menuId, List<String> requestedNames, String admin) {
        CafeteriaMenu menu = requireMenu(menuId);
        List<String> names = cleanDishNames(requestedNames);
        List<DishInput> dishes = names.stream().map(name -> new DishInput("LUNCH", name)).toList();
        List<String> removedFiles = updateDishInputs(menuId, dishes);
        logs.add(admin, "修正每日菜单菜品", menu.menuDate() + " · " + names.size() + " 道菜");
        return removedFiles;
    }

    private List<String> updateDishInputs(long menuId, List<DishInput> dishes) {
        List<CafeteriaRepository.DishRow> existing = cafeteria.findDishes(menuId);
        cafeteria.moveDishOrdersToTemporary(menuId);
        List<String> removedFiles = new ArrayList<>();
        for (String meal : MEALS) {
            List<CafeteriaRepository.DishRow> existingForMeal = existing.stream()
                    .filter(dish -> meal.equals(dish.meal())).toList();
            List<DishInput> requestedForMeal = dishes.stream().filter(dish -> meal.equals(dish.meal())).toList();
            int shared = Math.min(existingForMeal.size(), requestedForMeal.size());
            for (int i = 0; i < shared; i++) {
                DishInput requested = requestedForMeal.get(i);
                cafeteria.updateDish(existingForMeal.get(i).id(), requested.name(), meal, dishes.indexOf(requested));
            }
            for (int i = existingForMeal.size(); i < requestedForMeal.size(); i++) {
                DishInput requested = requestedForMeal.get(i);
                cafeteria.insertDish(menuId, requested.name(), meal, dishes.indexOf(requested));
            }
            for (int i = requestedForMeal.size(); i < existingForMeal.size(); i++) {
                removedFiles.addAll(cafeteria.deleteDish(existingForMeal.get(i).id()));
            }
        }
        cafeteria.touchMenu(menuId);
        return removedFiles;
    }

    private static List<DishInput> mealDishes(DayInput day) {
        if (day.names() != null) {
            return cleanDishNames(day.names(), true).stream().map(name -> new DishInput("LUNCH", name)).toList();
        }
        List<DishInput> dishes = new ArrayList<>();
        addMealDishes(dishes, "BREAKFAST", day.breakfast());
        addMealDishes(dishes, "LUNCH", day.lunch());
        addMealDishes(dishes, "DINNER", day.dinner());
        return dishes;
    }

    private static void addMealDishes(List<DishInput> dishes, String meal, List<String> requested) {
        List<String> names = requested == null ? List.of() : cleanDishNames(requested, true);
        names.forEach(name -> dishes.add(new DishInput(meal, name)));
    }

    @Transactional
    public Map<String, Object> uploadPhoto(long dishId, String studentHash, String studentName,
                                           String fileName, String mime, byte[] imageBytes) {
        requireDish(dishId);
        ForumAiModerator.Decision decision = visionAi.moderatePhoto(imageBytes, mime);
        String status = decision.decision() == ForumAiModerator.DecisionType.APPROVE ? APPROVED : PENDING_REVIEW;
        long id = cafeteria.insertPhoto(dishId, studentHash, studentName, fileName, mime, status,
                decision.reason(), decision.confidence(), decision.model());
        logs.add(studentName, APPROVED.equals(status) ? "AI 通过菜品图片" : "菜品图片转学生审核员", "菜品 #" + dishId + " · 图片 #" + id);
        String message = APPROVED.equals(status)
                ? "Photo approved and published. / 图片已通过 AI 审核并公开"
                : "Photo submitted for student moderator review. / 图片已提交，待学生审核员审核后公开";
        return Map.of("id", id, "dishId", dishId, "moderationStatus", status, "message", message);
    }

    @Transactional
    public Map<String, Object> comment(long dishId, String studentHash, String studentName, String rawContent) {
        requireDish(dishId);
        String content = rawContent == null ? "" : rawContent.strip();
        if (content.isEmpty() || content.codePointCount(0, content.length()) > 200) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Comments must contain 1–200 characters / 评价须为 1–200 个字符");
        }
        boolean preset = phrases().stream().anyMatch(phrase -> normalize(phrase.content()).equals(normalize(content)));
        ForumAiModerator.Decision decision = preset
                ? new ForumAiModerator.Decision(ForumAiModerator.DecisionType.APPROVE,
                    "Preset phrase published directly. / 快捷评价词直接发布。", 1, "SYSTEM_PRESET")
                : visionAi.moderateComment(content);
        String status = decision.decision() == ForumAiModerator.DecisionType.APPROVE ? APPROVED : PENDING_REVIEW;
        long id = cafeteria.insertComment(dishId, studentHash, studentName, content, status,
                decision.reason(), decision.confidence(), decision.model());
        logs.add(studentName, preset ? "快捷评价直接发布" : APPROVED.equals(status) ? "普通评价按宽松规则放行" : "菜品评价转学生审核员",
                "菜品 #" + dishId + " · 评价 #" + id);
        String message = preset ? "Preset comment published. / 快捷评价已直接发布"
                : APPROVED.equals(status) ? "Comment published. / 评价已直接发布"
                : "Comment submitted for student moderator review. / 评价已提交，待学生审核员审核后公开";
        return Map.of("id", id, "dishId", dishId, "moderationStatus", status, "message", message);
    }

    public List<CafeteriaModerationItem> pendingReview() {
        return cafeteria.findPending();
    }

    @Transactional
    public void review(String kind, long id, String decision, String reason, String moderator) {
        String normalizedKind = kind == null ? "" : kind.strip().toUpperCase(Locale.ROOT);
        if (!Set.of("PHOTO", "COMMENT").contains(normalizedKind)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Unsupported moderation type / 不支持的审核类型");
        }
        String status = decision == null ? "" : decision.strip().toUpperCase(Locale.ROOT);
        if (!Set.of(APPROVED, REJECTED).contains(status)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Choose APPROVED or REJECTED / 请选择通过或拒绝");
        }
        String finalReason = reason == null || reason.isBlank()
                ? "Reviewed by a student moderator. / 学生审核员已完成人工审核。" : reason.strip();
        if (finalReason.codePointCount(0, finalReason.length()) > 500) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Moderation reasons are limited to 500 characters / 审核原因最多 500 个字符");
        }
        if (!cafeteria.review(normalizedKind, id, status, finalReason, moderator)) {
            throw new BusinessException(HttpStatus.CONFLICT, "This item was already reviewed or no longer exists / 该内容已审核或不存在");
        }
        logs.add(moderator, (APPROVED.equals(status) ? "人工通过" : "人工拒绝") + ("PHOTO".equals(normalizedKind) ? "菜品图片" : "菜品评价"),
                normalizedKind + " #" + id);
    }

    public List<CafeteriaCommentPhrase> phrases() {
        return cafeteria.findPhrases();
    }

    @Transactional
    public Map<String, Object> importPhrases(List<String> lines, String admin) {
        if (lines == null || lines.size() > 200) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Import 1–200 phrases at a time / 每次最多导入 200 条评价词");
        }
        Set<String> existing = new HashSet<>();
        cafeteria.findPhrases().forEach(phrase -> existing.add(normalize(phrase.content())));
        int order = cafeteria.findPhrases().stream().mapToInt(CafeteriaCommentPhrase::itemOrder).max().orElse(-1) + 1;
        int added = 0;
        int duplicates = 0;
        for (String line : lines) {
            String content = line == null ? "" : line.strip();
            if (content.isEmpty()) continue;
            if (content.codePointCount(0, content.length()) > 40) {
                throw new BusinessException(HttpStatus.BAD_REQUEST, "Each phrase is limited to 40 characters / 每条评价词最多 40 个字符");
            }
            String normalized = normalize(content);
            if (!existing.add(normalized)) {
                duplicates++;
                continue;
            }
            cafeteria.insertPhrase(content, order++);
            added++;
        }
        logs.add(admin, "导入菜品快捷评价词", "新增 " + added + " 条，重复 " + duplicates + " 条");
        return Map.of("addedCount", added, "duplicateCount", duplicates, "phrases", phrases());
    }

    @Transactional
    public void removePhrase(long id, String admin) {
        if (!cafeteria.disablePhrase(id)) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "Phrase not found / 评价词不存在");
        }
        logs.add(admin, "停用菜品快捷评价词", "#" + id);
    }

    private CafeteriaMenu emptyMenu(LocalDate menuDate) {
        return new CafeteriaMenu(null, menuDate, null, null, null, List.of());
    }

    private CafeteriaMenu withPublicContent(CafeteriaMenu shell) {
        List<CafeteriaRepository.DishRow> rows = cafeteria.findDishes(shell.id());
        Map<Long, List<CafeteriaMenu.Photo>> photos = new LinkedHashMap<>();
        cafeteria.findApprovedPhotos(shell.id()).forEach(row -> photos.computeIfAbsent(row.dishId(), key -> new ArrayList<>()).add(row.photo()));
        Map<Long, List<CafeteriaMenu.Comment>> comments = new LinkedHashMap<>();
        cafeteria.findApprovedComments(shell.id()).forEach(row -> comments.computeIfAbsent(row.dishId(), key -> new ArrayList<>()).add(row.comment()));
        List<CafeteriaMenu.Dish> dishes = rows.stream().map(row -> {
            List<CafeteriaMenu.Photo> dishPhotos = photos.getOrDefault(row.id(), List.of());
            String cover = dishPhotos.isEmpty() ? null : dishPhotos.get(0).imageUrl();
            return new CafeteriaMenu.Dish(row.id(), row.name(), row.meal(), dishPhotos.size(), cover,
                    List.copyOf(dishPhotos), List.copyOf(comments.getOrDefault(row.id(), List.of())));
        }).toList();
        return new CafeteriaMenu(shell.id(), shell.menuDate(), shell.sourceImageUrl(), shell.rawText(), shell.updatedAt(), dishes);
    }

    private void requireDish(long dishId) {
        if (!cafeteria.dishExists(dishId)) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "Dish not found / 菜品不存在或已移除");
        }
    }

    private static List<String> cleanDishNames(List<String> input) {
        return cleanDishNames(input, false);
    }

    private static List<String> cleanDishNames(List<String> input, boolean allowEmpty) {
        if (input == null) throw new BusinessException(HttpStatus.BAD_REQUEST, "Dish names are required / 请提供菜品名称");
        LinkedHashMap<String, String> unique = new LinkedHashMap<>();
        for (String value : input) {
            String name = value == null ? "" : value.strip();
            if (name.isEmpty()) continue;
            if (name.codePointCount(0, name.length()) > 120) {
                throw new BusinessException(HttpStatus.BAD_REQUEST, "Dish names are limited to 120 characters / 菜品名称最多 120 个字符");
            }
            unique.putIfAbsent(normalize(name), name);
        }
        if (!allowEmpty && unique.isEmpty()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Each menu needs at least one dish / 每份菜单至少包含一道菜");
        }
        if (unique.size() > 100) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Each menu is limited to 100 distinct dishes / 每天最多 100 道不同菜品");
        }
        return List.copyOf(unique.values());
    }

    private static void validateMenuDate(LocalDate date) {
        LocalDate today = LocalDate.now(CAMPUS_ZONE);
        if (date == null || date.isBefore(today.minusYears(1)) || date.isAfter(today.plusYears(1))) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Menu date must be within one year of today / 菜单日期须在今天前后一年内");
        }
    }

    private static String normalize(String value) {
        return value.strip().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
    }

    public record DayInput(LocalDate menuDate, List<String> names,
                           List<String> breakfast, List<String> lunch, List<String> dinner) {}

    public record DishInput(String meal, String name) {}

    public record WeekSaveResult(CafeteriaWeek week, List<String> removedFiles) {}
}
