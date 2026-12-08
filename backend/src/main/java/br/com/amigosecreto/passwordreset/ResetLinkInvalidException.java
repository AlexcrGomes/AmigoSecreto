package br.com.amigosecreto.passwordreset;

import br.com.amigosecreto.common.UnprocessableException;

/**
 * Link de redefinição inexistente, vencido, já usado ou invalidado. Uma única mensagem para todos os
 * motivos: ela não revela a conta nem por que o link não vale (FR-010).
 */
public class ResetLinkInvalidException extends UnprocessableException {

    public ResetLinkInvalidException() {
        super("reset-link-invalid", "Este link não vale mais. Peça um novo.");
    }
}
