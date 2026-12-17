package campus.melody.service;

import jakarta.servlet.http.HttpSession;
import jakarta.servlet.http.HttpSessionEvent;
import jakarta.servlet.http.HttpSessionListener;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** 每个账号仅保留最新会话，旧会话在新账号登录成功时立即失效。 */
@Component
public class LoginSessionService implements HttpSessionListener {
    private final Map<String, HttpSession> activeSessions = new ConcurrentHashMap<>();
    private final Map<String, String> accountBySessionId = new ConcurrentHashMap<>();

    public void replace(String accountKey, HttpSession session) {
        HttpSession previous;
        synchronized (this) {
            previous = activeSessions.put(accountKey, session);
            accountBySessionId.put(session.getId(), accountKey);
        }
        if (previous != null && !previous.getId().equals(session.getId())) {
            try {
                previous.invalidate();
            } catch (IllegalStateException ignored) {
                // 旧会话已过期或被注销，不影响新会话登录。
            }
        }
    }

    @Override
    public void sessionDestroyed(HttpSessionEvent event) {
        HttpSession session = event.getSession();
        String accountKey = accountBySessionId.remove(session.getId());
        if (accountKey != null) {
            activeSessions.remove(accountKey, session);
        }
    }
}
