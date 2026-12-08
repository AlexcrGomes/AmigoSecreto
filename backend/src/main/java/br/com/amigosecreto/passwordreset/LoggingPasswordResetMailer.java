package br.com.amigosecreto.passwordreset;

import br.com.amigosecreto.auth.AppUser;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Usado quando {@code MAIL_HOST} está vazio: o app sobe, mas nada é enviado. Só avisa no log, nunca com o
 * link, o token ou o e-mail da pessoa (FR-017).
 */
public class LoggingPasswordResetMailer implements PasswordResetMailer {

    private static final Logger log = LoggerFactory.getLogger(LoggingPasswordResetMailer.class);

    @Override
    public void sendResetLink(AppUser user, String token) {
        log.warn("E-mail não configurado: a mensagem de redefinição de senha não foi enviada (defina MAIL_HOST).");
    }

    @Override
    public void sendPasswordChanged(AppUser user, Instant changedAt) {
        log.warn("E-mail não configurado: o aviso de senha alterada não foi enviado (defina MAIL_HOST).");
    }
}
