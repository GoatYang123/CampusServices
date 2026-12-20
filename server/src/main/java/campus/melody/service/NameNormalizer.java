/*
 * Decompiled with CFR 0.152.
 */
package campus.melody.service;

import java.text.Normalizer;
import java.util.Locale;

public final class NameNormalizer {
    private NameNormalizer() {
    }

    public static String normalize(String rawName) {
        if (rawName == null) {
            return "";
        }
        String value = Normalizer.normalize(rawName.strip(), Normalizer.Form.NFKC);
        return value.replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }
}
