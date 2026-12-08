package br.com.amigosecreto.integration;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.amigosecreto.passwordreset.PasswordResetToken;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** US1: pedir o link de redefinição (spec FR-001 a FR-005, FR-008, FR-009). */
class PasswordResetRequestFlowIT extends AbstractPasswordResetIT {

    @Test
    void anExistingAccountGetsOneMessageAndTheDatabaseKeepsOnlyTheHash() {
        String email = uniqueEmail();
        UUID userId = registerAccount(email);

        ApiClient.Response response = requestReset(newClient(), email);

        assertThat(response.status()).isEqualTo(202);
        String token = awaitLink(email);
        assertThat(mailer.linksTo(email)).hasSize(1);
        assertThat(token).hasSize(43).matches("[A-Za-z0-9_-]{43}");
        assertThat(statusOf(token)).isEqualTo("PENDING");
        // o valor em claro não está em nenhuma coluna
        assertThat(jdbc.queryForObject(
                        "select count(*) from password_reset_request where token_hash = ?", Integer.class, token))
                .isZero();
        assertThat(jdbc.queryForObject(
                        "select token_hash from password_reset_request where user_id = ?", String.class, userId))
                .isEqualTo(PasswordResetToken.hash(token));
        // vale 30 minutos
        assertThat(jdbc.queryForObject(
                        "select extract(epoch from (expires_at - created_at)) from password_reset_request"
                                + " where user_id = ?",
                        Long.class,
                        userId))
                .isEqualTo(1800L);
    }

    @Test
    void anEmailWithoutAnAccountGetsNoMessageAndNoRecord() {
        String email = uniqueEmail();
        long before = jdbc.queryForObject("select count(*) from password_reset_request", Long.class);

        ApiClient.Response response = requestReset(newClient(), email);
        letBackgroundWorkFinish();

        assertThat(response.status()).isEqualTo(202);
        assertThat(mailer.linksTo(email)).isEmpty();
        assertThat(jdbc.queryForObject("select count(*) from password_reset_request", Long.class))
                .isEqualTo(before);
    }

    @Test
    void theResponseIsByteForByteTheSameWithAndWithoutAnAccount() {
        String withAccount = uniqueEmail();
        registerAccount(withAccount);

        ApiClient.Response existing = requestReset(newClient(), withAccount);
        ApiClient.Response unknown = requestReset(newClient(), uniqueEmail());

        assertThat(existing.status()).isEqualTo(unknown.status()).isEqualTo(202);
        assertThat(existing.body()).isEqualTo(unknown.body()).isEmpty();
        assertThat(existing.header("Content-Length")).isEqualTo(unknown.header("Content-Length"));
        assertThat(existing.header("Content-Type")).isEqualTo(unknown.header("Content-Type"));
        assertThat(existing.headers().map().keySet())
                .containsExactlyInAnyOrderElementsOf(unknown.headers().map().keySet());
    }

    @Test
    void emailIsNormalizedBeforeTheLookup() {
        String email = uniqueEmail();
        registerAccount(email);

        ApiClient.Response response = requestReset(newClient(), "  " + email.toUpperCase() + " ");

        assertThat(response.status()).isEqualTo(202);
        awaitLink(email);
        assertThat(mailer.linksTo(email)).hasSize(1);
    }

    @Test
    void aSecondRequestLeavesOnlyTheLatestPendingAndInvalidatesTheFirst() {
        String email = uniqueEmail();
        UUID userId = registerAccount(email);

        requestReset(newClient(), email);
        String first = awaitLink(email, 1);
        requestReset(newClient(), email);
        String second = awaitLink(email, 2);

        assertThat(second).isNotEqualTo(first);
        assertThat(statusOf(first)).isEqualTo("INVALIDATED");
        assertThat(statusOf(second)).isEqualTo("PENDING");
        List<String> pending = jdbc.queryForList(
                "select status from password_reset_request where user_id = ? and status = 'PENDING'",
                String.class,
                userId);
        assertThat(pending).hasSize(1);
        assertThat(countRequests(userId)).isEqualTo(2);
    }

    @Test
    void anInvalidEmailIs400AndSendsNothing() {
        letBackgroundWorkFinish();
        int before = mailer.totalLinks();
        ApiClient.Response response = requestReset(newClient(), "isto-nao-e-email");
        letBackgroundWorkFinish();

        assertThat(response.status()).isEqualTo(400);
        assertThat(response.json().get("type").asString()).isEqualTo("/problems/validation-error");
        assertThat(mailer.totalLinks()).isEqualTo(before);
    }

    @Test
    void withoutTheCsrfTokenTheRequestIs403() {
        ApiClient.Response response = newClient().post(BASE + "/request", java.util.Map.of("email", uniqueEmail()));

        assertThat(response.status()).isEqualTo(403);
    }

    @Test
    void aLoggedInUserCanAlsoRequest() {
        String email = uniqueEmail();
        ApiClient ana = newClient();
        ana.register("Ana", email, PASSWORD);

        ApiClient.Response response = requestReset(ana, email);

        assertThat(response.status()).isEqualTo(202);
        awaitLink(email);
    }

    @Test
    void mailFailureStillAnswers202AndKeepsThePendingRequest() {
        String email = uniqueEmail();
        UUID userId = registerAccount(email);
        mailer.failNext(1);

        ApiClient.Response response = requestReset(newClient(), email);
        letBackgroundWorkFinish();

        assertThat(response.status()).isEqualTo(202);
        assertThat(mailer.linksTo(email)).isEmpty();
        assertThat(countRequests(userId)).isEqualTo(1);
        // a pessoa pede de novo e recebe
        requestReset(newClient(), email);
        awaitLink(email);
    }
}
