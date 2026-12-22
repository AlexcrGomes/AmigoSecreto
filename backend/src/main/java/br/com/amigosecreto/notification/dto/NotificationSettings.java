package br.com.amigosecreto.notification.dto;

/**
 * Schema {@code NotificationSettings}: a preferência da conta e o que o servidor consegue enviar.
 * {@code pushPublicKey} é nula enquanto o servidor não envia notificações ao aparelho.
 */
public record NotificationSettings(boolean statusEmailEnabled, boolean emailAvailable, String pushPublicKey) {}
