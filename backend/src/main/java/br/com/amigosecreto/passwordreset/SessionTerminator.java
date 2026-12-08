package br.com.amigosecreto.passwordreset;

import java.util.UUID;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.stereotype.Component;

/**
 * Encerra todas as sessões de uma conta (FR-013, research R68). O Spring Session JDBC grava o ID do usuário
 * em {@code PRINCIPAL_NAME} ({@code AuthenticatedUser.getName()}), então basta buscar por ele.
 */
@Component
public class SessionTerminator {

    private final FindByIndexNameSessionRepository<?> sessions;

    public SessionTerminator(FindByIndexNameSessionRepository<?> sessions) {
        this.sessions = sessions;
    }

    public void terminateAll(UUID userId) {
        sessions.findByPrincipalName(userId.toString()).keySet().forEach(sessions::deleteById);
    }
}
