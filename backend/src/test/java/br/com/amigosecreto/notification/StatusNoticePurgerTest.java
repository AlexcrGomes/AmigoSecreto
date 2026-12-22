package br.com.amigosecreto.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class StatusNoticePurgerTest {

    @Test
    void deletesWhatFinishedMoreThanSevenDaysAgo() {
        StatusNoticeRepository notices = mock(StatusNoticeRepository.class);
        when(notices.deleteFinishedBefore(Instant.parse("2026-12-15T12:00:00Z")))
                .thenReturn(4);

        int deleted = new StatusNoticePurger(
                        notices, Clock.fixed(Instant.parse("2026-12-22T12:00:00Z"), ZoneOffset.UTC))
                .purge();

        assertThat(deleted).isEqualTo(4);
    }
}
