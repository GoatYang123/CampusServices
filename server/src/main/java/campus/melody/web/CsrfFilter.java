/*
 * Decompiled with CFR 0.152.
 *
 * Could not load the following classes:
 *  jakarta.servlet.FilterChain
 *  jakarta.servlet.ServletException
 *  jakarta.servlet.ServletRequest
 *  jakarta.servlet.ServletResponse
 *  jakarta.servlet.http.HttpServletRequest
 *  jakarta.servlet.http.HttpServletResponse
 *  jakarta.servlet.http.HttpSession
 *  org.springframework.stereotype.Component
 *  org.springframework.web.filter.OncePerRequestFilter
 */
package campus.melody.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Set;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
public class CsrfFilter
extends OncePerRequestFilter {
    private static final Set<String> SAFE_METHODS = Set.of("GET", "HEAD", "OPTIONS", "TRACE");

    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain) throws ServletException, IOException {
        boolean loginRequest;
        String path = request.getRequestURI().substring(request.getContextPath().length());
        boolean bl = loginRequest = path.equals("/api/auth/student/login") || path.equals("/api/auth/student/register") || path.equals("/api/auth/admin/login") || path.equals("/api/auth/teacher/login");
        if (!path.startsWith("/api/") || SAFE_METHODS.contains(request.getMethod()) || loginRequest) {
            filterChain.doFilter((ServletRequest)request, (ServletResponse)response);
            return;
        }
        HttpSession session = request.getSession(false);
        String expected = session == null ? null : (String)session.getAttribute("CSRF_TOKEN");
        String actual = request.getHeader("X-CSRF-Token");
        if (expected == null || actual == null || !MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8), actual.getBytes(StandardCharsets.UTF_8))) {
            boolean sessionExpired = expected == null;
            response.setStatus(sessionExpired ? 401 : 403);
            response.setContentType("application/json;charset=UTF-8");
            response.getWriter().write(sessionExpired ? "{\"success\":false,\"message\":\"Your session has expired. Please sign in again. / \u767b\u5f55\u72b6\u6001\u5df2\u5931\u6548\uff0c\u8bf7\u91cd\u65b0\u767b\u5f55\"}" : "{\"success\":false,\"message\":\"\u5b89\u5168\u6821\u9a8c\u5931\u8d25\uff0c\u8bf7\u5237\u65b0\u9875\u9762\u540e\u91cd\u8bd5\"}");
            return;
        }
        filterChain.doFilter((ServletRequest)request, (ServletResponse)response);
    }
}
