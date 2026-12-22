package br.com.amigosecreto.notification.dto;

import jakarta.validation.constraints.NotNull;

/** Liga ou desliga os e-mails de status da própria conta. */
public record NotificationSettingsRequest(
        @NotNull(message = "Informe se quer receber os avisos por e-mail.")
        Boolean statusEmailEnabled) {}
