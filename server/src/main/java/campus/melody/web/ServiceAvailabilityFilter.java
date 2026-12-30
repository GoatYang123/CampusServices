package campus.melody.web;

import campus.melody.model.AppSettings;
import campus.melody.repository.SettingsRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

@Component
public class ServiceAvailabilityFilter extends OncePerRequestFilter {
    private final SettingsRepository settings;

    public ServiceAvailabilityFilter(SettingsRepository settings) {
        this.settings = settings;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        return !(path.startsWith("/api/songs") || path.startsWith("/api/song-moderation")
                || path.startsWith("/api/music") || path.startsWith("/api/admin/songs")
                || path.startsWith("/api/volunteer") || path.startsWith("/api/cafeteria")
                || path.startsWith("/api/admin/cafeteria") || path.startsWith("/api/gpa"));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String path = request.getRequestURI();
        AppSettings current = settings.get();
        String service = null;
        if ((path.startsWith("/api/songs") || path.startsWith("/api/song-moderation")
                || path.startsWith("/api/music") || path.startsWith("/api/admin/songs")) && !current.melodyOpen()) {
            service = "Melody / 点歌台";
        } else if (path.startsWith("/api/volunteer") && !current.volunteerOpen()) {
            service = "Volunteer service / 志愿服务";
        } else if ((path.startsWith("/api/cafeteria") || path.startsWith("/api/admin/cafeteria")) && !current.cafeteriaOpen()) {
            service = "Cafeteria / 食堂每日菜品";
        } else if (path.startsWith("/api/gpa") && !current.gpaOpen()) {
            service = "GPA calculator / 成绩计算器";
        }
        if (service != null) {
            response.setStatus(HttpStatus.SERVICE_UNAVAILABLE.value());
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            response.setContentType("application/json;charset=UTF-8");
            response.setHeader("Cache-Control", "no-store");
            response.getWriter().write("{\"success\":false,\"message\":\"" + service + " is temporarily unavailable / 该栏目已下架，恢复前暂不可用\"}");
            return;
        }
        chain.doFilter(request, response);
    }
}
