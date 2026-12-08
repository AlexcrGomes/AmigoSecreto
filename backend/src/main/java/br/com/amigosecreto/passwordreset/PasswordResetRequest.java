package br.com.amigosecreto.passwordreset;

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
import java.util.Objects;
import java.util.UUID;
import org.springframework.data.domain.Persistable;

/**
 * Autorização temporária para trocar a senha de uma conta (tabela {@code password_reset_request}, migração
 * V9). Guarda só o hash do token (research R61); o valor em claro nunca chega aqui.
 */
@Entity
@Table(name = "password_reset_request")
public class PasswordResetRequest implements Persistable<UUID> {

    @Id
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "token_hash", nullable = false, length = 64)
    private String tokenHash;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 11)
    private PasswordResetStatus status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "used_at")
    private Instant usedAt;

    /** O ID é gerado pela aplicação: sem isso o Spring Data faria um SELECT antes de cada INSERT. */
    @Transient
    private boolean isNew = true;

    protected PasswordResetRequest() {}

    public PasswordResetRequest(UUID userId, String tokenHash, Instant now, Duration validity) {
        this.id = UUID.randomUUID();
        this.userId = Objects.requireNonNull(userId, "userId");
        this.tokenHash = Objects.requireNonNull(tokenHash, "tokenHash");
        this.status = PasswordResetStatus.PENDING;
        this.createdAt = Objects.requireNonNull(now, "now");
        this.expiresAt = now.plus(Objects.requireNonNull(validity, "validity"));
    }

    /** Só um pedido pendente e ainda dentro do prazo pode ser usado (FR-006, FR-007). */
    public boolean isUsableAt(Instant now) {
        return status == PasswordResetStatus.PENDING && expiresAt.isAfter(now);
    }

    /** Consome o pedido: a partir daqui o link não vale mais (FR-007). */
    public void markUsed(Instant now) {
        if (!isUsableAt(now)) {
            throw new IllegalStateException("O pedido não pode mais ser usado");
        }
        this.status = PasswordResetStatus.USED;
        this.usedAt = Objects.requireNonNull(now, "now");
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

    public UUID getUserId() {
        return userId;
    }

    public String getTokenHash() {
        return tokenHash;
    }

    public PasswordResetStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getUsedAt() {
        return usedAt;
    }

    /** Sem o hash do token. */
    @Override
    public String toString() {
        return "PasswordResetRequest[id=" + id + ", status=" + status + ", expiresAt=" + expiresAt + "]";
    }
}
