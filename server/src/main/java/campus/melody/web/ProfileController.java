package campus.melody.web;

import campus.melody.service.ProfileService;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.Map;

@RestController
@RequestMapping("/api/profile")
public class ProfileController {
    private final ProfileService profiles;

    public ProfileController(ProfileService profiles) {
        this.profiles = profiles;
    }

    @GetMapping
    public Map<String, Object> get(HttpSession session) {
        AuthSupport.StudentIdentity student = AuthSupport.requireStudent(session);
        return ApiResponse.ok(profiles.get(student.hash()));
    }

    @PatchMapping
    public Map<String, Object> save(@Valid @RequestBody ProfileRequest body, HttpSession session) {
        AuthSupport.StudentIdentity student = AuthSupport.requireStudent(session);
        return ApiResponse.ok(profiles.save(student.hash(), body.birthDate(), body.signature()));
    }

    public record ProfileRequest(LocalDate birthDate,
                                 @Size(max = 160, message = "Signature is limited to 160 characters / 个性签名最多 160 个字符")
                                 String signature) {
    }
}
