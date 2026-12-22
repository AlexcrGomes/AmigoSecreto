package br.com.amigosecreto.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

/** A migração V10: avisos de status e aparelhos (data-model.md da 007). */
class MigrationV10IT extends AbstractIntegrationTest {

    @Autowired
    private JdbcTemplate jdbc;

    private UUID userId;
    private UUID groupId;

    @BeforeEach
    void createAccountAndGroup() {
        ApiClient ana = newClient();
        userId = UUID.fromString(ana.register("Ana", "ana." + UUID.randomUUID() + "@ex.com", "senha-forte")
                .json()
                .get("id")
                .asString());
        groupId = UUID.fromString(ana.createGroup("Natal").json().get("id").asString());
    }

    /** Data futura: o entregador em segundo plano não mexe nas linhas do teste. */
    private void insertNotice(String type, String status, int attempts, boolean claimed) {
        jdbc.update(
                "insert into status_notice (id, group_id, user_id, type, status, attempts, created_at, next_attempt_at,"
                        + " claimed_at) values (?, ?, ?, ?, ?, ?, now(), now() + interval '1 day',"
                        + " case when ? then now() end)",
                UUID.randomUUID(),
                groupId,
                userId,
                type,
                status,
                attempts,
                claimed);
    }

    private void insertDevice(UUID owner, String hash) {
        jdbc.update(
                "insert into push_device (id, user_id, endpoint, endpoint_hash, p256dh, auth, created_at)"
                        + " values (?, ?, 'https://push', ?, 'chave', 'segredo', now())",
                UUID.randomUUID(),
                owner,
                hash);
    }

    private int count(String table) {
        return jdbc.queryForObject("select count(*) from " + table + " where user_id = ?", Integer.class, userId);
    }

    @Test
    void accountsCreatedBeforeTheColumnReceiveEmails() {
        UUID old = UUID.randomUUID();
        jdbc.update(
                "insert into app_user (id, name, email, password_hash, created_at, kind)"
                        + " values (?, 'Bia', ?, 'h', now(), 'ACCOUNT')",
                old,
                "bia." + old + "@ex.com");

        assertThat(jdbc.queryForObject("select status_email_enabled from app_user where id = ?", Boolean.class, old))
                .isTrue();
    }

    @Test
    void invalidNoticesAreRefused() {
        assertThatThrownBy(() -> insertNotice("CONFIRMED", "PENDING", 0, false))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> insertNotice("DRAWN", "LOST", 0, false))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> insertNotice("DRAWN", "PENDING", 4, false))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> insertNotice("DRAWN", "SENDING", 0, false))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> insertNotice("DRAWN", "SENT", 0, true))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void anAddressBelongsToOneAccount() {
        String hash = (UUID.randomUUID().toString() + UUID.randomUUID()).replace("-", "");
        insertDevice(userId, hash);

        assertThatThrownBy(() -> insertDevice(userId, hash)).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void deletingTheGroupDeletesItsNotices() {
        insertNotice("DRAWN", "PENDING", 0, false);
        assertThat(count("status_notice")).isEqualTo(1);

        jdbc.update("delete from group_member where group_id = ?", groupId);
        jdbc.update("delete from secret_group where id = ?", groupId);

        assertThat(count("status_notice")).isZero();
    }
}
