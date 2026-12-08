package br.com.amigosecreto.passwordreset;

import java.util.Properties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.mail.javamail.JavaMailSenderImpl;

/**
 * Escolhe o envio por SMTP quando {@code app.mail.host} está preenchido e o de log caso contrário, para o app
 * subir sem e-mail configurado (research R64). O remetente é obrigatório quando há servidor.
 */
@Configuration(proxyBeanMethods = false)
class PasswordResetMailConfig {

    private static final Logger log = LoggerFactory.getLogger(PasswordResetMailConfig.class);
    private static final String TIMEOUT_MS = "10000";

    @Bean
    PasswordResetMailer passwordResetMailer(
            MailProperties mail,
            @Value("${app.public-base-url}") String publicBaseUrl,
            @Value("${app.support-contact:}") String supportContact) {
        if (!mail.enabled()) {
            log.warn("MAIL_HOST vazio: o app sobe, mas os e-mails de recuperação de senha não serão enviados.");
            return new LoggingPasswordResetMailer();
        }
        if (mail.from() == null || mail.from().isBlank()) {
            throw new IllegalStateException("MAIL_FROM é obrigatório quando MAIL_HOST está definido.");
        }
        JavaMailSenderImpl sender = new JavaMailSenderImpl();
        sender.setHost(mail.host().strip());
        sender.setPort(mail.port());
        sender.setDefaultEncoding("UTF-8");
        boolean authenticated = mail.username() != null && !mail.username().isBlank();
        if (authenticated) {
            sender.setUsername(mail.username());
            sender.setPassword(mail.password());
        }
        Properties props = sender.getJavaMailProperties();
        props.put("mail.smtp.auth", String.valueOf(authenticated));
        props.put("mail.smtp.starttls.enable", String.valueOf(mail.starttls()));
        props.put("mail.smtp.starttls.required", String.valueOf(mail.starttls()));
        props.put("mail.smtp.connectiontimeout", TIMEOUT_MS);
        props.put("mail.smtp.timeout", TIMEOUT_MS);
        props.put("mail.smtp.writetimeout", TIMEOUT_MS);
        return new SmtpPasswordResetMailer(sender, mail.from().strip(), publicBaseUrl, supportContact);
    }
}
