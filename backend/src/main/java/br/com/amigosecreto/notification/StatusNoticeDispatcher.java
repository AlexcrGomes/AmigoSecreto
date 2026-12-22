package br.com.amigosecreto.notification;

import br.com.amigosecreto.auth.AppUser;
import br.com.amigosecreto.auth.AppUserRepository;
import br.com.amigosecreto.events.GroupEvents.DrawUndoneEvent;
import br.com.amigosecreto.events.GroupEvents.GroupDrawnEvent;
import br.com.amigosecreto.events.GroupEvents.GroupFinishedEvent;
import br.com.amigosecreto.group.SecretGroup;
import br.com.amigosecreto.group.SecretGroupRepository;
import br.com.amigosecreto.mail.MailFailures;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionOperations;

/**
 * Entrega os avisos da fila (research R77): reserva um lote, envia fora de qualquer transação e grava o
 * resultado. É acordado depois do commit de cada mudança de status, e uma tarefa periódica cobre as novas
 * tentativas e o que sobrou de um reinício. Log só com IDs e a classe da exceção (FR-018).
 */
@Component
public class StatusNoticeDispatcher {

    static final int BATCH_SIZE = 20;
    static final int MAX_CONCURRENT_SENDS = 4;

    /** Muito acima do pior caso de um lote: passou disso, quem enviava caiu. */
    static final Duration INTERRUPTED_AFTER = Duration.ofMinutes(10);

    private static final Logger log = LoggerFactory.getLogger(StatusNoticeDispatcher.class);

    private final StatusNoticeRepository notices;
    private final AppUserRepository users;
    private final SecretGroupRepository groups;
    private final StatusNoticeMailer mailer;
    private final Clock clock;
    private final TransactionOperations transaction;
    private final Semaphore sends = new Semaphore(MAX_CONCURRENT_SENDS);

    public StatusNoticeDispatcher(
            StatusNoticeRepository notices,
            AppUserRepository users,
            SecretGroupRepository groups,
            StatusNoticeMailer mailer,
            Clock clock,
            TransactionOperations transaction) {
        this.notices = notices;
        this.users = users;
        this.groups = groups;
        this.mailer = mailer;
        this.clock = clock;
        this.transaction = transaction;
    }

    @Async
    @TransactionalEventListener(
            phase = TransactionPhase.AFTER_COMMIT,
            classes = {GroupDrawnEvent.class, DrawUndoneEvent.class, GroupFinishedEvent.class})
    public void onStatusChanged() {
        dispatchDue();
    }

    /** {@code fixedRate}: roda em thread própria, sem segurar as outras tarefas agendadas. */
    @Scheduled(fixedRate = 15_000, initialDelay = 15_000)
    public void run() {
        Instant before = clock.instant().minus(INTERRUPTED_AFTER);
        Integer interrupted = transaction.execute(status -> notices.failInterrupted(before));
        if (interrupted != null && interrupted > 0) {
            log.warn("Avisos de status interrompidos no meio do envio: {}", interrupted);
        }
        dispatchDue();
    }

    /** Envia tudo o que está pronto; volta quando a fila acaba. */
    public void dispatchDue() {
        List<StatusNotice> batch;
        do {
            batch = transaction.execute(status -> claimBatch());
            if (batch == null || batch.isEmpty()) {
                return;
            }
            try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
                batch.forEach(notice -> executor.submit(() -> deliverWithLimit(notice)));
            }
        } while (batch.size() == BATCH_SIZE);
    }

    private List<StatusNotice> claimBatch() {
        Instant now = clock.instant();
        List<StatusNotice> due = notices.lockDue(now, BATCH_SIZE);
        due.forEach(notice -> notice.claim(now));
        return due;
    }

    private void deliverWithLimit(StatusNotice notice) {
        sends.acquireUninterruptibly();
        try {
            save(notice.getId(), deliver(notice));
        } catch (RuntimeException e) {
            // Fica em SENDING e é encerrado como interrompido; os outros avisos seguem
            log.warn(
                    "Falha ao processar o aviso de status {}: {}",
                    notice.getId(),
                    e.getClass().getSimpleName());
        } finally {
            sends.release();
        }
    }

    /** Envia e devolve o que gravar no aviso. */
    private Consumer<StatusNotice> deliver(StatusNotice notice) {
        if (notice.isExpiredAt(clock.instant())) {
            return StatusNotice::markFailed;
        }
        AppUser user = users.findById(notice.getUserId()).orElse(null);
        SecretGroup group = groups.findById(notice.getGroupId()).orElse(null);
        if (user == null || group == null || !user.isStatusEmailEnabled() || !mailer.available()) {
            return StatusNotice::markSkipped;
        }
        try {
            mailer.send(user, StatusNoticeContent.of(notice.getType(), group.getId(), group.getName()));
            return StatusNotice::markSent;
        } catch (RuntimeException e) {
            boolean retryable = MailFailures.isRetryable(e);
            log.warn(
                    "Falha ao enviar o aviso de status {} por e-mail ({}): {}",
                    notice.getId(),
                    retryable ? "nova tentativa depois" : "sem nova tentativa",
                    e.getClass().getSimpleName());
            return retryable ? sent -> sent.retryLater(clock.instant()) : StatusNotice::markFailed;
        }
    }

    private void save(UUID noticeId, Consumer<StatusNotice> result) {
        // Vazio se o grupo ou a conta foi apagado enquanto o aviso saía
        transaction.executeWithoutResult(status -> notices.findById(noticeId).ifPresent(result));
    }
}
