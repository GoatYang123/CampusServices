/*
 * Decompiled with CFR 0.152.
 *
 * Could not load the following classes:
 *  jakarta.servlet.http.HttpSession
 *  org.springframework.web.bind.annotation.GetMapping
 *  org.springframework.web.bind.annotation.PostMapping
 *  org.springframework.web.bind.annotation.RequestBody
 *  org.springframework.web.bind.annotation.RestController
 */
package campus.melody.web;

import campus.melody.service.UpdateLogService;
import campus.melody.web.ApiResponse;
import campus.melody.web.AuthSupport;
import jakarta.servlet.http.HttpSession;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class UpdateController {
    private final UpdateLogService updates;

    public UpdateController(UpdateLogService updateLogService) {
        this.updates = updateLogService;
    }

    @GetMapping(value={"/api/updates/latest"})
    public Map<String, Object> latest() {
        return ApiResponse.ok(this.updates.latest());
    }

    @GetMapping(value={"/api/admin/updates"})
    public Map<String, Object> history(HttpSession httpSession) {
        AuthSupport.requireAdmin(httpSession);
        return ApiResponse.ok(this.updates.history());
    }

    @PostMapping(value={"/api/admin/updates"})
    public Map<String, Object> publish(@RequestBody UpdateLogService.Release release, HttpSession httpSession) {
        String string = AuthSupport.requireAdmin(httpSession);
        return ApiResponse.ok(this.updates.publish(release, string));
    }
}
