package br.com.amigosecreto.notification;

import br.com.amigosecreto.auth.CurrentUser;
import br.com.amigosecreto.notification.dto.NotificationSettings;
import br.com.amigosecreto.notification.dto.NotificationSettingsRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Avisos da própria conta (contracts/openapi.yaml da 007). A conta vem sempre da sessão. */
@RestController
@RequestMapping("/api/v1/notifications")
public class NotificationController {

    private final NotificationSettingsService settings;
    private final CurrentUser currentUser;

    public NotificationController(NotificationSettingsService settings, CurrentUser currentUser) {
        this.settings = settings;
        this.currentUser = currentUser;
    }

    @GetMapping("/settings")
    public NotificationSettings settings() {
        return settings.get(currentUser.id());
    }

    @PutMapping("/settings")
    public NotificationSettings changeSettings(@Valid @RequestBody NotificationSettingsRequest body) {
        return settings.changeStatusEmail(currentUser.id(), body.statusEmailEnabled());
    }
}
