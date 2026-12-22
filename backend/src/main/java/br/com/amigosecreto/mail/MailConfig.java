package br.com.amigosecreto.mail;

import java.util.Properties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.mail.javamail.JavaMailSenderImpl;

/**
 * Monta o envio por SMTP quando {@code app.mail.host} está preenchido; sem ele o app sobe e nada é enviado
 * (research R64 da 006). O remetente é obrigatório quando há servidor.
 */
@Configuration(proxyBeanMethods = false)
public class MailConfig {

    private static final Logger log = LoggerFactory.getLogger(MailConfig.class);
    private static final String TIMEOUT_MS = "10000";

    @Bean
    MailMessageSender mailMessageSender(MailProperties mail) {
        if (!mail.enabled()) {
            log.warn("MAIL_HOST vazio: o app sobe, mas nenhum e-mail (recuperação de senha, avisos) será enviado.");
            return new MailMessageSender(null, null);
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
        return new MailMessageSender(sender, mail.from().strip());
    }
}
