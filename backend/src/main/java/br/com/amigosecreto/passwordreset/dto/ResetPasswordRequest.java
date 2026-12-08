package br.com.amigosecreto.passwordreset.dto;

import br.com.amigosecreto.auth.dto.RegisterRequest;
import br.com.amigosecreto.common.validation.MaxUtf8Bytes;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Nova senha com o link (FR-012). A senha segue as regras do cadastro; como a validação do corpo roda antes do
 * serviço, uma senha fora das regras responde {@code 400} sem consumir o link.
 */
public record ResetPasswordRequest(
        @NotBlank(message = CheckResetTokenRequest.TOKEN_MESSAGE)
        @Size(max = 64, message = CheckResetTokenRequest.TOKEN_MESSAGE)
        String token,

        @NotNull(message = RegisterRequest.PASSWORD_MESSAGE)
        @Size(min = 8, max = 64, message = RegisterRequest.PASSWORD_MESSAGE)
        @MaxUtf8Bytes(value = RegisterRequest.PASSWORD_MAX_BYTES, message = RegisterRequest.PASSWORD_BYTES_MESSAGE)
        String password) {

    /** Sem o token nem a senha. */
    @Override
    public String toString() {
        return "ResetPasswordRequest[]";
    }
}
