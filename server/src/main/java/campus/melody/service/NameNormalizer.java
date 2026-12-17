package campus.melody.service;

import java.text.Normalizer;
import java.util.Locale;

public final class NameNormalizer {
    private NameNormalizer() {
    }

    /** 去除首尾空白、合并连续空白、兼容全角字符，并忽略拉丁字母大小写。 */
    public static String normalize(String rawName) {
        if (rawName == null) {
            return "";
        }
        String value = Normalizer.normalize(rawName.strip(), Normalizer.Form.NFKC);
        return value.replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }
}
