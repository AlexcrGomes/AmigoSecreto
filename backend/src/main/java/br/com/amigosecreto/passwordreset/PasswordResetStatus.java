package br.com.amigosecreto.passwordreset;

/** Situação gravada do pedido. "Vencido" não é gravado: vem de {@code expires_at <= agora} (data-model §2). */
public enum PasswordResetStatus {
    PENDING,
    USED,
    INVALIDATED
}
