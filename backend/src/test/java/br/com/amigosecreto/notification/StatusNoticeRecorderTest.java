package br.com.amigosecreto.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyIterable;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.com.amigosecreto.events.GroupEvents.DrawUndoneEvent;
import br.com.amigosecreto.events.GroupEvents.GroupDrawnEvent;
import br.com.amigosecreto.events.GroupEvents.GroupFinishedEvent;
import br.com.amigosecreto.group.GroupMemberRepository;
import br.com.amigosecreto.group.SecretGroup;
import br.com.amigosecreto.group.SecretGroupRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Quem é avisado de cada mudança (FR-001 a FR-004). */
class StatusNoticeRecorderTest {

    private static final Instant NOW = Instant.parse("2026-12-22T12:00:00Z");
    private static final UUID ANA = UUID.randomUUID();
    private static final UUID BRUNO = UUID.randomUUID();
    private static final UUID CARLA = UUID.randomUUID();

    private final List<StatusNotice> saved = new ArrayList<>();
    private StatusNoticeRecorder recorder;
    private UUID groupId;

    @BeforeEach
    void setUp() {
        GroupMemberRepository members = mock(GroupMemberRepository.class);
        SecretGroupRepository groups = mock(SecretGroupRepository.class);
        StatusNoticeRepository notices = mock(StatusNoticeRepository.class);
        SecretGroup group = new SecretGroup("Natal", "K7PQM2XA", ANA, NOW);
        groupId = group.getId();
        when(groups.findById(groupId)).thenReturn(Optional.of(group));
        when(members.findAccountIds(groupId)).thenReturn(List.of(ANA, BRUNO, CARLA));
        when(notices.saveAll(anyIterable())).thenAnswer(call -> {
            Iterable<StatusNotice> rows = call.getArgument(0);
            rows.forEach(saved::add);
            return saved;
        });
        recorder = new StatusNoticeRecorder(members, groups, notices, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private void assertNotices(StatusNoticeType type, UUID... users) {
        assertThat(saved).extracting(StatusNotice::getUserId).containsExactlyInAnyOrder(users);
        assertThat(saved).allSatisfy(notice -> {
            assertThat(notice.getType()).isEqualTo(type);
            assertThat(notice.getGroupId()).isEqualTo(groupId);
            assertThat(notice.getStatus()).isEqualTo(StatusNoticeStatus.PENDING);
        });
    }

    @Test
    void theDrawIsToldToEveryoneButTheOrganizer() {
        recorder.onDrawn(new GroupDrawnEvent(groupId, 3));

        assertNotices(StatusNoticeType.DRAWN, BRUNO, CARLA);
    }

    @Test
    void theUndoneDrawIsToldToEveryoneButTheOrganizer() {
        recorder.onDrawUndone(new DrawUndoneEvent(groupId, 3));

        assertNotices(StatusNoticeType.DRAW_UNDONE, BRUNO, CARLA);
    }

    @Test
    void theFinishedGroupIsToldToEveryone() {
        recorder.onFinished(new GroupFinishedEvent(groupId, 3));

        assertNotices(StatusNoticeType.FINISHED, ANA, BRUNO, CARLA);
    }
}
