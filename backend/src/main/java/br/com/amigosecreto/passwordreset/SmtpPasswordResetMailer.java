package br.com.amigosecreto.passwordreset;

import br.com.amigosecreto.auth.AppUser;
import br.com.amigosecreto.common.TimeConfig;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import org.springframework.mail.MailPreparationException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;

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

    private final JavaMailSender sender;
    private final String from;
    private final String publicBaseUrl;
    private final String supportContact;

    public SmtpPasswordResetMailer(JavaMailSender sender, String from, String publicBaseUrl, String supportContact) {
        this.sender = sender;
        this.from = from;
        this.publicBaseUrl = stripTrailingSlash(publicBaseUrl);
        this.supportContact = supportContact == null || supportContact.isBlank() ? from : supportContact.strip();
    }

    @Override
    public void sendResetLink(AppUser user, String token) {
        String link = publicBaseUrl + "/redefinir-senha#token=" + token;
        String text = String.join(
                "\n",
                "Olá, " + singleLine(user.getName()) + "!",
                "",
                "Recebemos um pedido para redefinir a senha da sua conta no Amigo Secreto.",
                "Para criar uma nova senha, abra o link abaixo:",
                "",
                link,
                "",
                "O link vale por 30 minutos e só pode ser usado uma única vez.",
                "",
                "Se você não pediu isso, ignore esta mensagem: nada muda na sua conta.");
        send(user.getEmail(), RESET_SUBJECT, text);
    }

    @Override
    public void sendPasswordChanged(AppUser user, Instant changedAt) {
        String text = String.join(
                "\n",
                "Olá, " + singleLine(user.getName()) + "!",
                "",
                "A senha da sua conta no Amigo Secreto foi alterada em " + WHEN.format(changedAt)
                        + " (horário de Brasília).",
                "",
                "Se foi você, não precisa fazer nada.",
                "Se não foi você, fale com " + singleLine(supportContact) + ".");
        send(user.getEmail(), CHANGED_SUBJECT, text);
    }

    private void send(String to, String subject, String text) {
        MimeMessage message = sender.createMimeMessage();
        try {
            MimeMessageHelper helper = new MimeMessageHelper(message, false, "UTF-8");
            helper.setFrom(from);
            helper.setTo(to);
            helper.setSubject(subject);
            helper.setText(text, false);
        } catch (MessagingException e) {
            throw new MailPreparationException(e);
        }
        sender.send(message);
    }

    /** Quebras de linha e outros caracteres de controle viram um espaço. */
    private static String singleLine(String value) {
        return value.replaceAll("[\\p{Cntrl}\\s]+", " ").strip();
    }

    private static String stripTrailingSlash(String url) {
        String stripped = url.strip();
        return stripped.endsWith("/") ? stripped.substring(0, stripped.length() - 1) : stripped;
    }
}
