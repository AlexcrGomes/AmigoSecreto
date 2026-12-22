package br.com.amigosecreto.passwordreset;

import br.com.amigosecreto.auth.AppUser;
import br.com.amigosecreto.common.TimeConfig;
import br.com.amigosecreto.mail.MailMessageSender;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Envia por SMTP, em texto simples e pt-BR (research R64). O nome da pessoa entra só no corpo, já numa linha
 * só: nunca no assunto nem em cabeçalhos (sem injeção de cabeçalho).
 */
public class SmtpPasswordResetMailer implements PasswordResetMailer {

    static final String RESET_SUBJECT = "Redefinição de senha — Amigo Secreto";
    static final String CHANGED_SUBJECT = "Sua senha foi alterada — Amigo Secreto";
    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern(
                    "dd/MM/yyyy 'às' HH:mm", Locale.of("pt", "BR"))
            .withZone(TimeConfig.EVENT_ZONE);

    private final MailMessageSender mail;
    private final String publicBaseUrl;
    private final String supportContact;

    public SmtpPasswordResetMailer(MailMessageSender mail, String publicBaseUrl, String supportContact) {
        this.mail = mail;
        this.publicBaseUrl = MailMessageSender.baseUrl(publicBaseUrl);
        this.supportContact = supportContact == null || supportContact.isBlank() ? mail.from() : supportContact.strip();
    }

    @Override
    public void sendResetLink(AppUser user, String token) {
        String link = publicBaseUrl + "/redefinir-senha#token=" + token;
        String text = String.join(
                "\n",
                "Olá, " + MailMessageSender.singleLine(user.getName()) + "!",
                "",
                "Recebemos um pedido para redefinir a senha da sua conta no Amigo Secreto.",
                "Para criar uma nova senha, abra o link abaixo:",
                "",
                link,
                "",
                "O link vale por 30 minutos e só pode ser usado uma única vez.",
                "",
                "Se você não pediu isso, ignore esta mensagem: nada muda na sua conta.");
        mail.send(user.getEmail(), RESET_SUBJECT, text);
    }

    @Override
    public void sendPasswordChanged(AppUser user, Instant changedAt) {
        String text = String.join(
                "\n",
                "Olá, " + MailMessageSender.singleLine(user.getName()) + "!",
                "",
                "A senha da sua conta no Amigo Secreto foi alterada em " + WHEN.format(changedAt)
                        + " (horário de Brasília).",
                "",
                "Se foi você, não precisa fazer nada.",
                "Se não foi você, fale com " + MailMessageSender.singleLine(supportContact) + ".");
        mail.send(user.getEmail(), CHANGED_SUBJECT, text);
    }
}
