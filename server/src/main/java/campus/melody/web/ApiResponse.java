/*
 * Decompiled with CFR 0.152.
 */
package campus.melody.web;

import java.util.LinkedHashMap;
import java.util.Map;

public final class ApiResponse {
    private ApiResponse() {
    }

    public static Map<String, Object> ok(Object data) {
        LinkedHashMap<String, Object> body = new LinkedHashMap<String, Object>();
        body.put("success", true);
        body.put("data", data);
        return body;
    }
}
