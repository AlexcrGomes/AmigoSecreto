package br.com.amigosecreto.mail;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import org.springframework.mail.MailPreparationException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;

/**
 * Envio de e-mail em texto simples, comum à recuperação de senha e aos avisos de status (research R85 da 007).
 * Sem servidor configurado, {@link #available()} é falso e ninguém deve chamar {@link #send}.
 */
public class MailMessageSender {

    private final JavaMailSender sender;
    private final String from;

    /** @param sender {@code null} quando não há servidor configurado */
    public MailMessageSender(JavaMailSender sender, String from) {
        this.sender = sender;
        this.from = from;
    }

    public boolean available() {
        return sender != null;
    }

    public String from() {
        return from;
    }

    public void send(String to, String subject, String text) {
        if (!available()) {
            throw new IllegalStateException("E-mail não configurado");
        }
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

    /** Quebras de linha e outros caracteres de controle viram um espaço: texto de usuário fica numa linha só. */
    public static String singleLine(String value) {
        return value.replaceAll("[\\p{Cntrl}\\s]+", " ").strip();
    }

    /** Endereço público sem a barra final, para montar links. */
    public static String baseUrl(String url) {
        String stripped = url.strip();
        return stripped.endsWith("/") ? stripped.substring(0, stripped.length() - 1) : stripped;
    }
}
