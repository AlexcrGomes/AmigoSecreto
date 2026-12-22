package br.com.amigosecreto.mail;

import jakarta.mail.MessagingException;
import java.util.List;
import org.eclipse.angus.mail.smtp.SMTPAddressFailedException;
import org.eclipse.angus.mail.smtp.SMTPSendFailedException;
import org.eclipse.angus.mail.smtp.SMTPSenderFailedException;
import org.eclipse.angus.mail.util.MailConnectException;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.MailSendException;

/**
 * Diz se vale tentar de novo depois de uma falha: só quando é certo que nada foi entregue (research R77 da 007).
 * Na dúvida (ex.: a conexão caiu depois do conteúdo), a resposta é não, para ninguém receber duas vezes.
 */
public final class MailFailures {

    private MailFailures() {}

    public static boolean isRetryable(Throwable failure) {
        if (failure instanceof MailAuthenticationException) {
            return true;
        }
        if (failure instanceof MailSendException sendFailure) {
            // O Spring usa a mesma exceção como causa e como erro da mensagem só quando nem chegou a conectar
            if (sendFailure.getCause() != null
                    && List.of(sendFailure.getMessageExceptions()).contains(sendFailure.getCause())) {
                return true;
            }
            for (Exception each : sendFailure.getMessageExceptions()) {
                if (isRetryableCause(each)) {
                    return true;
                }
            }
        }
        return isRetryableCause(failure.getCause());
    }

    private static boolean isRetryableCause(Throwable cause) {
        Throwable current = cause;
        for (int depth = 0; current != null && depth < 10; depth++) {
            if (current instanceof MailConnectException || isTemporaryReply(current)) {
                return true;
            }
            current =
                    current instanceof MessagingException messaging ? messaging.getNextException() : current.getCause();
        }
        return false;
    }

    /** Respostas 4xx do SMTP: "tente mais tarde". */
    private static boolean isTemporaryReply(Throwable failure) {
        int code = switch (failure) {
            case SMTPSendFailedException e -> e.getReturnCode();
            case SMTPAddressFailedException e -> e.getReturnCode();
            case SMTPSenderFailedException e -> e.getReturnCode();
            default -> 0;
        };
        return code >= 400 && code < 500;
    }
}
