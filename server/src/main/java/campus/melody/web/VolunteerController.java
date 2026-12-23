package campus.melody.web;

import campus.melody.service.VolunteerService;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/volunteer")
public class VolunteerController {
    private final VolunteerService volunteers;

    public VolunteerController(VolunteerService volunteers) {
        this.volunteers = volunteers;
    }

    @GetMapping("/tasks")
    public Map<String, Object> list() {
        return ApiResponse.ok(volunteers.list());
    }

    @PostMapping("/tasks")
    public Map<String, Object> create(@Valid @RequestBody TaskRequest request, HttpSession session) {
        return ApiResponse.ok(volunteers.create(session, request.title(), request.description(),
            request.serviceDate(), request.durationHours(), request.reward()));
    }

    @DeleteMapping("/tasks/{id}")
    public Map<String, Object> delete(@PathVariable long id, HttpSession session) {
        volunteers.delete(session, id);
        return ApiResponse.ok(Map.of("deleted", true));
    }

    public record TaskRequest(
        @NotBlank(message="Project title is required / 项目名称必填") @Size(max=120, message="Project title is limited to 120 characters / 项目名称最多 120 个字符") String title,
        @Size(max=2000, message="Description is limited to 2000 characters / 项目说明最多 2000 个字符") String description,
        @NotNull(message="Service date is required / 请选择服务日期") LocalDate serviceDate,
        @NotNull(message="Duration is required / 请填写志愿时长") BigDecimal durationHours,
        @NotBlank(message="Reward is required / 请选择奖励") String reward) {}
}
