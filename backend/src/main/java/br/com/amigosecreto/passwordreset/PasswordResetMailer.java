package br.com.amigosecreto.passwordreset;

import br.com.amigosecreto.auth.AppUser;
import java.time.Instant;

/**
 * Envio das duas mensagens da recuperação de senha (research R64). Quem chama trata a falha: o envio roda
 * depois da resposta, então um erro vira log (sem link nem e-mail) e a pessoa pode pedir de novo.
 */
public interface PasswordResetMailer {

    /** O link {@code <URL pública>/redefinir-senha#token=<token>}; o token em claro só existe nesta mensagem. */
    void sendResetLink(AppUser user, String token);

    /** Aviso de que a senha foi trocada, sem a senha e sem link (FR-015). */
    void sendPasswordChanged(AppUser user, Instant changedAt);
}
