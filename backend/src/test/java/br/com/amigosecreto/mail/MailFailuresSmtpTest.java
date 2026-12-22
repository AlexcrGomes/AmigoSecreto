package br.com.amigosecreto.mail;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

/** As falhas reais do cliente SMTP, contra um servidor falso (research R77 da 007). */
class MailFailuresSmtpTest {

    /** Responde a cada linha do cliente; {@code null} derruba a conexão. */
    private static Throwable sendTo(String greeting, Function<String, String> replies) throws IOException {
        try (ServerSocket server = new ServerSocket(0, 5, InetAddress.getLoopbackAddress())) {
            Thread.ofVirtual().start(() -> serve(server, greeting, replies));
            return send("127.0.0.1", server.getLocalPort());
        }
    }

    private static Throwable send(String host, int port) {
        MailMessageSender mail =
                new MailConfig().mailMessageSender(new MailProperties(host, port, "", "", "amigo@x.org", false));
        return catchThrowable(() -> mail.send("ana@x.com", "Assunto", "Texto"));
    }

    private static void serve(ServerSocket server, String greeting, Function<String, String> replies) {
        try (Socket client = server.accept()) {
            write(client, greeting);
            BufferedReader in =
                    new BufferedReader(new InputStreamReader(client.getInputStream(), StandardCharsets.US_ASCII));
            boolean data = false;
            for (String line = in.readLine(); line != null; line = in.readLine()) {
                if (data && !line.equals(".")) {
                    continue;
                }
                String reply = replies.apply(line);
                if (reply == null) {
                    return;
                }
                data = line.equals("DATA") && reply.startsWith("354");
                write(client, reply);
            }
        } catch (IOException e) {
            // o cliente fechou a conexão
        }
    }

    private static void write(Socket client, String reply) throws IOException {
        client.getOutputStream().write((reply + "\r\n").getBytes(StandardCharsets.US_ASCII));
        client.getOutputStream().flush();
    }

    private static String accept(String line) {
        return line.equals("DATA") ? "354 envie" : "250 ok";
    }

    @Test
    void aBusyServerIsRetried() throws IOException {
        assertThat(MailFailures.isRetryable(sendTo("421 ocupado", line -> "421 ocupado")))
                .isTrue();
    }

    @Test
    void anUnknownHostOrAClosedPortIsRetried() throws IOException {
        int closedPort;
        try (ServerSocket server = new ServerSocket(0)) {
            closedPort = server.getLocalPort();
        }

        assertThat(MailFailures.isRetryable(send("127.0.0.1", closedPort))).isTrue();
        assertThat(MailFailures.isRetryable(send("smtp.invalid", 25))).isTrue();
    }

    @Test
    void aTemporaryRefusalIsRetriedAndAPermanentOneIsNot() throws IOException {
        assertThat(MailFailures.isRetryable(
                        sendTo("220 oi", line -> line.startsWith("RCPT") ? "451 depois" : accept(line))))
                .isTrue();
        assertThat(MailFailures.isRetryable(
                        sendTo("220 oi", line -> line.startsWith("RCPT") ? "550 não existe" : accept(line))))
                .isFalse();
    }

    @Test
    void aConnectionLostAfterTheContentIsNotRetried() throws IOException {
        // A mensagem pode ter sido aceita: reenviar poderia duplicar
        Throwable failure = sendTo("220 oi", line -> line.equals(".") ? null : accept(line));

        assertThat(failure).isNotNull();
        assertThat(MailFailures.isRetryable(failure)).isFalse();
    }

    @Test
    void anAcceptedMessageDoesNotFail() throws IOException {
        assertThat(sendTo("220 oi", MailFailuresSmtpTest::accept)).isNull();
    }
}
