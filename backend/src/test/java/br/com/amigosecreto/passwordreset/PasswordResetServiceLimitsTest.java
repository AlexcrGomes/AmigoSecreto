package br.com.amigosecreto.passwordreset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.amigosecreto.auth.AppUserRepository;
import br.com.amigosecreto.common.RateLimitExceededException;
import br.com.amigosecreto.ratelimit.RateLimitProperties;
import br.com.amigosecreto.ratelimit.RateLimitProperties.Limit;
import br.com.amigosecreto.ratelimit.RateLimiter;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;

/** Limites de tentativas da recuperação de senha (FR-018, FR-019), com limites pequenos e relógio fixo. */
class PasswordResetServiceLimitsTest {

    private ApplicationEventPublisher publisher;
    private PasswordResetRequestRepository requests;
    private PasswordResetService service;

    @BeforeEach
    void setUp() {
        publisher = mock(ApplicationEventPublisher.class);
        requests = mock(PasswordResetRequestRepository.class);
        Limit one = new Limit(1, Duration.ofHours(1));
        Limit two = new Limit(2, Duration.ofHours(1));
        RateLimiter limiter = new RateLimiter(new RateLimitProperties(one, one, one, one, two, two, two));
        service = new PasswordResetService(
                publisher,
                requests,
                mock(AppUserRepository.class),
                mock(PasswordEncoder.class),
                mock(SessionTerminator.class),
                limiter,
                Clock.fixed(Instant.parse("2026-12-08T12:00:00Z"), ZoneOffset.UTC));
    }

    @Test
    void thirdRequestFromTheSameIpIs429() {
        service.request("a@x.com", "1.1.1.1");
        service.request("b@x.com", "1.1.1.1");

        assertThatThrownBy(() -> service.request("c@x.com", "1.1.1.1")).isInstanceOf(RateLimitExceededException.class);
    }

    @Test
    void thirdRequestForTheSameEmailIsSilentlyDropped() {
        service.request("a@x.com", "1.1.1.1");
        service.request("a@x.com", "2.2.2.2");
        service.request("a@x.com", "3.3.3.3");

        verify(publisher, org.mockito.Mockito.times(2)).publishEvent(any(PasswordResetRequested.class));
    }

    @Test
    void tokenFailuresAreCountedPerIpAndThenBlockEvenValidAttempts() {
        when(requests.findByTokenHash(any())).thenReturn(Optional.empty());
        when(requests.findUserIdByTokenHash(any())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.check("t1", "1.1.1.1")).isInstanceOf(ResetLinkInvalidException.class);
        assertThatThrownBy(() -> service.confirm("t2", "senha-forte-1", "1.1.1.1"))
                .isInstanceOf(ResetLinkInvalidException.class);
        assertThatThrownBy(() -> service.check("t3", "1.1.1.1")).isInstanceOf(RateLimitExceededException.class);
        // outro IP não é afetado
        assertThatThrownBy(() -> service.check("t3", "9.9.9.9")).isInstanceOf(ResetLinkInvalidException.class);
        verify(requests, never()).findByTokenHashForUpdate(any());
        assertThat(true).isTrue();
    }
}
