package br.com.amigosecreto.passwordreset;

/**
 * Pedido de link recebido (research R63). Leva só o e-mail já normalizado: a consulta, a gravação e o envio
 * acontecem depois da resposta, em {@link PasswordResetRequestHandler}.
 */
public record PasswordResetRequested(String email) {

    /** Sem o e-mail. */
    @Override
    public String toString() {
        return "PasswordResetRequested[]";
    }
}
