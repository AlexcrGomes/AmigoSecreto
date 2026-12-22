package br.com.amigosecreto.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import br.com.amigosecreto.group.GroupFinalizer;
import br.com.amigosecreto.mail.MailMessageSender;
import br.com.amigosecreto.notification.StatusNoticeDispatcher;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;

/** Avisos de status por e-mail, da mudança à mensagem (US1 da 007). */
@Import(StatusEmailFlowIT.RecordingMailConfig.class)
class StatusEmailFlowIT extends AbstractIntegrationTest {

    record Sent(String to, String subject, String text) {}

    static class RecordingMail extends MailMessageSender {

        final List<Sent> sent = new CopyOnWriteArrayList<>();
        volatile boolean down;

        RecordingMail() {
            super(null, "amigo@exemplo.org");
        }

        @Override
        public boolean available() {
            return true;
        }

        @Override
        public void send(String to, String subject, String text) {
            if (down) {
                throw new MailAuthenticationException("fora do ar");
            }
            sent.add(new Sent(to, subject, text));
        }

        List<Sent> to(User user) {
            return sent.stream().filter(mail -> mail.to().equals(user.email())).toList();
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class RecordingMailConfig {

        @Bean
        @Primary
        RecordingMail recordingMail() {
            return new RecordingMail();
        }
    }

    record User(ApiClient client, String name, String email) {}

    @Autowired
    private RecordingMail mail;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private GroupFinalizer finalizer;

    @Autowired
    private StatusNoticeDispatcher dispatcher;

    @Autowired
    private ApplicationEventPublisher events;

    @Autowired
    private TransactionTemplate transaction;

    private User ana;
    private User bruno;
    private User carla;
    private User davi;
    private String groupId;

    @BeforeEach
    void groupReadyToDraw() {
        mail.down = false;
        ana = newUser("Ana");
        bruno = newUser("Bruno");
        carla = newUser("Carla");
        davi = newUser("Davi");
        JsonNode created = ana.client().createGroup("Natal da Firma").json();
        groupId = created.get("id").asString();
        for (User guest : List.of(bruno, carla, davi)) {
            guest.client()
                    .post(
                            "/api/v1/groups/join",
                            Map.of("code", created.get("code").asString()));
        }
        assertThat(bruno.client()
                        .post(base() + "/my-dependents", Map.of("name", "Lucas"))
                        .status())
                .isEqualTo(201);
        for (User guest : List.of(bruno, carla, davi)) {
            assertThat(guest.client().confirm(groupId).status()).isEqualTo(200);
        }
    }

    private User newUser(String name) {
        ApiClient client = newClient();
        String email = name.toLowerCase() + "." + UUID.randomUUID() + "@ex.com";
        assertThat(client.register(name, email, "senha-forte").status()).isEqualTo(201);
        return new User(client, name, email);
    }

    private String base() {
        return "/api/v1/groups/" + groupId;
    }

    private void draw() {
        assertThat(ana.client().post(base() + "/draw").status()).isEqualTo(200);
    }

    private long unfinished() {
        return jdbc.queryForObject(
                "select count(*) from status_notice where group_id = ?::uuid and status in ('PENDING', 'SENDING')",
                Long.class,
                groupId);
    }

    private void awaitDelivery() {
        await().atMost(Duration.ofSeconds(10))
                .pollInterval(Duration.ofMillis(50))
                .until(() -> unfinished() == 0);
    }

    @Test
    void theDrawIsToldOnceToEachAccountButTheOrganizer() {
        draw();
        awaitDelivery();

        assertThat(mail.to(ana)).isEmpty();
        for (User guest : List.of(bruno, carla, davi)) {
            assertThat(mail.to(guest)).singleElement().satisfies(sent -> {
                assertThat(sent.subject()).isEqualTo("O sorteio foi realizado — Amigo Secreto");
                assertThat(sent.text())
                        .contains("Olá, " + guest.name() + "!", "Grupo: Natal da Firma", "/grupos/" + groupId);
                // Nem quem a pessoa tirou, nem os nomes dos outros
                for (String other : List.of("Ana", "Bruno", "Carla", "Davi", "Lucas")) {
                    if (!other.equals(guest.name())) {
                        assertThat(sent.text()).doesNotContain(other);
                    }
                }
            });
        }
    }

    @Test
    void anApprovedExitIsToldToWhoStaysAndTheOneWhoLeftHearsNothingMore() {
        draw();
        awaitDelivery();
        String request =
                davi.client().post(base() + "/exit-requests").json().get("id").asString();
        assertThat(ana.client()
                        .post(base() + "/exit-requests/" + request + "/approve")
                        .status())
                .isEqualTo(200);
        awaitDelivery();

        for (User guest : List.of(bruno, carla)) {
            assertThat(mail.to(guest)).hasSize(2);
            assertThat(mail.to(guest).get(1).subject()).isEqualTo("O sorteio foi desfeito — Amigo Secreto");
            assertThat(mail.to(guest).get(1).text()).doesNotContain("Davi");
        }
        assertThat(mail.to(ana)).isEmpty();
        assertThat(mail.to(davi)).hasSize(1);
    }

    @Test
    void theFinishedGroupIsToldToEveryoneIncludingTheOrganizer() {
        draw();
        awaitDelivery();
        jdbc.update(
                "update secret_group set event_starts_at = now() - interval '2 days',"
                        + " finalizes_at = now() - interval '1 day' where id = ?::uuid",
                groupId);

        finalizer.finishDueGroups();
        awaitDelivery();

        for (User user : List.of(ana, bruno, carla, davi)) {
            assertThat(mail.to(user))
                    .filteredOn(sent -> sent.subject().equals("Um grupo foi finalizado — Amigo Secreto"))
                    .hasSize(1);
        }
    }

    @Test
    void theDrawSucceedsWithTheMailServerDownAndTheNoticeIsSentLater() {
        mail.down = true;
        draw();
        await().atMost(Duration.ofSeconds(10))
                .until(() -> jdbc.queryForObject(
                                "select count(*) from status_notice where group_id = ?::uuid and attempts = 1"
                                        + " and status = 'PENDING'",
                                Long.class,
                                groupId)
                        == 3);
        assertThat(ana.client().get(base()).json().get("status").asString()).isEqualTo("DRAWN");

        mail.down = false;
        jdbc.update("update status_notice set next_attempt_at = now() where group_id = ?::uuid", groupId);
        // Dois entregadores ao mesmo tempo: cada aviso sai uma vez só
        CompletableFuture.allOf(
                        CompletableFuture.runAsync(dispatcher::dispatchDue),
                        CompletableFuture.runAsync(dispatcher::dispatchDue))
                .join();
        awaitDelivery();

        for (User guest : List.of(bruno, carla, davi)) {
            assertThat(mail.to(guest)).hasSize(1);
        }
    }

    @Test
    void aChangeThatIsRolledBackLeavesNoNotice() {
        transaction.executeWithoutResult(status -> {
            events.publishEvent(
                    new br.com.amigosecreto.events.GroupEvents.GroupDrawnEvent(UUID.fromString(groupId), 5));
            status.setRollbackOnly();
        });

        assertThat(jdbc.queryForObject(
                        "select count(*) from status_notice where group_id = ?::uuid", Long.class, groupId))
                .isZero();
    }

    @Test
    void anInterruptedSendIsClosedWithoutSendingAgain() {
        mail.down = true;
        draw();
        await().atMost(Duration.ofSeconds(10))
                .until(() -> jdbc.queryForObject(
                                "select count(*) from status_notice where group_id = ?::uuid and attempts = 1",
                                Long.class,
                                groupId)
                        == 3);
        mail.down = false;
        jdbc.update(
                "update status_notice set status = 'SENDING', claimed_at = now() - interval '11 minutes'"
                        + " where group_id = ?::uuid",
                groupId);

        dispatcher.run();

        assertThat(jdbc.queryForList(
                        "select distinct status from status_notice where group_id = ?::uuid", String.class, groupId))
                .containsExactly("FAILED");
        assertThat(mail.to(bruno)).isEmpty();
    }

    @Test
    void turningStatusEmailsOffKeepsTheSecurityOnes() {
        String settings = "/api/v1/notifications/settings";
        JsonNode initial = bruno.client().get(settings).json();
        assertThat(initial.get("statusEmailEnabled").asBoolean()).isTrue();
        assertThat(initial.get("emailAvailable").asBoolean()).isTrue();

        ApiClient.Response changed = bruno.client().put(settings, Map.of("statusEmailEnabled", false));
        assertThat(changed.status()).isEqualTo(200);
        assertThat(changed.json().get("statusEmailEnabled").asBoolean()).isFalse();
        assertThat(carla.client().get(settings).json().get("statusEmailEnabled").asBoolean())
                .isTrue();
        draw();
        awaitDelivery();
        assertThat(mail.to(bruno)).isEmpty();
        assertThat(mail.to(carla)).hasSize(1);

        assertThat(bruno.client()
                        .post("/api/v1/auth/password-reset/request", Map.of("email", bruno.email()))
                        .status())
                .isEqualTo(202);
        await().atMost(Duration.ofSeconds(10))
                .untilAsserted(() -> assertThat(mail.to(bruno))
                        .singleElement()
                        .satisfies(sent -> assertThat(sent.subject()).startsWith("Redefinição de senha")));
    }
}
