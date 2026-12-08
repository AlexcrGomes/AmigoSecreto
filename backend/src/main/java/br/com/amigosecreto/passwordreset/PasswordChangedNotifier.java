package br.com.amigosecreto.passwordreset;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Avisa por e-mail que a senha foi trocada, só depois do commit (não se avisa de uma troca desfeita) e fora
 * da resposta. Falha no envio nunca desfaz a troca (FR-016).
 */
@Component
public class PasswordChangedNotifier {

    private static final Logger log = LoggerFactory.getLogger(PasswordChangedNotifier.class);

    private final PasswordResetMailer mailer;

    public PasswordChangedNotifier(PasswordResetMailer mailer) {
        this.mailer = mailer;
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void on(PasswordChanged event) {
        try {
            mailer.sendPasswordChanged(event.user(), event.changedAt());
        } catch (RuntimeException e) {
            log.warn(
                    "Falha ao enviar o aviso de senha alterada (usuário {}): {}",
                    event.user().getId(),
                    e.getClass().getSimpleName());
        }
    }
}
