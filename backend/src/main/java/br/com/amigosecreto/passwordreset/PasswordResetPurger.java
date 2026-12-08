package br.com.amigosecreto.passwordreset;

import java.time.Clock;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Apaga os pedidos vencidos há mais de um dia (research R70); os recentes ficam para auditoria. */
@Component
public class PasswordResetPurger {

    static final Duration RETENTION = Duration.ofDays(1);

    private static final Logger log = LoggerFactory.getLogger(PasswordResetPurger.class);

    private final PasswordResetRequestRepository requests;
    private final Clock clock;

    public PasswordResetPurger(PasswordResetRequestRepository requests, Clock clock) {
        this.requests = requests;
        this.clock = clock;
    }

    @Scheduled(fixedDelay = 3_600_000, initialDelay = 60_000)
    @Transactional
    public int purge() {
        int deleted = requests.deleteByExpiresAtBefore(clock.instant().minus(RETENTION));
        if (deleted > 0) {
            log.info("Pedidos de redefinição de senha apagados: {}", deleted);
        }
        return deleted;
    }
}
