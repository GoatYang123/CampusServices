package campus.melody.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@Service
public class TurnstileService {
    private static final Logger log = LoggerFactory.getLogger(TurnstileService.class);

    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;
    private final String siteKey;
    private final String secretKey;
    private final String siteVerifyUrl;
    private final String expectedHostname;
    private final boolean validateAction;
    private final Duration timeout;

    public TurnstileService(ObjectMapper objectMapper,
                            @Value("${campus.turnstile.site-key:}") String siteKey,
                            @Value("${campus.turnstile.secret-key:}") String secretKey,
                            @Value("${campus.turnstile.site-verify-url:https://challenges.cloudflare.com/turnstile/v0/siteverify}") String siteVerifyUrl,
                            @Value("${campus.turnstile.expected-hostname:hbicdg.xin}") String expectedHostname,
                            @Value("${campus.turnstile.validate-action:true}") boolean validateAction,
                            @Value("${campus.turnstile.timeout-seconds:10}") int timeoutSeconds) {
        this.objectMapper = objectMapper;
        this.siteKey = siteKey.strip();
        this.secretKey = secretKey.strip();
        this.siteVerifyUrl = siteVerifyUrl.strip();
        this.expectedHostname = expectedHostname.strip();
        this.validateAction = validateAction;
        this.timeout = Duration.ofSeconds(Math.max(3, Math.min(30, timeoutSeconds)));
        this.httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    }

    public boolean isEnabled() {
        return !siteKey.isEmpty() && !secretKey.isEmpty();
    }

    public String getSiteKey() {
        return siteKey;
    }

    public boolean verify(String token, String expectedAction, String remoteIp) {
        if (!isEnabled() || token == null || token.isBlank() || token.length() > 2048) {
            return false;
        }
        try {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("secret", secretKey);
            payload.put("response", token);
            if (remoteIp != null && !remoteIp.isBlank()) payload.put("remoteip", remoteIp);
            payload.put("idempotency_key", UUID.randomUUID().toString());
            HttpRequest request = HttpRequest.newBuilder(URI.create(siteVerifyUrl))
                    .timeout(timeout)
                    .header("Content-Type", "application/json")
                    .header("Accept", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(
                            objectMapper.writeValueAsString(payload), StandardCharsets.UTF_8))
                    .build();
            HttpResponse<String> response = httpClient.send(request,
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                log.warn("Cloudflare Siteverify returned HTTP {}", response.statusCode());
                return false;
            }
            JsonNode result = objectMapper.readTree(response.body());
            if (!result.path("success").asBoolean(false)) return false;
            if (!expectedHostname.isEmpty()
                    && !expectedHostname.equalsIgnoreCase(result.path("hostname").asText())) {
                return false;
            }
            return !validateAction || expectedAction.equals(result.path("action").asText());
        } catch (Exception ex) {
            log.warn("Cloudflare Siteverify failed with {}", ex.getClass().getSimpleName());
            return false;
        }
    }
}
