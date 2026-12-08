package br.com.amigosecreto.passwordreset.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Conferir se o link ainda vale, sem consumi-lo (FR-010). O token vem no corpo, nunca em URL. */
public record CheckResetTokenRequest(
        @NotBlank(message = TOKEN_MESSAGE) @Size(max = 64, message = TOKEN_MESSAGE)
        String token) {

    public static final String TOKEN_MESSAGE = "Informe o link de redefinição.";

    /** Sem o token. */
    @Override
    public String toString() {
        return "CheckResetTokenRequest[]";
    }
}
