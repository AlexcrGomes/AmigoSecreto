package br.com.amigosecreto.integration;

import static org.awaitility.Awaitility.await;

import br.com.amigosecreto.passwordreset.PasswordResetToken;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Base dos testes de integração da recuperação de senha: o mailer é um falso que guarda as mensagens (o envio
 * roda em segundo plano, então os testes esperam por ele) e há atalhos para o fluxo pelo "navegador".
 */
@Import(AbstractPasswordResetIT.RecordingMailerConfig.class)
abstract class AbstractPasswordResetIT extends AbstractIntegrationTest {

    static final String BASE = "/api/v1/auth/password-reset";
    static final String PASSWORD = "senha-forte";

    @TestConfiguration(proxyBeanMethods = false)
    static class RecordingMailerConfig {

        @Bean
        @Primary
        RecordingPasswordResetMailer recordingPasswordResetMailer() {
            return new RecordingPasswordResetMailer();
        }
    }

    @Autowired
    protected RecordingPasswordResetMailer mailer;

    @Autowired
    protected JdbcTemplate jdbc;

    @BeforeEach
    void noFailuresPending() {
        mailer.failNext(0);
    }

    protected static String uniqueEmail() {
        return "ana." + UUID.randomUUID() + "@ex.com";
    }

    /** Cria a conta e devolve o ID. */
    protected UUID registerAccount(String email) {
        return UUID.fromString(newClient()
                .register("Ana Souza", email, PASSWORD)
                .json()
                .get("id")
                .asString());
    }

    protected ApiClient.Response requestReset(ApiClient client, String email) {
        client.ensureCsrf();
        return client.post(BASE + "/request", Map.of("email", email));
    }

    protected ApiClient.Response check(ApiClient client, String token) {
        client.ensureCsrf();
        return client.post(BASE + "/check", Map.of("token", token));
    }

    protected ApiClient.Response confirm(ApiClient client, String token, String password) {
        client.ensureCsrf();
        return client.post(BASE + "/confirm", Map.of("token", token, "password", password));
    }

    /** Espera (o envio é assíncrono) até haver {@code count} mensagens de link para o e-mail e devolve a última. */
    protected String awaitLink(String email, int count) {
        await().atMost(Duration.ofSeconds(10))
                .pollInterval(Duration.ofMillis(50))
                .until(() -> mailer.linksTo(email).size() >= count);
        List<RecordingPasswordResetMailer.SentLink> links = mailer.linksTo(email);
        return links.get(links.size() - 1).token();
    }

    protected String awaitLink(String email) {
        return awaitLink(email, 1);
    }

    protected void awaitChange(String email, int count) {
        await().atMost(Duration.ofSeconds(10))
                .pollInterval(Duration.ofMillis(50))
                .until(() -> mailer.changesTo(email).size() >= count);
    }

    /** Para afirmações "nada foi enviado": dá tempo ao processamento em segundo plano antes de conferir. */
    protected static void letBackgroundWorkFinish() {
        try {
            Thread.sleep(600);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    protected String statusOf(String token) {
        List<String> rows = jdbc.queryForList(
                "select status from password_reset_request where token_hash = ?",
                String.class,
                PasswordResetToken.hash(token));
        return rows.isEmpty() ? null : rows.get(0);
    }

    protected long countRequests(UUID userId) {
        return jdbc.queryForObject("select count(*) from password_reset_request where user_id = ?", Long.class, userId);
    }
}
