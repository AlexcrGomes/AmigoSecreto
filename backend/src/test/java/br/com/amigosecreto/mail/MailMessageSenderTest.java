package br.com.amigosecreto.mail;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import jakarta.mail.MessagingException;
import jakarta.mail.SendFailedException;
import jakarta.mail.Session;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import java.net.ConnectException;
import java.util.Map;
import java.util.Properties;
import org.eclipse.angus.mail.smtp.SMTPAddressFailedException;
import org.eclipse.angus.mail.util.MailConnectException;
import org.eclipse.angus.mail.util.SocketConnectException;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;

class MailMessageSenderTest {

    private static MailProperties properties(String host, String from) {
        return new MailProperties(host, 587, "usuario", "segredo", from, true);
    }

    @Test
    void sendsPlainTextInUtf8() throws Exception {
        JavaMailSender smtp = mock(JavaMailSender.class);
        when(smtp.createMimeMessage()).thenReturn(new MimeMessage(Session.getInstance(new Properties())));

        new MailMessageSender(smtp, "amigo@exemplo.org").send("ana@x.com", "Olá — teste", "Ação\nfeita");

        ArgumentCaptor<MimeMessage> sent = ArgumentCaptor.forClass(MimeMessage.class);
        verify(smtp).send(sent.capture());
        assertThat(sent.getValue().getFrom()[0]).hasToString("amigo@exemplo.org");
        assertThat(sent.getValue().getAllRecipients()).hasSize(1);
        assertThat(sent.getValue().getAllRecipients()[0]).hasToString("ana@x.com");
        assertThat(sent.getValue().getSubject()).isEqualTo("Olá — teste");
        assertThat(sent.getValue().getContent()).isEqualTo("Ação\nfeita");
    }

    @Test
    void userTextIsReducedToOneLine() {
        assertThat(MailMessageSender.singleLine(" Ana\r\nBcc: alvo@x.com\t")).isEqualTo("Ana Bcc: alvo@x.com");
        assertThat(MailMessageSender.baseUrl("https://a.org/")).isEqualTo("https://a.org");
    }

    @Test
    void withoutAHostNothingIsSent() {
        MailMessageSender mail = new MailConfig().mailMessageSender(properties(" ", ""));

        assertThat(mail.available()).isFalse();
        assertThatThrownBy(() -> mail.send("ana@x.com", "a", "b")).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void aHostRequiresASender() {
        MailConfig config = new MailConfig();

        assertThat(config.mailMessageSender(properties("smtp.x.org", "amigo@x.org"))
                        .available())
                .isTrue();
        assertThatThrownBy(() -> config.mailMessageSender(properties("smtp.x.org", " ")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("MAIL_FROM")
                .hasMessageNotContaining("segredo");
    }

    private static SMTPAddressFailedException reply(int code) throws Exception {
        return new SMTPAddressFailedException(new InternetAddress("ana@x.com"), "RCPT TO", code, "resposta");
    }

    private static MailSendException failedWith(MessagingException cause) {
        return new MailSendException(Map.of("mensagem", cause));
    }

    @Test
    void onlyFailuresThatDeliveredNothingAreRetryable() throws Exception {
        MailConnectException refused = new MailConnectException(
                new SocketConnectException("fora", new ConnectException("recusada"), "smtp", 25, 1));

        assertThat(MailFailures.isRetryable(new MailSendException("fora", refused)))
                .isTrue();
        assertThat(MailFailures.isRetryable(new MailAuthenticationException("senha")))
                .isTrue();
        assertThat(MailFailures.isRetryable(failedWith(new SendFailedException("x", reply(451)))))
                .isTrue();

        // Endereço recusado de vez, ou dúvida se a mensagem saiu
        assertThat(MailFailures.isRetryable(failedWith(new SendFailedException("x", reply(550)))))
                .isFalse();
        assertThat(MailFailures.isRetryable(failedWith(new MessagingException("conexão caiu"))))
                .isFalse();
        assertThat(MailFailures.isRetryable(new IllegalStateException("outra"))).isFalse();
    }
}
