package br.com.amigosecreto.notification;

import br.com.amigosecreto.events.GroupEvents.DrawUndoneEvent;
import br.com.amigosecreto.events.GroupEvents.GroupDrawnEvent;
import br.com.amigosecreto.events.GroupEvents.GroupFinishedEvent;
import br.com.amigosecreto.group.GroupMemberRepository;
import br.com.amigosecreto.group.SecretGroupRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Grava um aviso por pessoa na mesma transação da mudança de status (research R77): se ela for desfeita, os
 * avisos somem junto; se o app reiniciar, eles continuam na fila. Nada é enviado aqui.
 */
@Component
public class StatusNoticeRecorder {

    private final GroupMemberRepository members;
    private final SecretGroupRepository groups;
    private final StatusNoticeRepository notices;
    private final Clock clock;

    public StatusNoticeRecorder(
            GroupMemberRepository members, SecretGroupRepository groups, StatusNoticeRepository notices, Clock clock) {
        this.members = members;
        this.groups = groups;
        this.notices = notices;
        this.clock = clock;
    }

    @TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT)
    public void onDrawn(GroupDrawnEvent event) {
        record(event.groupId(), StatusNoticeType.DRAWN, organizerOf(event.groupId()));
    }

    @TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT)
    public void onDrawUndone(DrawUndoneEvent event) {
        record(event.groupId(), StatusNoticeType.DRAW_UNDONE, organizerOf(event.groupId()));
    }

    /** Automático: ninguém causou a mudança, então todos são avisados. */
    @TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT)
    public void onFinished(GroupFinishedEvent event) {
        record(event.groupId(), StatusNoticeType.FINISHED, null);
    }

    /** Só o organizador sorteia e aprova saídas: nessas mudanças, ele é sempre quem agiu (FR-003). */
    private UUID organizerOf(UUID groupId) {
        return groups.findById(groupId).orElseThrow().getOrganizerId();
    }

    private void record(UUID groupId, StatusNoticeType type, UUID author) {
        Instant now = clock.instant();
        List<StatusNotice> rows = members.findAccountIds(groupId).stream()
                .filter(userId -> !userId.equals(author))
                .map(userId -> new StatusNotice(groupId, userId, type, now))
                .toList();
        notices.saveAll(rows);
    }
}
