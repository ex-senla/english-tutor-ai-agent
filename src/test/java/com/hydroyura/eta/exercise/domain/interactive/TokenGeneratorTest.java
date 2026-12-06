package com.hydroyura.eta.exercise.domain.interactive;

import java.security.SecureRandom;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TokenGeneratorTest {

    private final TokenGenerator generator = new TokenGenerator(new SecureRandom());

    private final TokenHasher hasher = new TokenHasher();

    @Test
    void shouldGenerateUrlSafe43CharToken() {
        var token = generator.generate();

        assertThat(token).hasSize(43);
        assertThat(token).matches("^[A-Za-z0-9_-]+$");
    }

    @Test
    void shouldGenerateManyUniqueTokens() {
        var seen = new HashSet<String>();
        for (var i = 0; i < 10_000; i++) {
            assertThat(seen.add(generator.generate())).isTrue();
        }
    }

    @Test
    void hashShouldBeDeterministicAndHex64() {
        var token = generator.generate();
        var first = hasher.hash(token);
        var second = hasher.hash(token);

        assertThat(first).isEqualTo(second);
        assertThat(first).hasSize(64);
        assertThat(first).matches("^[0-9a-f]{64}$");
    }

    @Test
    void hashShouldDifferForDifferentTokens() {
        var tokens = Set.of("a", "b", "c");

        var hashes = new HashSet<String>();
        tokens.forEach(token -> hashes.add(hasher.hash(token)));
        assertThat(hashes).hasSize(tokens.size());
    }
}
