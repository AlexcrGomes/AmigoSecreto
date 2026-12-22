package br.com.amigosecreto.notification;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.data.domain.Persistable;

/**
 * Aviso de uma mudança de status a uma pessoa (tabela {@code status_notice}, migração V10). Guarda só IDs e o
 * tipo da mudança: nunca nomes, textos nem pares do sorteio (Constituição I).
 */
@Entity
@Table(name = "status_notice")
public class StatusNotice implements Persistable<UUID> {

    /** Depois disso o aviso não interessa mais e não é enviado. */
    static final Duration MAX_AGE = Duration.ofHours(24);

    /** Espera antes de cada nova tentativa; acabou a lista, o aviso falhou de vez (research R77). */
    private static final List<Duration> RETRY_DELAYS = List.of(Duration.ofSeconds(30), Duration.ofMinutes(2));

    @Id
    private UUID id;

    @Column(name = "group_id", nullable = false)
    private UUID groupId;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 12)
    private StatusNoticeType type;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 8)
    private StatusNoticeStatus status;

    @Column(name = "attempts", nullable = false)
    private short attempts;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "next_attempt_at", nullable = false)
    private Instant nextAttemptAt;

    /** Quando foi reservado para envio; preenchido só em {@code SENDING}. */
    @Column(name = "claimed_at")
    private Instant claimedAt;

    /** O ID é gerado pela aplicação: sem isso o Spring Data faria um SELECT antes de cada INSERT. */
    @Transient
    private boolean isNew = true;

    protected StatusNotice() {}

    public StatusNotice(UUID groupId, UUID userId, StatusNoticeType type, Instant now) {
        this.id = UUID.randomUUID();
        this.groupId = Objects.requireNonNull(groupId, "groupId");
        this.userId = Objects.requireNonNull(userId, "userId");
        this.type = Objects.requireNonNull(type, "type");
        this.status = StatusNoticeStatus.PENDING;
        this.createdAt = Objects.requireNonNull(now, "now");
        this.nextAttemptAt = now;
    }

    /** Reserva o aviso para um único entregador. */
    public void claim(Instant now) {
        if (status != StatusNoticeStatus.PENDING) {
            throw new IllegalStateException("Só um aviso pendente pode ser reservado");
        }
        this.status = StatusNoticeStatus.SENDING;
        this.claimedAt = Objects.requireNonNull(now, "now");
    }

    public void markSent() {
        finish(StatusNoticeStatus.SENT);
    }

    public void markSkipped() {
        finish(StatusNoticeStatus.SKIPPED);
    }

    public void markFailed() {
        finish(StatusNoticeStatus.FAILED);
    }

    /** Falha em que nada foi entregue: volta à fila ou, na terceira, desiste. */
    public void retryLater(Instant now) {
        requireSending();
        attempts++;
        if (attempts > RETRY_DELAYS.size()) {
            finish(StatusNoticeStatus.FAILED);
            return;
        }
        this.status = StatusNoticeStatus.PENDING;
        this.claimedAt = null;
        this.nextAttemptAt = now.plus(RETRY_DELAYS.get(attempts - 1));
    }

    public boolean isExpiredAt(Instant now) {
        return !createdAt.plus(MAX_AGE).isAfter(now);
    }

    private void finish(StatusNoticeStatus result) {
        requireSending();
        this.status = result;
        this.claimedAt = null;
    }

    private void requireSending() {
        if (status != StatusNoticeStatus.SENDING) {
            throw new IllegalStateException("O aviso não está em envio");
        }
    }

    @PostLoad
    @PostPersist
    void markNotNew() {
        this.isNew = false;
    }

    @Override
    public UUID getId() {
        return id;
    }

    @Override
    public boolean isNew() {
        return isNew;
    }

    public UUID getGroupId() {
        return groupId;
    }

    public UUID getUserId() {
        return userId;
    }

    public StatusNoticeType getType() {
        return type;
    }

    public StatusNoticeStatus getStatus() {
        return status;
    }

    public int getAttempts() {
        return attempts;
    }

    public Instant getNextAttemptAt() {
        return nextAttemptAt;
    }
}
