package br.com.amigosecreto.passwordreset;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Buscas pelo hash do token (nunca pelo valor em claro): use {@link PasswordResetToken#hash}. */
public interface PasswordResetRequestRepository extends JpaRepository<PasswordResetRequest, UUID> {

    /** Sem bloqueio: só para descobrir a conta e conferir o link sem consumi-lo. */
    Optional<PasswordResetRequest> findByTokenHash(String tokenHash);

    /** Só a conta dona do link (projeção, sem carregar a entidade): descobre quem bloquear antes do pedido. */
    @Query("select r.userId from PasswordResetRequest r where r.tokenHash = :tokenHash")
    Optional<UUID> findUserIdByTokenHash(@Param("tokenHash") String tokenHash);

    /**
     * Com bloqueio de escrita: serializa duas confirmações do mesmo link. Só use depois de bloquear a conta
     * (ordem única conta → pedido, research R66).
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from PasswordResetRequest r where r.tokenHash = :tokenHash")
    Optional<PasswordResetRequest> findByTokenHashForUpdate(@Param("tokenHash") String tokenHash);

    /** Passa os pedidos de uma conta de {@code from} para {@code to}; devolve quantos mudaram. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update PasswordResetRequest r set r.status = :to where r.userId = :userId and r.status = :from")
    int changeStatus(
            @Param("userId") UUID userId, @Param("from") PasswordResetStatus from, @Param("to") PasswordResetStatus to);

    /** Limpeza dos pedidos antigos (research R70). */
    @Modifying
    @Query("delete from PasswordResetRequest r where r.expiresAt < :cutoff")
    int deleteByExpiresAtBefore(@Param("cutoff") Instant cutoff);
}
