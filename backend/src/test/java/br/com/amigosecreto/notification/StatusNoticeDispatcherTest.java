package br.com.amigosecreto.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.amigosecreto.auth.AppUser;
import br.com.amigosecreto.auth.AppUserRepository;
import br.com.amigosecreto.group.SecretGroup;
import br.com.amigosecreto.group.SecretGroupRepository;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.MailSendException;
import org.springframework.transaction.support.TransactionOperations;

class StatusNoticeDispatcherTest {

    private static final Instant NOW = Instant.parse("2026-12-22T12:00:00Z");

    private final List<StatusNotice> queue = new ArrayList<>();
    private final ListAppender<ILoggingEvent> logs = new ListAppender<>();
    private final Logger logger = (Logger) LoggerFactory.getLogger(StatusNoticeDispatcher.class);

    private AppUserRepository users;
    private StatusNoticeRepository notices;
    private StatusNoticeMailer mailer;
    private SecretGroup group;
    private StatusNoticeDispatcher dispatcher;

    @BeforeEach
    void setUp() {
        users = mock(AppUserRepository.class);
        notices = mock(StatusNoticeRepository.class);
        mailer = mock(StatusNoticeMailer.class);
        SecretGroupRepository groups = mock(SecretGroupRepository.class);
        group = new SecretGroup("Natal Secreto", "K7PQM2XA", UUID.randomUUID(), NOW);
        when(groups.findById(group.getId())).thenReturn(Optional.of(group));
        when(mailer.available()).thenReturn(true);
        when(notices.lockDue(any(), anyInt()))
                .thenAnswer(call -> queue.stream()
                        .filter(notice -> notice.getStatus() == StatusNoticeStatus.PENDING)
                        .filter(notice -> !notice.getNextAttemptAt().isAfter(NOW))
                        .limit(call.<Integer>getArgument(1))
                        .toList());
        dispatcher = new StatusNoticeDispatcher(
                notices,
                users,
                groups,
                mailer,
                Clock.fixed(NOW, ZoneOffset.UTC),
                TransactionOperations.withoutTransaction());
        logs.start();
        logger.addAppender(logs);
    }

    @AfterEach
    void detachLogs() {
        logger.detachAppender(logs);
    }

    private AppUser user(String name) {
        AppUser user = new AppUser(name, name.toLowerCase() + "@x.com", "h", NOW);
        when(users.findById(user.getId())).thenReturn(Optional.of(user));
        return user;
    }

    private StatusNotice noticeTo(AppUser user, Instant createdAt) {
        StatusNotice notice = new StatusNotice(group.getId(), user.getId(), StatusNoticeType.DRAWN, createdAt);
        when(notices.findById(notice.getId())).thenReturn(Optional.of(notice));
        queue.add(notice);
        return notice;
    }

    @Test
    void sendsTheEmailOnce() {
        AppUser bruno = user("Bruno");
        StatusNotice notice = noticeTo(bruno, NOW);

        dispatcher.dispatchDue();
        dispatcher.dispatchDue();

        assertThat(notice.getStatus()).isEqualTo(StatusNoticeStatus.SENT);
        verify(mailer).send(bruno, StatusNoticeContent.of(StatusNoticeType.DRAWN, group.getId(), "Natal Secreto"));
    }

    @Test
    void skipsWhoTurnedEmailsOff() {
        AppUser bruno = user("Bruno");
        bruno.changeStatusEmail(false);
        StatusNotice notice = noticeTo(bruno, NOW);

        dispatcher.dispatchDue();

        assertThat(notice.getStatus()).isEqualTo(StatusNoticeStatus.SKIPPED);
        verify(mailer, never()).send(any(), any());
    }

    @Test
    void skipsWhenTheServerHasNoEmail() {
        when(mailer.available()).thenReturn(false);
        StatusNotice notice = noticeTo(user("Bruno"), NOW);

        dispatcher.dispatchDue();

        assertThat(notice.getStatus()).isEqualTo(StatusNoticeStatus.SKIPPED);
    }

    @Test
    void anOldNoticeIsNotSent() {
        StatusNotice notice = noticeTo(user("Bruno"), NOW.minus(Duration.ofHours(25)));

        dispatcher.dispatchDue();

        assertThat(notice.getStatus()).isEqualTo(StatusNoticeStatus.FAILED);
        verify(mailer, never()).send(any(), any());
    }

    @Test
    void oneFailureDoesNotStopTheOthersAndLogsHaveNoPersonalData() {
        AppUser bruno = user("Bruno");
        AppUser carla = user("Carla");
        AppUser davi = user("Davi");
        StatusNotice temporary = noticeTo(bruno, NOW);
        StatusNotice permanent = noticeTo(carla, NOW);
        StatusNotice good = noticeTo(davi, NOW);
        doThrow(new MailAuthenticationException("bruno@x.com recusado"))
                .when(mailer)
                .send(eq(bruno), any());
        doThrow(new MailSendException("carla@x.com não existe")).when(mailer).send(eq(carla), any());

        dispatcher.dispatchDue();

        assertThat(temporary.getStatus()).isEqualTo(StatusNoticeStatus.PENDING);
        assertThat(temporary.getNextAttemptAt()).isEqualTo(NOW.plusSeconds(30));
        assertThat(permanent.getStatus()).isEqualTo(StatusNoticeStatus.FAILED);
        assertThat(good.getStatus()).isEqualTo(StatusNoticeStatus.SENT);
        assertThat(logs.list).hasSize(2).allSatisfy(event -> {
            assertThat(event.getFormattedMessage()).doesNotContain("@", "Natal", "Bruno", "Carla");
            assertThat(event.getThrowableProxy()).isNull();
        });
    }

    @Test
    void sendsAtMostFourAtTheSameTimeAndEmptiesTheQueue() {
        AtomicInteger running = new AtomicInteger();
        AtomicInteger peak = new AtomicInteger();
        doAnswer(call -> {
                    peak.accumulateAndGet(running.incrementAndGet(), Math::max);
                    Thread.sleep(20);
                    running.decrementAndGet();
                    return null;
                })
                .when(mailer)
                .send(any(), any());
        for (int i = 0; i < 45; i++) {
            noticeTo(user("Pessoa" + i), NOW);
        }

        dispatcher.dispatchDue();

        assertThat(queue).allMatch(notice -> notice.getStatus() == StatusNoticeStatus.SENT);
        assertThat(peak.get()).isEqualTo(StatusNoticeDispatcher.MAX_CONCURRENT_SENDS);
    }

    @Test
    void theTaskClosesInterruptedSendsBeforeSending() {
        when(notices.failInterrupted(NOW.minus(Duration.ofMinutes(10)))).thenReturn(2);
        StatusNotice notice = noticeTo(user("Bruno"), NOW);

        dispatcher.run();

        verify(notices).failInterrupted(NOW.minus(Duration.ofMinutes(10)));
        assertThat(notice.getStatus()).isEqualTo(StatusNoticeStatus.SENT);
    }
}
