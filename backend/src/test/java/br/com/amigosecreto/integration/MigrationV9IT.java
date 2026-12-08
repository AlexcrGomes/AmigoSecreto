package br.com.amigosecreto.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

/** A migração V9: pedidos de redefinição de senha (data-model.md da 006). */
class MigrationV9IT extends AbstractIntegrationTest {

    private static final Instant NOW = Instant.parse("2026-12-08T12:00:00Z");

    @Autowired
    private JdbcTemplate jdbc;

    private UUID userId;

    @BeforeEach
    void createUser() {
        userId = insertUser();
    }

    private UUID insertUser() {
        UUID id = UUID.randomUUID();
        jdbc.update(
                "insert into app_user (id, name, email, password_hash, created_at, kind) values (?, ?, ?, ?, ?, 'ACCOUNT')",
                id,
                "Ana",
                "ana." + id + "@ex.com",
                "{bcrypt}hash",
                Timestamp.from(NOW));
        return id;
    }

    private static String hash() {
        // 64 caracteres hexadecimais, como o SHA-256 do token
        return (UUID.randomUUID().toString() + UUID.randomUUID())
                .replace("-", "")
                .substring(0, 64);
    }

    private void insert(UUID user, String tokenHash, String status, Instant expiresAt, Instant usedAt) {
        jdbc.update(
                "insert into password_reset_request (id, user_id, token_hash, status, created_at, expires_at, used_at)"
                        + " values (?, ?, ?, ?, ?, ?, ?)",
                UUID.randomUUID(),
                user,
                tokenHash,
                status,
                Timestamp.from(NOW),
                Timestamp.from(expiresAt),
                usedAt == null ? null : Timestamp.from(usedAt));
    }

    private void insertPending(UUID user, String tokenHash) {
        insert(user, tokenHash, "PENDING", NOW.plusSeconds(1800), null);
    }

    @Test
    void duplicatedTokenHashIsRefused() {
        String tokenHash = hash();
        insertPending(userId, tokenHash);

        assertThatThrownBy(() -> insertPending(insertUser(), tokenHash))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void twoPendingRequestsOfTheSameAccountAreRefused() {
        insertPending(userId, hash());

        assertThatThrownBy(() -> insertPending(userId, hash())).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void onePendingAmongManyUsedAndInvalidatedIsAccepted() {
        insert(userId, hash(), "USED", NOW.plusSeconds(1800), NOW.plusSeconds(60));
        insert(userId, hash(), "USED", NOW.plusSeconds(1800), NOW.plusSeconds(90));
        insert(userId, hash(), "INVALIDATED", NOW.plusSeconds(1800), null);
        insert(userId, hash(), "INVALIDATED", NOW.plusSeconds(1800), null);

        assertThatCode(() -> insertPending(userId, hash())).doesNotThrowAnyException();
    }

    @Test
    void differentAccountsMayEachHaveOnePending() {
        insertPending(userId, hash());

        assertThatCode(() -> insertPending(insertUser(), hash())).doesNotThrowAnyException();
    }

    @Test
    void statusOutsideTheThreeValuesIsRefused() {
        assertThatThrownBy(() -> insert(userId, hash(), "EXPIRED", NOW.plusSeconds(1800), null))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void expiryNotAfterCreationIsRefused() {
        assertThatThrownBy(() -> insert(userId, hash(), "PENDING", NOW, null))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> insert(userId, hash(), "PENDING", NOW.minusSeconds(1), null))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void usedWithoutUsedAtAndPendingWithUsedAtAreRefused() {
        assertThatThrownBy(() -> insert(userId, hash(), "USED", NOW.plusSeconds(1800), null))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> insert(userId, hash(), "PENDING", NOW.plusSeconds(1800), NOW.plusSeconds(10)))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> insert(userId, hash(), "INVALIDATED", NOW.plusSeconds(1800), NOW.plusSeconds(10)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void tokenHashLongerThanSixtyFourCharactersIsRefused() {
        // char(64): um valor maior que 64 caracteres é recusado
        assertThatThrownBy(() -> insertPending(userId, hash() + "x"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void deletingTheAccountDeletesItsRequests() {
        UUID other = insertUser();
        insertPending(userId, hash());
        insert(userId, hash(), "USED", NOW.plusSeconds(1800), NOW.plusSeconds(60));
        insertPending(other, hash());

        jdbc.update("delete from app_user where id = ?", userId);

        assertThat(jdbc.queryForObject(
                        "select count(*) from password_reset_request where user_id = ?", Integer.class, userId))
                .isZero();
        assertThat(jdbc.queryForObject(
                        "select count(*) from password_reset_request where user_id = ?", Integer.class, other))
                .isEqualTo(1);
    }
}
