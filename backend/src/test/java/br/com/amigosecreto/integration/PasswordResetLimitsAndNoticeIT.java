package br.com.amigosecreto.integration;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.amigosecreto.passwordreset.PasswordResetPurger;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** US3: limites de tentativas, aviso de senha alterada e limpeza (spec FR-016 a FR-019). */
class PasswordResetLimitsAndNoticeIT extends AbstractPasswordResetIT {

    @Autowired
    private PasswordResetPurger purger;

    @Test
    void thirdRequestForTheSameEmailWorksAndTheFourthIsSilentlyDropped() {
        String email = uniqueEmail();
        registerAccount(email);

        for (int i = 0; i < 4; i++) {
            assertThat(requestReset(newClient(), email).status()).isEqualTo(202);
        }
        awaitLink(email, 3);
        letBackgroundWorkFinish();

        // a resposta é igual, mas só três e-mails saem (FR-018)
        assertThat(mailer.linksTo(email)).hasSize(3);
    }

    @Test
    void changingThePasswordSendsOneNoticeAfterTheCommit() {
        String email = uniqueEmail();
        registerAccount(email);
        requestReset(newClient(), email);
        String token = awaitLink(email);

        assertThat(confirm(newClient(), token, "outra-senha-forte").status()).isEqualTo(204);

        awaitChange(email, 1);
        letBackgroundWorkFinish();
        assertThat(mailer.changesTo(email)).hasSize(1);
    }

    @Test
    void aFailedSendNeverBreaksTheRequestAndLeavesTheRecord() {
        String email = uniqueEmail();
        UUID userId = registerAccount(email);
        mailer.failNext(1);

        assertThat(requestReset(newClient(), email).status()).isEqualTo(202);
        letBackgroundWorkFinish();

        assertThat(mailer.linksTo(email)).isEmpty();
        assertThat(countRequests(userId)).isEqualTo(1);
    }

    @Test
    void purgeDeletesOnlyRequestsExpiredForMoreThanADay() {
        String old = uniqueEmail();
        String recent = uniqueEmail();
        UUID oldId = registerAccount(old);
        UUID recentId = registerAccount(recent);
        requestReset(newClient(), old);
        requestReset(newClient(), recent);
        awaitLink(old);
        awaitLink(recent);
        jdbc.update(
                "update password_reset_request set created_at = now() - interval '3 days',"
                        + " expires_at = now() - interval '2 days' where user_id = ?",
                oldId);
        jdbc.update(
                "update password_reset_request set created_at = now() - interval '2 hours',"
                        + " expires_at = now() - interval '90 minutes' where user_id = ?",
                recentId);

        int deleted = purger.purge();

        assertThat(deleted).isGreaterThanOrEqualTo(1);
        assertThat(countRequests(oldId)).isZero();
        assertThat(countRequests(recentId)).isEqualTo(1);
    }
}
