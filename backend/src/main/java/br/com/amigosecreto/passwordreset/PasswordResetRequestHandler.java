package br.com.amigosecreto.passwordreset;

import br.com.amigosecreto.auth.AppUser;
import br.com.amigosecreto.auth.AppUserRepository;
import java.time.Clock;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionOperations;

/**
 * Faz, depois de a resposta já ter saído, o que o pedido de link exige (research R63): procura a conta,
 * invalida o link anterior, grava o novo (só o hash) e envia o e-mail. Para e-mail sem conta (ou de
 * dependente) não faz nada. A conta é bloqueada antes do pedido, a mesma ordem da confirmação (research R66).
 */
@Component
public class PasswordResetRequestHandler {

    private static final Logger log = LoggerFactory.getLogger(PasswordResetRequestHandler.class);

    private final AppUserRepository users;
    private final PasswordResetRequestRepository requests;
    private final PasswordResetMailer mailer;
    private final Clock clock;
    private final TransactionOperations transaction;

    public PasswordResetRequestHandler(
            AppUserRepository users,
            PasswordResetRequestRepository requests,
            PasswordResetMailer mailer,
            Clock clock,
            TransactionOperations transaction) {
        this.users = users;
        this.requests = requests;
        this.mailer = mailer;
        this.clock = clock;
        this.transaction = transaction;
    }

    @Async
    @EventListener
    public void on(PasswordResetRequested event) {
        Created created = transaction.execute(status -> createRequest(event.email()));
        if (created == null) {
            return;
        }
        // Depois do commit: não se envia link de um pedido que não foi gravado
        try {
            mailer.sendResetLink(created.user(), created.token());
        } catch (RuntimeException e) {
            // Nunca o token, o e-mail nem a mensagem da exceção (FR-017); o pedido fica e a pessoa pode pedir de novo
            log.warn(
                    "Falha ao enviar o e-mail de redefinição de senha (usuário {}): {}",
                    created.user().getId(),
                    e.getClass().getSimpleName());
        }
    }

    private Created createRequest(String email) {
        Optional<AppUser> found = users.findByEmailForUpdate(email).filter(user -> !user.isDependent());
        if (found.isEmpty()) {
            return null;
        }
        AppUser user = found.get();
        String token = PasswordResetToken.generate();
        requests.changeStatus(user.getId(), PasswordResetStatus.PENDING, PasswordResetStatus.INVALIDATED);
        requests.saveAndFlush(new PasswordResetRequest(
                user.getId(), PasswordResetToken.hash(token), clock.instant(), PasswordResetService.VALIDITY));
        return new Created(user, token);
    }

    private record Created(AppUser user, String token) {

        /** Sem o token. */
        @Override
        public String toString() {
            return "Created[]";
        }
    }
}
