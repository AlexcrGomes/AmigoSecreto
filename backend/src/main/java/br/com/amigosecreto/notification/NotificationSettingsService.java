package br.com.amigosecreto.notification;

import br.com.amigosecreto.auth.AppUser;
import br.com.amigosecreto.auth.AppUserRepository;
import br.com.amigosecreto.common.UnauthorizedException;
import br.com.amigosecreto.mail.MailMessageSender;
import br.com.amigosecreto.notification.dto.NotificationSettings;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Preferências de aviso da conta da sessão (FR-015, FR-017). */
@Service
public class NotificationSettingsService {

    private final AppUserRepository users;
    private final MailMessageSender mail;

    public NotificationSettingsService(AppUserRepository users, MailMessageSender mail) {
        this.users = users;
        this.mail = mail;
    }

    @Transactional(readOnly = true)
    public NotificationSettings get(UUID userId) {
        return settingsOf(account(userId));
    }

    @Transactional
    public NotificationSettings changeStatusEmail(UUID userId, boolean enabled) {
        AppUser user = account(userId);
        user.changeStatusEmail(enabled);
        return settingsOf(user);
    }

    private AppUser account(UUID userId) {
        return users.findById(userId).orElseThrow(() -> new UnauthorizedException("Faça login para continuar."));
    }

    private NotificationSettings settingsOf(AppUser user) {
        return new NotificationSettings(user.isStatusEmailEnabled(), mail.available(), null);
    }
}
