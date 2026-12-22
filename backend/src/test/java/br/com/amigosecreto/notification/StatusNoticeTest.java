package br.com.amigosecreto.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class StatusNoticeTest {

    private static final Instant NOW = Instant.parse("2026-12-22T12:00:00Z");

    private final StatusNotice notice =
            new StatusNotice(UUID.randomUUID(), UUID.randomUUID(), StatusNoticeType.DRAWN, NOW);

    @Test
    void startsPendingAndReadyToSend() {
        assertThat(notice.getStatus()).isEqualTo(StatusNoticeStatus.PENDING);
        assertThat(notice.getNextAttemptAt()).isEqualTo(NOW);
        assertThatThrownBy(notice::markSent).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void aClaimedNoticeCannotBeClaimedAgain() {
        notice.claim(NOW);

        assertThatThrownBy(() -> notice.claim(NOW)).isInstanceOf(IllegalStateException.class);
        notice.markSent();
        assertThat(notice.getStatus()).isEqualTo(StatusNoticeStatus.SENT);
        assertThatThrownBy(() -> notice.claim(NOW)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void retriesAfterThirtySecondsAndTwoMinutesThenFails() {
        notice.claim(NOW);
        notice.retryLater(NOW);
        assertThat(notice.getStatus()).isEqualTo(StatusNoticeStatus.PENDING);
        assertThat(notice.getNextAttemptAt()).isEqualTo(NOW.plusSeconds(30));

        notice.claim(NOW);
        notice.retryLater(NOW);
        assertThat(notice.getNextAttemptAt()).isEqualTo(NOW.plusSeconds(120));

        notice.claim(NOW);
        notice.retryLater(NOW);
        assertThat(notice.getStatus()).isEqualTo(StatusNoticeStatus.FAILED);
        assertThat(notice.getAttempts()).isEqualTo(3);
    }

    @Test
    void expiresAfterADay() {
        assertThat(notice.isExpiredAt(NOW.plus(Duration.ofHours(23)))).isFalse();
        assertThat(notice.isExpiredAt(NOW.plus(Duration.ofHours(24)))).isTrue();
    }
}
