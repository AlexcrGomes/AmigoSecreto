package br.com.amigosecreto.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import br.com.amigosecreto.auth.AppUser;
import br.com.amigosecreto.mail.MailMessageSender;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;

/** O texto dos avisos (contracts/notifications.md) e o sigilo do sorteio (FR-006, FR-007, FR-016). */
class StatusNoticeContentTest {

    private static final UUID GROUP_ID = UUID.randomUUID();

    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            value = {
                "DRAWN|O sorteio foi realizado — Amigo Secreto|O sorteio foi realizado! Abra o grupo para ver quem você tirou.",
                "DRAW_UNDONE|O sorteio foi desfeito — Amigo Secreto|O sorteio foi desfeito porque alguém saiu. Aguarde um novo sorteio.",
                "FINISHED|Um grupo foi finalizado — Amigo Secreto|O evento aconteceu e o grupo foi finalizado."
            })
    void eachChangeHasItsOwnText(StatusNoticeType type, String subject, String message) {
        StatusNoticeContent content = StatusNoticeContent.of(type, GROUP_ID, "Natal");

        assertThat(content.subject()).isEqualTo(subject);
        assertThat(content.message()).isEqualTo(message);
        assertThat(content.path()).isEqualTo("/grupos/" + GROUP_ID);
    }

    @Test
    void theEmailHasTheGroupTheLinkAndHowToTurnItOff() {
        MailMessageSender mail = mock(MailMessageSender.class);
        AppUser ana = new AppUser("Ana\nSouza", "ana@x.com", "h", Instant.EPOCH);

        new StatusNoticeMailer(mail, "https://amigo.org/")
                .send(ana, StatusNoticeContent.of(StatusNoticeType.DRAWN, GROUP_ID, "Natal\r\nhttp://falso"));

        ArgumentCaptor<String> text = ArgumentCaptor.forClass(String.class);
        verify(mail).send(eq("ana@x.com"), eq("O sorteio foi realizado — Amigo Secreto"), text.capture());
        assertThat(text.getValue()).isEqualTo("""
                Olá, Ana Souza!

                Grupo: Natal http://falso
                O sorteio foi realizado! Abra o grupo para ver quem você tirou.

                Abrir o grupo: https://amigo.org/grupos/%s

                Para não receber estes avisos, acesse https://amigo.org/avisos""".formatted(GROUP_ID));
    }

    @Test
    void theModuleNeverTouchesTheDraw() throws IOException {
        try (Stream<Path> files = Files.walk(Path.of("src/main/java/br/com/amigosecreto/notification"))) {
            assertThat(files.filter(file -> file.toString().endsWith(".java")).toList())
                    .isNotEmpty()
                    .allSatisfy(file -> assertThat(Files.readString(file)).doesNotContain("br.com.amigosecreto.draw"));
        }
    }
}
