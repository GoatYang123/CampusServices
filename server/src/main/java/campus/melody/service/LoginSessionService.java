/*
 * Decompiled with CFR 0.152.
 *
 * Could not load the following classes:
 *  jakarta.servlet.http.HttpSession
 *  jakarta.servlet.http.HttpSessionEvent
 *  jakarta.servlet.http.HttpSessionListener
 *  org.springframework.stereotype.Component
 */
package campus.melody.service;

import jakarta.servlet.http.HttpSession;
import jakarta.servlet.http.HttpSessionEvent;
import jakarta.servlet.http.HttpSessionListener;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

@Component
public class LoginSessionService
implements HttpSessionListener {
    private final Map<String, HttpSession> activeSessions = new ConcurrentHashMap<String, HttpSession>();
    private final Map<String, String> accountBySessionId = new ConcurrentHashMap<String, String>();

    /*
     * WARNING - Removed try catching itself - possible behaviour change.
     */
    public void replace(String accountKey, HttpSession session) {
        HttpSession previous;
        LoginSessionService loginSessionService = this;
        synchronized (loginSessionService) {
            previous = this.activeSessions.put(accountKey, session);
            this.accountBySessionId.put(session.getId(), accountKey);
        }
        if (previous != null && !previous.getId().equals(session.getId())) {
            try {
                previous.invalidate();
            }
            catch (IllegalStateException illegalStateException) {
                // empty catch block
            }
        }
    }

    public void sessionDestroyed(HttpSessionEvent event) {
        HttpSession session = event.getSession();
        String accountKey = this.accountBySessionId.remove(session.getId());
        if (accountKey != null) {
            this.activeSessions.remove(accountKey, session);
        }
    }
}
