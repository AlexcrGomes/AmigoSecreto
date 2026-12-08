package br.com.amigosecreto.passwordreset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import br.com.amigosecreto.auth.AppUser;
import br.com.amigosecreto.auth.AppUserRepository;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.slf4j.LoggerFactory;
import org.springframework.mail.MailSendException;
import org.springframework.transaction.support.TransactionOperations;

class PasswordResetRequestHandlerTest {

    private static final Instant NOW = Instant.parse("2026-12-08T12:00:00Z");

    private AppUserRepository users;
    private PasswordResetRequestRepository requests;
    private PasswordResetMailer mailer;
    private PasswordResetRequestHandler handler;

    @BeforeEach
    void setUp() {
        users = mock(AppUserRepository.class);
        requests = mock(PasswordResetRequestRepository.class);
        mailer = mock(PasswordResetMailer.class);
        handler = new PasswordResetRequestHandler(
                users, requests, mailer, Clock.fixed(NOW, ZoneOffset.UTC), TransactionOperations.withoutTransaction());
    }

    private AppUser ana() {
        AppUser ana = new AppUser("Ana", "ana@x.com", "{bcrypt}hash", NOW.minusSeconds(3600));
        when(users.findByEmailForUpdate("ana@x.com")).thenReturn(Optional.of(ana));
        return ana;
    }

    @Test
    void existingAccountGetsANewPendingRequestStoringOnlyTheHashAndTheMessage() {
        AppUser ana = ana();

        handler.on(new PasswordResetRequested("ana@x.com"));

        ArgumentCaptor<PasswordResetRequest> saved = ArgumentCaptor.forClass(PasswordResetRequest.class);
        verify(requests).saveAndFlush(saved.capture());
        ArgumentCaptor<String> token = ArgumentCaptor.forClass(String.class);
        verify(mailer).sendResetLink(eq(ana), token.capture());
        PasswordResetRequest request = saved.getValue();
        assertThat(request.getUserId()).isEqualTo(ana.getId());
        assertThat(request.getStatus()).isEqualTo(PasswordResetStatus.PENDING);
        assertThat(request.getCreatedAt()).isEqualTo(NOW);
        assertThat(request.getExpiresAt()).isEqualTo(NOW.plus(Duration.ofMinutes(30)));
        assertThat(request.getTokenHash()).isEqualTo(PasswordResetToken.hash(token.getValue()));
        assertThat(request.getTokenHash()).isNotEqualTo(token.getValue());
        assertThat(token.getValue()).hasSize(43);
    }

    @Test
    void thePreviousPendingRequestIsInvalidatedBeforeTheNewOneIsSavedAndTheMailGoesLast() {
        AppUser ana = ana();

        handler.on(new PasswordResetRequested("ana@x.com"));

        InOrder order = inOrder(users, requests, mailer);
        order.verify(users).findByEmailForUpdate("ana@x.com");
        order.verify(requests).changeStatus(ana.getId(), PasswordResetStatus.PENDING, PasswordResetStatus.INVALIDATED);
        order.verify(requests).saveAndFlush(any(PasswordResetRequest.class));
        order.verify(mailer).sendResetLink(eq(ana), anyString());
    }

    @Test
    void unknownEmailDoesNothing() {
        when(users.findByEmailForUpdate("sem@x.com")).thenReturn(Optional.empty());

        handler.on(new PasswordResetRequested("sem@x.com"));

        verifyNoInteractions(mailer);
        verify(requests, never()).saveAndFlush(any());
        verify(requests, never()).changeStatus(any(), any(), any());
    }

    @Test
    void aDependentIsIgnoredEvenIfFound() {
        when(users.findByEmailForUpdate("lucas@x.com")).thenReturn(Optional.of(AppUser.dependent("Lucas", NOW)));

        handler.on(new PasswordResetRequested("lucas@x.com"));

        verifyNoInteractions(mailer);
        verify(requests, never()).saveAndFlush(any());
    }

    @Test
    void mailFailureOnlyLogsWithoutTokenNorEmailAndKeepsTheRequest() {
        AppUser ana = ana();
        doThrow(new MailSendException("smtp fora para ana@x.com"))
                .when(mailer)
                .sendResetLink(any(AppUser.class), anyString());
        Logger logger = (Logger) LoggerFactory.getLogger(PasswordResetRequestHandler.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
        try {
            assertThatCode(() -> handler.on(new PasswordResetRequested("ana@x.com")))
                    .doesNotThrowAnyException();

            ArgumentCaptor<String> token = ArgumentCaptor.forClass(String.class);
            verify(mailer).sendResetLink(eq(ana), token.capture());
            verify(requests).saveAndFlush(any(PasswordResetRequest.class));
            assertThat(appender.list).hasSize(1);
            String message = appender.list.get(0).getFormattedMessage();
            assertThat(message)
                    .contains(ana.getId().toString())
                    .contains("MailSendException")
                    .doesNotContain(token.getValue())
                    .doesNotContain("ana@x.com")
                    .doesNotContain("smtp fora");
            assertThat(appender.list.get(0).getThrowableProxy()).isNull();
        } finally {
            logger.detachAppender(appender);
        }
    }
}
