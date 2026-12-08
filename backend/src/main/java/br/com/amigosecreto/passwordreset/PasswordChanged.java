package br.com.amigosecreto.passwordreset;

import br.com.amigosecreto.auth.AppUser;
import java.time.Instant;

/** A senha de uma conta foi trocada pelo link (FR-016): dispara o aviso por e-mail depois do commit. */
public record PasswordChanged(AppUser user, Instant changedAt) {}
