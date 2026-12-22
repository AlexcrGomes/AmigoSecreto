package br.com.amigosecreto.passwordreset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.amigosecreto.auth.AppUser;
import br.com.amigosecreto.mail.MailMessageSender;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import java.time.Instant;
import java.util.Properties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.slf4j.LoggerFactory;
import org.springframework.mail.javamail.JavaMailSender;

class SmtpPasswordResetMailerTest {

    private static final String BASE_URL = "https://amigo.exemplo.org";
    private static final String TOKEN = "TOKEN_DE_TESTE_43_CARACTERES_0123456789_abcdef";
    private static final Instant NOW = Instant.parse("2026-12-08T12:00:00Z");

    private JavaMailSender sender;
    private SmtpPasswordResetMailer mailer;

    @BeforeEach
    void setUp() throws Exception {
        sender = mock(JavaMailSender.class);
        when(sender.createMimeMessage()).thenAnswer(call -> new MimeMessage(Session.getInstance(new Properties())));
        mailer = new SmtpPasswordResetMailer(new MailMessageSender(sender, "amigo@exemplo.org"), BASE_URL, "");
    }

    private MimeMessage sent() {
        ArgumentCaptor<MimeMessage> captor = ArgumentCaptor.forClass(MimeMessage.class);
        verify(sender).send(captor.capture());
        return captor.getValue();
    }

    private static String body(MimeMessage message) throws Exception {
        return (String) message.getContent();
    }

    private static AppUser ana() {
        return new AppUser("Ana Souza", "ana@x.com", "{bcrypt}hash", NOW);
    }

    @Test
    void resetMessageHasSubjectNameLinkValidityAndAdvice() throws Exception {
        mailer.sendResetLink(ana(), TOKEN);

        MimeMessage message = sent();
        assertThat(message.getSubject()).isEqualTo("Redefinição de senha — Amigo Secreto");
        assertThat(message.getFrom()[0]).hasToString("amigo@exemplo.org");
        assertThat(message.getAllRecipients()[0]).hasToString("ana@x.com");
        String text = body(message);
        assertThat(text)
                .contains("Olá, Ana Souza!")
                .contains(BASE_URL + "/redefinir-senha#token=" + TOKEN)
                .contains("30 minutos")
                .contains("uma única vez")
                .contains("ignore esta mensagem");
    }

    @Test
    void theNameNeverGoesToTheSubjectNorInjectsHeaders() throws Exception {
        AppUser sneaky = new AppUser("Ana\r\nBcc: alvo@x.com", "ana@x.com", "{bcrypt}hash", NOW);

        mailer.sendResetLink(sneaky, TOKEN);

        MimeMessage message = sent();
        assertThat(message.getSubject()).doesNotContain("Ana");
        assertThat(message.getHeader("Bcc")).isNull();
        assertThat(message.getAllRecipients()).hasSize(1);
        // quebras de linha viram espaço: o nome fica numa só linha do corpo
        assertThat(body(message)).contains("Olá, Ana Bcc: alvo@x.com!");
    }

    @Test
    void baseUrlWithTrailingSlashDoesNotProduceDoubleSlash() throws Exception {
        mailer = new SmtpPasswordResetMailer(new MailMessageSender(sender, "amigo@exemplo.org"), BASE_URL + "/", "");

        mailer.sendResetLink(ana(), TOKEN);

        assertThat(body(sent())).contains(BASE_URL + "/redefinir-senha#token=" + TOKEN);
    }

    @Test
    void changedMessageHasBrasiliaTimeAndNoPasswordNorLink() throws Exception {
        mailer.sendPasswordChanged(ana(), NOW);

        MimeMessage message = sent();
        assertThat(message.getSubject()).isEqualTo("Sua senha foi alterada — Amigo Secreto");
        String text = body(message);
        // 12:00 UTC = 09:00 em Brasília
        assertThat(text)
                .contains("Olá, Ana Souza!")
                .contains("08/12/2026 às 09:00")
                .contains("horário de Brasília")
                .doesNotContain("http")
                .doesNotContain("senha:")
                .doesNotContain(TOKEN);
    }

    @Test
    void changedMessagePointsToTheConfiguredSupportContact() throws Exception {
        mailer = new SmtpPasswordResetMailer(
                new MailMessageSender(sender, "amigo@exemplo.org"), BASE_URL, "WhatsApp do Alex (11) 99999-0000");

        mailer.sendPasswordChanged(ana(), NOW);

        assertThat(body(sent())).contains("Se não foi você, fale com WhatsApp do Alex (11) 99999-0000.");
    }

    @Test
    void changedMessageFallsBackToTheSenderWhenThereIsNoSupportContact() throws Exception {
        mailer.sendPasswordChanged(ana(), NOW);

        assertThat(body(sent())).contains("Se não foi você, fale com amigo@exemplo.org.");
    }

    @Test
    void loggingMailerNeverWritesTheLinkNorTheEmail() {
        Logger logger = (Logger) LoggerFactory.getLogger(LoggingPasswordResetMailer.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
        try {
            LoggingPasswordResetMailer logging = new LoggingPasswordResetMailer();

            logging.sendResetLink(ana(), TOKEN);
            logging.sendPasswordChanged(ana(), NOW);

            assertThat(appender.list).isNotEmpty();
            assertThat(appender.list)
                    .allSatisfy(event -> assertThat(event.getFormattedMessage())
                            .containsIgnoringCase("e-mail não configurado")
                            .doesNotContain(TOKEN)
                            .doesNotContain("ana@x.com")
                            .doesNotContain("Ana"));
        } finally {
            logger.detachAppender(appender);
        }
    }

    @Test
    void sendFailurePropagatesSoTheCallerCanLogIt() {
        org.mockito.Mockito.doThrow(new org.springframework.mail.MailSendException("smtp fora"))
                .when(sender)
                .send(any(MimeMessage.class));

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> mailer.sendResetLink(ana(), TOKEN))
                .isInstanceOf(org.springframework.mail.MailException.class);
    }
}
