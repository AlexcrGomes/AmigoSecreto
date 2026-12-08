package br.com.amigosecreto.integration;

import br.com.amigosecreto.auth.AppUser;
import br.com.amigosecreto.passwordreset.PasswordResetMailer;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

/** Mailer falso dos testes de integração: guarda o que seria enviado e pode falhar sob demanda. */
public class RecordingPasswordResetMailer implements PasswordResetMailer {

    public record SentLink(String email, String name, String token) {}

    public record SentChange(String email, String name, Instant changedAt) {}

    private final List<SentLink> links = new CopyOnWriteArrayList<>();
    private final List<SentChange> changes = new CopyOnWriteArrayList<>();
    private final AtomicInteger failures = new AtomicInteger();

    @Override
    public void sendResetLink(AppUser user, String token) {
        failIfRequested();
        links.add(new SentLink(user.getEmail(), user.getName(), token));
    }

    @Override
    public void sendPasswordChanged(AppUser user, Instant changedAt) {
        failIfRequested();
        changes.add(new SentChange(user.getEmail(), user.getName(), changedAt));
    }

    private void failIfRequested() {
        if (failures.getAndUpdate(n -> n > 0 ? n - 1 : 0) > 0) {
            throw new IllegalStateException("falha simulada do SMTP");
        }
    }

    /** As próximas {@code times} tentativas de envio lançam exceção. */
    public void failNext(int times) {
        failures.set(times);
    }

    public List<SentLink> linksTo(String email) {
        return links.stream().filter(l -> l.email().equals(email)).toList();
    }

    public List<SentChange> changesTo(String email) {
        return changes.stream().filter(c -> c.email().equals(email)).toList();
    }

    public int totalLinks() {
        return links.size();
    }

    public int totalChanges() {
        return changes.size();
    }
}
