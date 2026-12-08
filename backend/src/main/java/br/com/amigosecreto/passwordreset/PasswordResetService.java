package br.com.amigosecreto.passwordreset;

import br.com.amigosecreto.auth.AppUser;
import br.com.amigosecreto.auth.AppUserRepository;
import br.com.amigosecreto.common.RateLimitExceededException;
import br.com.amigosecreto.ratelimit.RateLimitPolicy;
import br.com.amigosecreto.ratelimit.RateLimiter;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Recuperação de senha: pedido do link (sempre aceito, o trabalho vai para depois da resposta), conferência
 * do link e troca da senha. Ordem única de bloqueio: conta → pedido (research R66).
 */
@Service
public class PasswordResetService {

    /** Validade do link (FR-006). */
    public static final Duration VALIDITY = Duration.ofMinutes(30);

    private final ApplicationEventPublisher publisher;
    private final PasswordResetRequestRepository requests;
    private final AppUserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final SessionTerminator sessions;
    private final RateLimiter rateLimiter;
    private final Clock clock;

    public PasswordResetService(
            ApplicationEventPublisher publisher,
            PasswordResetRequestRepository requests,
            AppUserRepository users,
            PasswordEncoder passwordEncoder,
            SessionTerminator sessions,
            RateLimiter rateLimiter,
            Clock clock) {
        this.publisher = publisher;
        this.requests = requests;
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.sessions = sessions;
        this.rateLimiter = rateLimiter;
        this.clock = clock;
    }

    /**
     * Aceita o pedido sem consultar o banco (a resposta é a mesma exista a conta ou não, FR-003). O limite por
     * IP responde 429; o limite por e-mail nunca aparece para quem pede: passado o limite, o pedido é
     * descartado em silêncio.
     */
    public void request(String rawEmail, String clientIp) {
        String email = AppUser.normalizeEmail(rawEmail);
        rateLimiter.consume(RateLimitPolicy.PASSWORD_RESET_IP, clientIp);
        try {
            rateLimiter.consume(RateLimitPolicy.PASSWORD_RESET_EMAIL, email);
        } catch (RateLimitExceededException e) {
            return;
        }
        publisher.publishEvent(new PasswordResetRequested(email));
    }

    /** Confere o link sem consumi-lo (FR-010). */
    @Transactional(readOnly = true)
    public void check(String token, String clientIp) {
        rateLimiter.ensureNotExhausted(RateLimitPolicy.PASSWORD_RESET_TOKEN_FAILURE, clientIp);
        Instant now = clock.instant();
        boolean usable = requests.findByTokenHash(PasswordResetToken.hash(token))
                .filter(found -> found.isUsableAt(now))
                .isPresent();
        if (!usable) {
            throw invalidLink(clientIp);
        }
    }

    /** Troca a senha com o link (FR-012 a FR-015). Tudo ou nada: se algo falhar, o link continua valendo. */
    @Transactional
    public void confirm(String token, String newPassword, String clientIp) {
        rateLimiter.ensureNotExhausted(RateLimitPolicy.PASSWORD_RESET_TOKEN_FAILURE, clientIp);
        String tokenHash = PasswordResetToken.hash(token);
        Instant now = clock.instant();

        Optional<UUID> ownerId = requests.findUserIdByTokenHash(tokenHash);
        if (ownerId.isEmpty()) {
            throw invalidLink(clientIp);
        }
        // Conta primeiro, pedido depois: a mesma ordem do pedido do link
        AppUser user = users.findByIdForUpdate(ownerId.get())
                .filter(found -> !found.isDependent())
                .orElse(null);
        PasswordResetRequest request = user == null
                ? null
                : requests.findByTokenHashForUpdate(tokenHash).orElse(null);
        if (request == null || !request.isUsableAt(now)) {
            throw invalidLink(clientIp);
        }

        request.markUsed(now);
        user.changePassword(passwordEncoder.encode(newPassword));
        requests.changeStatus(user.getId(), PasswordResetStatus.PENDING, PasswordResetStatus.INVALIDATED);
        users.flush();
        sessions.terminateAll(user.getId());
        rateLimiter.resetByKeyPrefix(RateLimitPolicy.LOGIN_FAILURE, user.getEmail() + "|");
        publisher.publishEvent(new PasswordChanged(user, now));
    }

    private ResetLinkInvalidException invalidLink(String clientIp) {
        rateLimiter.consume(RateLimitPolicy.PASSWORD_RESET_TOKEN_FAILURE, clientIp);
        return new ResetLinkInvalidException();
    }
}
