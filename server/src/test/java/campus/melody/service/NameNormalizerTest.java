package campus.melody.service;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class NameNormalizerTest {
    @Test
    void normalizesWhitespaceFullWidthCharactersAndLatinCase() {
        assertThat(NameNormalizer.normalize("  张　三  ")).isEqualTo("张 三");
        assertThat(NameNormalizer.normalize("  Alice   Smith ")).isEqualTo("alice smith");
        assertThat(NameNormalizer.normalize(null)).isEmpty();
    }
}
