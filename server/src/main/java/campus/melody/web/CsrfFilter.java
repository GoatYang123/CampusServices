package campus.melody.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Set;

@Component
public class CsrfFilter extends OncePerRequestFilter {
    private static final Set<String> SAFE_METHODS = Set.of("GET", "HEAD", "OPTIONS", "TRACE");

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        boolean loginRequest = path.equals("/api/auth/student/login")
                || path.equals("/api/auth/student/register")
                || path.equals("/api/auth/admin/login");
        if (!path.startsWith("/api/") || SAFE_METHODS.contains(request.getMethod()) || loginRequest) {
            filterChain.doFilter(request, response);
            return;
        }
        HttpSession session = request.getSession(false);
        String expected = session == null ? null : (String) session.getAttribute(AuthSupport.CSRF_TOKEN);
        String actual = request.getHeader("X-CSRF-Token");
        if (expected == null || actual == null || !MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8), actual.getBytes(StandardCharsets.UTF_8))) {
            boolean sessionExpired = expected == null;
            response.setStatus(sessionExpired ? HttpServletResponse.SC_UNAUTHORIZED : HttpServletResponse.SC_FORBIDDEN);
            response.setContentType("application/json;charset=UTF-8");
            response.getWriter().write(sessionExpired
                    ? "{\"success\":false,\"message\":\"Your session has expired. Please sign in again. / 登录状态已失效，请重新登录\"}"
                    : "{\"success\":false,\"message\":\"安全校验失败，请刷新页面后重试\"}");
            return;
        }
        filterChain.doFilter(request, response);
    }
}
