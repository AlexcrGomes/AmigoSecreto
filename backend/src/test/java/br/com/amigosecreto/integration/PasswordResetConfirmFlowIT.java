package br.com.amigosecreto.integration;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.amigosecreto.passwordreset.PasswordResetToken;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;

/** US2: redefinir a senha com o link (spec FR-006, FR-007, FR-010 a FR-015). */
class PasswordResetConfirmFlowIT extends AbstractPasswordResetIT {

    private static final String NEW_PASSWORD = "outra-senha-forte";
    private static final String INVALID = "/problems/reset-link-invalid";

    private String requestToken(String email) {
        requestReset(newClient(), email);
        return awaitLink(email);
    }

    @Test
    void checkDoesNotConsumeTheLink() {
        String email = uniqueEmail();
        registerAccount(email);
        String token = requestToken(email);

        assertThat(check(newClient(), token).status()).isEqualTo(204);
        assertThat(check(newClient(), token).status()).isEqualTo(204);
        assertThat(statusOf(token)).isEqualTo("PENDING");
    }

    @Test
    void confirmChangesThePasswordAndConsumesTheLink() {
        String email = uniqueEmail();
        registerAccount(email);
        String token = requestToken(email);

        ApiClient.Response response = confirm(newClient(), token, NEW_PASSWORD);

        assertThat(response.status()).isEqualTo(204);
        assertThat(response.header("Set-Cookie")).isEmpty();
        assertThat(statusOf(token)).isEqualTo("USED");
        assertThat(newClient().login(email, PASSWORD).status()).isEqualTo(401);
        assertThat(newClient().login(email, NEW_PASSWORD).status()).isEqualTo(200);
        // o link não vale mais, nem para conferir nem para trocar de novo
        assertThat(check(newClient(), token).status()).isEqualTo(422);
        ApiClient.Response again = confirm(newClient(), token, "terceira-senha-forte");
        assertThat(again.status()).isEqualTo(422);
        assertThat(again.json().get("type").asString()).isEqualTo(INVALID);
    }

    @Test
    void confirmEndsEverySessionOfTheAccount() {
        String email = uniqueEmail();
        registerAccount(email);
        ApiClient first = newClient();
        ApiClient second = newClient();
        assertThat(first.login(email, PASSWORD).status()).isEqualTo(200);
        assertThat(second.login(email, PASSWORD).status()).isEqualTo(200);
        assertThat(first.get("/api/v1/auth/me").status()).isEqualTo(200);
        String token = requestToken(email);

        assertThat(confirm(newClient(), token, NEW_PASSWORD).status()).isEqualTo(204);

        assertThat(first.get("/api/v1/auth/me").status()).isEqualTo(401);
        assertThat(second.get("/api/v1/auth/me").status()).isEqualTo(401);
    }

    @Test
    void confirmClearsTheLoginLockout() {
        String email = uniqueEmail();
        registerAccount(email);
        for (int i = 0; i < 5; i++) {
            assertThat(newClient().login(email, "errada-" + i + "-aaaa").status())
                    .isEqualTo(401);
        }
        assertThat(newClient().login(email, PASSWORD).status()).isEqualTo(429);
        String token = requestToken(email);

        assertThat(confirm(newClient(), token, NEW_PASSWORD).status()).isEqualTo(204);

        assertThat(newClient().login(email, NEW_PASSWORD).status()).isEqualTo(200);
    }

    @Test
    void anUnknownTokenIs422WithTheSameAnswerAsAnExpiredOne() {
        String email = uniqueEmail();
        UUID userId = registerAccount(email);
        String token = requestToken(email);
        jdbc.update(
                "update password_reset_request set created_at = now() - interval '2 hours',"
                        + " expires_at = now() - interval '1 hour' where user_id = ?",
                userId);

        ApiClient.Response expired = confirm(newClient(), token, NEW_PASSWORD);
        ApiClient.Response unknown = confirm(newClient(), PasswordResetToken.generate(), NEW_PASSWORD);

        assertThat(expired.status()).isEqualTo(422);
        assertThat(expired.body()).isEqualTo(unknown.body());
        assertThat(newClient().login(email, PASSWORD).status()).isEqualTo(200);
    }

    @Test
    void aNewRequestInvalidatesThePreviousLink() {
        String email = uniqueEmail();
        registerAccount(email);
        String first = requestToken(email);
        requestReset(newClient(), email);
        String second = awaitLink(email, 2);

        assertThat(statusOf(first)).isEqualTo("INVALIDATED");
        assertThat(confirm(newClient(), first, NEW_PASSWORD).status()).isEqualTo(422);
        assertThat(confirm(newClient(), second, NEW_PASSWORD).status()).isEqualTo(204);
    }

    @Test
    void aPasswordOutsideTheRulesIs400AndKeepsTheLinkValid() {
        String email = uniqueEmail();
        registerAccount(email);
        String token = requestToken(email);

        assertThat(confirm(newClient(), token, "curta").status()).isEqualTo(400);

        assertThat(statusOf(token)).isEqualTo("PENDING");
        assertThat(confirm(newClient(), token, NEW_PASSWORD).status()).isEqualTo(204);
    }

    @Test
    void twoConfirmationsAtTheSameTimeLetExactlyOneWin() throws Exception {
        String email = uniqueEmail();
        registerAccount(email);
        String token = requestToken(email);
        ApiClient a = newClient();
        ApiClient b = newClient();
        a.ensureCsrf();
        b.ensureCsrf();

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Callable<Integer> one = () -> confirm(a, token, "senha-da-thread-a").status();
            Callable<Integer> two = () -> confirm(b, token, "senha-da-thread-b").status();
            List<Future<Integer>> results = pool.invokeAll(List.of(one, two));
            List<Integer> statuses =
                    List.of(results.get(0).get(), results.get(1).get());

            assertThat(statuses).containsExactlyInAnyOrder(204, 422);
        } finally {
            pool.shutdownNow();
        }
        assertThat(statusOf(token)).isEqualTo("USED");
    }

    @Test
    void nothingSecretShowsUpInTheDatabaseOrTheResponses() {
        String email = uniqueEmail();
        registerAccount(email);
        String token = requestToken(email);

        ApiClient.Response response = confirm(newClient(), token, NEW_PASSWORD);

        assertThat(response.body()).doesNotContain(token).doesNotContain(NEW_PASSWORD);
        assertThat(jdbc.queryForObject("select password_hash from app_user where email = ?", String.class, email))
                .doesNotContain(NEW_PASSWORD);
    }
}
