package br.com.amigosecreto.passwordreset;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;

/**
 * Token do link de redefinição de senha (research R61): 32 bytes de {@link SecureRandom} em base64url, sem
 * preenchimento (43 caracteres). Só o SHA-256 dele em hexadecimal vai para o banco; o valor em claro existe
 * apenas no e-mail e durante a geração.
 */
public final class PasswordResetToken {

    private static final int BYTES = 32;
    private static final SecureRandom RANDOM = new SecureRandom();

    private PasswordResetToken() {}

    public static String generate() {
        byte[] bytes = new byte[BYTES];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /** SHA-256 em hexadecimal minúsculo (64 caracteres) do token recebido. */
    public static String hash(String token) {
        if (token == null || token.isBlank()) {
            throw new IllegalArgumentException("token vazio");
        }
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            // SHA-256 é exigido em toda JVM
            throw new IllegalStateException(e);
        }
    }
}
