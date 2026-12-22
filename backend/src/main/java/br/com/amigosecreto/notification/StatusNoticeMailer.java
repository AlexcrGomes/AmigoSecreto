package br.com.amigosecreto.notification;

import br.com.amigosecreto.auth.AppUser;
import br.com.amigosecreto.mail.MailMessageSender;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Aviso de status por e-mail, em texto simples. O nome do grupo e o da pessoa entram só no corpo, cada um numa
 * linha só: nunca no assunto. O rodapé diz como desligar (FR-016).
 */
@Component
public class StatusNoticeMailer {

    private final MailMessageSender mail;
    private final String publicBaseUrl;

    public StatusNoticeMailer(MailMessageSender mail, @Value("${app.public-base-url}") String publicBaseUrl) {
        this.mail = mail;
        this.publicBaseUrl = MailMessageSender.baseUrl(publicBaseUrl);
    }

    public boolean available() {
        return mail.available();
    }

    public void send(AppUser user, StatusNoticeContent content) {
        String text = String.join(
                "\n",
                "Olá, " + MailMessageSender.singleLine(user.getName()) + "!",
                "",
                "Grupo: " + MailMessageSender.singleLine(content.groupName()),
                content.message(),
                "",
                "Abrir o grupo: " + publicBaseUrl + content.path(),
                "",
                "Para não receber estes avisos, acesse " + publicBaseUrl + "/avisos");
        mail.send(user.getEmail(), content.subject(), text);
    }
}
