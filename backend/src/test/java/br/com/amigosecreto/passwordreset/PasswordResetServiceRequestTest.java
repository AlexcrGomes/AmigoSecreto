package br.com.amigosecreto.passwordreset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import br.com.amigosecreto.auth.AppUserRepository;
import br.com.amigosecreto.ratelimit.RateLimiter;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;

/** Pedido do link (US1): só normaliza o e-mail e publica o evento, sem consultar o banco (research R63). */
class PasswordResetServiceRequestTest {

    private ApplicationEventPublisher publisher;
    private PasswordResetService service;

    @BeforeEach
    void setUp() {
        publisher = mock(ApplicationEventPublisher.class);
        service = new PasswordResetService(
                publisher,
                mock(PasswordResetRequestRepository.class),
                mock(AppUserRepository.class),
                mock(PasswordEncoder.class),
                mock(SessionTerminator.class),
                mock(RateLimiter.class),
                Clock.fixed(Instant.parse("2026-12-08T12:00:00Z"), ZoneOffset.UTC));
    }

    @Test
    void publishesTheEventWithTheNormalizedEmail() {
        service.request("  Ana.Souza@Example.COM ", "10.0.0.1");

        ArgumentCaptor<Object> event = ArgumentCaptor.forClass(Object.class);
        verify(publisher).publishEvent(event.capture());
        assertThat(event.getValue()).isEqualTo(new PasswordResetRequested("ana.souza@example.com"));
    }

    @Test
    void theEventNeverCarriesAnythingButTheEmail() {
        service.request("ana@x.com", "10.0.0.1");

        verify(publisher).publishEvent(any(PasswordResetRequested.class));
        assertThat(PasswordResetRequested.class.getRecordComponents()).hasSize(1);
    }
}
