package com.hydroyura.eta.exercise.domain.interactive;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Objects;

/**
 * SHA-256-хэш токена ссылки (hex). В БД хранится только хэш, чтобы утечка дампа не
 * раскрывала живые ссылки; поиск записи при доступе выполняется по хэшу.
 */
public final class TokenHasher {

    private static final String ALGORITHM = "SHA-256";

    public String hash(String token) {
        Objects.requireNonNull(token, "token must not be null");
        try {
            var digest = MessageDigest.getInstance(ALGORITHM);
            return HexFormat.of().formatHex(digest.digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 digest is not available", e);
        }
    }
}
