package br.com.amigosecreto.passwordreset;

import br.com.amigosecreto.mail.MailMessageSender;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Envia por SMTP quando há servidor configurado e, sem ele, só avisa no log (research R64). */
@Configuration(proxyBeanMethods = false)
class PasswordResetMailConfig {

    @Bean
    PasswordResetMailer passwordResetMailer(
            MailMessageSender mail,
            @Value("${app.public-base-url}") String publicBaseUrl,
            @Value("${app.support-contact:}") String supportContact) {
        return mail.available()
                ? new SmtpPasswordResetMailer(mail, publicBaseUrl, supportContact)
                : new LoggingPasswordResetMailer();
    }
}
