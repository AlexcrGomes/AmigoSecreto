package br.com.amigosecreto.passwordreset;

import br.com.amigosecreto.passwordreset.dto.CheckResetTokenRequest;
import br.com.amigosecreto.passwordreset.dto.ForgotPasswordRequest;
import br.com.amigosecreto.passwordreset.dto.ResetPasswordRequest;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Rotas públicas da recuperação de senha (contracts/openapi.yaml). Nenhuma cria sessão. */
@RestController
@RequestMapping("/api/v1/auth/password-reset")
public class PasswordResetController {

    private final PasswordResetService service;

    public PasswordResetController(PasswordResetService service) {
        this.service = service;
    }

    @PostMapping("/request")
    public ResponseEntity<Void> request(@Valid @RequestBody ForgotPasswordRequest body, HttpServletRequest http) {
        service.request(body.email(), http.getRemoteAddr());
        return ResponseEntity.status(HttpStatus.ACCEPTED).build();
    }

    @PostMapping("/check")
    public ResponseEntity<Void> check(@Valid @RequestBody CheckResetTokenRequest body, HttpServletRequest http) {
        service.check(body.token(), http.getRemoteAddr());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/confirm")
    public ResponseEntity<Void> confirm(@Valid @RequestBody ResetPasswordRequest body, HttpServletRequest http) {
        service.confirm(body.token(), body.password(), http.getRemoteAddr());
        return ResponseEntity.noContent().build();
    }
}
