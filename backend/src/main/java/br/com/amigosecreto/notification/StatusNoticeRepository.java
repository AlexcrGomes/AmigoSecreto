package br.com.amigosecreto.notification;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface StatusNoticeRepository extends JpaRepository<StatusNotice, UUID> {

    /** Avisos prontos para envio, travados. {@code SKIP LOCKED}: dois entregadores nunca pegam o mesmo. */
    @Query(
            value = "SELECT * FROM status_notice WHERE status = 'PENDING' AND next_attempt_at <= :now"
                    + " ORDER BY next_attempt_at LIMIT :limit FOR UPDATE SKIP LOCKED",
            nativeQuery = true)
    List<StatusNotice> lockDue(@Param("now") Instant now, @Param("limit") int limit);

    /**
     * Encerra envios interrompidos (o app caiu no meio). Não se sabe se a mensagem saiu, então ela não é
     * reenviada: ninguém pode receber o mesmo aviso duas vezes (FR-004).
     */
    @Modifying
    @Query("""
            update StatusNotice n set n.status = StatusNoticeStatus.FAILED, n.claimedAt = null
            where n.status = StatusNoticeStatus.SENDING and n.claimedAt < :before""")
    int failInterrupted(@Param("before") Instant before);

    @Modifying
    @Query("""
            delete from StatusNotice n
            where n.createdAt < :before
              and n.status not in (StatusNoticeStatus.PENDING, StatusNoticeStatus.SENDING)""")
    int deleteFinishedBefore(@Param("before") Instant before);
}
