package br.com.amigosecreto.passwordreset.dto;

import br.com.amigosecreto.auth.dto.RegisterRequest;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Pedido do link de redefinição (FR-004): só o formato do e-mail é validado, nunca se a conta existe. */
public record ForgotPasswordRequest(
        @NotBlank(message = RegisterRequest.EMAIL_MESSAGE)
        @Email(message = RegisterRequest.EMAIL_MESSAGE)
        @Size(max = 254, message = RegisterRequest.EMAIL_MESSAGE)
        String email) {

    public ForgotPasswordRequest {
        email = email == null ? null : email.strip();
    }

    @Override
    public String toString() {
        return "ForgotPasswordRequest[]";
    }
}
