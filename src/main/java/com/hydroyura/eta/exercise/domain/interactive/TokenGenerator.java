package com.hydroyura.eta.exercise.domain.interactive;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.Objects;

/**
 * Генератор не-угадываемого токена ссылки: 32 байта {@code SecureRandom}, кодированные
 * в URL-safe Base64 без паддинга (43 символа, 256 бит энтропии).
 */
public final class TokenGenerator {

    private static final int TOKEN_BYTES = 32;

    private final SecureRandom secureRandom;

    public TokenGenerator(SecureRandom secureRandom) {
        this.secureRandom = Objects.requireNonNull(secureRandom, "secureRandom must not be null");
    }

    public String generate() {
        var bytes = new byte[TOKEN_BYTES];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
