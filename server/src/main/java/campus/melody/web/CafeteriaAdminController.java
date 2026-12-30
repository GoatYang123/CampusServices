package campus.melody.web;

import campus.melody.service.CafeteriaService;
import campus.melody.service.MediaStorageService;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@RestController
@RequestMapping("/api/admin/cafeteria")
public class CafeteriaAdminController {
    private final CafeteriaService cafeteria;
    private final MediaStorageService media;

    public CafeteriaAdminController(CafeteriaService cafeteria, MediaStorageService media) {
        this.cafeteria = cafeteria;
        this.media = media;
    }

    @GetMapping("/menu")
    public Map<String, Object> menu(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            HttpSession session) {
        AuthSupport.requireAdmin(session);
        return ApiResponse.ok(cafeteria.menu(date));
    }

    @GetMapping("/week")
    public Map<String, Object> week(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            HttpSession session) {
        AuthSupport.requireAdmin(session);
        return ApiResponse.ok(cafeteria.week(date));
    }

    @PutMapping("/week")
    public Map<String, Object> saveWeek(@Valid @RequestBody WeekUpdateRequest request, HttpSession session) {
        String admin = AuthSupport.requireAdmin(session);
        List<CafeteriaService.DayInput> days = request.days().stream()
                .map(day -> new CafeteriaService.DayInput(day.menuDate(), day.names(),
                        day.breakfast(), day.lunch(), day.dinner()))
                .toList();
        CafeteriaService.WeekSaveResult result = cafeteria.saveWeek(request.weekStart(), days, admin);
        result.removedFiles().forEach(media::discardCafeteriaMedia);
        return ApiResponse.ok(result.week());
    }

    @PatchMapping("/menus/{menuId}/dishes")
    public Map<String, Object> updateDishes(@PathVariable long menuId,
                                            @Valid @RequestBody DishUpdateRequest request,
                                            HttpSession session) {
        String admin = AuthSupport.requireAdmin(session);
        List<String> removedFiles = cafeteria.updateDishes(menuId, request.names(), admin);
        removedFiles.forEach(media::discardCafeteriaMedia);
        return ApiResponse.ok(cafeteria.requireMenu(menuId));
    }

    @GetMapping("/phrases")
    public Map<String, Object> phrases(HttpSession session) {
        AuthSupport.requireAdmin(session);
        return ApiResponse.ok(cafeteria.phrases());
    }

    @PostMapping(value = "/phrases/import", consumes = "multipart/form-data")
    public Map<String, Object> importPhrases(@RequestParam("file") MultipartFile file, HttpSession session) {
        String admin = AuthSupport.requireAdmin(session);
        String fileName = file.getOriginalFilename();
        if (file.isEmpty() || fileName == null || !fileName.toLowerCase(Locale.ROOT).endsWith(".txt")) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Choose a non-empty UTF-8 TXT file / 请选择非空 UTF-8 TXT 文件");
        }
        if (file.getSize() > 1_000_000) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "TXT files are limited to 1 MB / TXT 文件不能超过 1 MB");
        }
        List<String> lines = decodeUtf8(file).lines().toList();
        return ApiResponse.ok(cafeteria.importPhrases(lines, admin));
    }

    @DeleteMapping("/phrases/{id}")
    public Map<String, Object> removePhrase(@PathVariable long id, HttpSession session) {
        String admin = AuthSupport.requireAdmin(session);
        cafeteria.removePhrase(id, admin);
        return ApiResponse.ok(Map.of("deleted", true));
    }

    private static String decodeUtf8(MultipartFile file) {
        try {
            return StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(file.getBytes())).toString();
        } catch (CharacterCodingException ex) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "The TXT file must use UTF-8 encoding / TXT 文件必须使用 UTF-8 编码");
        } catch (IOException ex) {
            throw new BusinessException(HttpStatus.INTERNAL_SERVER_ERROR, "Could not read the uploaded file / 无法读取上传文件");
        }
    }

    public record WeekUpdateRequest(
            @NotNull(message = "Week start is required / 请选择每周开始日期") LocalDate weekStart,
            @NotEmpty(message = "Provide all seven days / 请提供完整七天")
            @Size(min = 7, max = 7, message = "Provide exactly seven days / 必须提供完整七天") List<@Valid WeekDayRequest> days) {}

    public record WeekDayRequest(
            @NotNull(message = "Menu date is required / 请提供菜品日期") LocalDate menuDate,
            @Size(max = 100, message = "Each meal is limited to 100 dishes / 每个餐段最多 100 道菜") List<String> names,
            @Size(max = 100, message = "Breakfast is limited to 100 dishes / 早餐最多 100 道菜") List<String> breakfast,
            @Size(max = 100, message = "Lunch is limited to 100 dishes / 午餐最多 100 道菜") List<String> lunch,
            @Size(max = 100, message = "Dinner is limited to 100 dishes / 晚餐最多 100 道菜") List<String> dinner) {}

    public record DishUpdateRequest(
            @NotEmpty(message = "Dish names are required / 请提供菜品名称")
            @Size(max = 100, message = "Each menu is limited to 100 dishes / 每份菜单最多 100 道菜") List<String> names) {}
}
