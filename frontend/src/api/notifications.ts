import { apiFetch } from './client';

/** Schema `NotificationSettings` da 007: a preferência da conta e o que o servidor consegue enviar. */
export interface NotificationSettings {
  statusEmailEnabled: boolean;
  /** O servidor tem e-mail configurado. */
  emailAvailable: boolean;
  /** Chave para receber notificações no aparelho; `null` se o servidor não envia. */
  pushPublicKey: string | null;
}

export function getNotificationSettings(signal?: AbortSignal): Promise<NotificationSettings> {
  return apiFetch<NotificationSettings>('/notifications/settings', { signal });
}

/** Liga ou desliga os e-mails de status; os de segurança da conta continuam (FR-015). */
export function saveStatusEmail(statusEmailEnabled: boolean): Promise<NotificationSettings> {
  return apiFetch<NotificationSettings>('/notifications/settings', {
    method: 'PUT',
    body: { statusEmailEnabled },
  });
}
