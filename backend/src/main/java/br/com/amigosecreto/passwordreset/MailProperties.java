package br.com.amigosecreto.passwordreset;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Servidor SMTP em {@code app.mail.*} (padrões em application.yml). Sem {@code host}, nada é enviado. */
@ConfigurationProperties("app.mail")
public record MailProperties(String host, int port, String username, String password, String from, boolean starttls) {

    public boolean enabled() {
        return host != null && !host.isBlank();
    }

    /** Sem a senha. */
    @Override
    public String toString() {
        return "MailProperties[host=" + host + ", port=" + port + ", starttls=" + starttls + "]";
    }
}
