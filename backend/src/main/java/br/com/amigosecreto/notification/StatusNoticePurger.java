package br.com.amigosecreto.notification;

import java.time.Clock;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Apaga, uma vez por dia, os avisos encerrados há mais de 7 dias (research R89). */
@Component
public class StatusNoticePurger {

    static final Duration RETENTION = Duration.ofDays(7);

    private static final Logger log = LoggerFactory.getLogger(StatusNoticePurger.class);

    private final StatusNoticeRepository notices;
    private final Clock clock;

    public StatusNoticePurger(StatusNoticeRepository notices, Clock clock) {
        this.notices = notices;
        this.clock = clock;
    }

    @Scheduled(fixedDelay = 86_400_000, initialDelay = 120_000)
    @Transactional
    public int purge() {
        int deleted = notices.deleteFinishedBefore(clock.instant().minus(RETENTION));
        if (deleted > 0) {
            log.info("Avisos de status antigos apagados: {}", deleted);
        }
        return deleted;
    }
}
