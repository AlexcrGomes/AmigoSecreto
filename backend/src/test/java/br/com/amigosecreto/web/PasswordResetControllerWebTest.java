package br.com.amigosecreto.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.amigosecreto.common.ProblemResponseWriter;
import br.com.amigosecreto.common.RateLimitExceededException;
import br.com.amigosecreto.config.SecurityConfig;
import br.com.amigosecreto.passwordreset.PasswordResetController;
import br.com.amigosecreto.passwordreset.PasswordResetService;
import br.com.amigosecreto.passwordreset.ResetLinkInvalidException;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@WebMvcTest(controllers = PasswordResetController.class)
@Import({SecurityConfig.class, ProblemResponseWriter.class})
class PasswordResetControllerWebTest {

    private static final String BASE = "/api/v1/auth/password-reset";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private PasswordResetService service;

    private static RequestPostProcessor spaCsrf() {
        return request -> {
            request.setCookies(new Cookie("XSRF-TOKEN", "token-de-teste"));
            request.addHeader("X-XSRF-TOKEN", "token-de-teste");
            return request;
        };
    }

    private static MockHttpServletRequestBuilder postJson(String path, String json) {
        return post(path).contentType(MediaType.APPLICATION_JSON).content(json).with(spaCsrf());
    }

    // ---- /request ----

    @Test
    void requestAnswers202WithoutBody() throws Exception {
        mvc.perform(postJson(BASE + "/request", "{\"email\":\"ana@x.com\"}"))
                .andExpect(status().isAccepted())
                .andExpect(content().string(""));

        verify(service).request(eq("ana@x.com"), anyString());
    }

    @Test
    void requestTrimsSpacesAroundTheEmailBeforeTheService() throws Exception {
        mvc.perform(postJson(BASE + "/request", "{\"email\":\"  ana@x.com  \"}"))
                .andExpect(status().isAccepted());

        verify(service).request(eq("ana@x.com"), anyString());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "sem-arroba", "a@", "@x.com", "ana@@x.com"})
    void requestWithInvalidEmailIs400AndNothingIsSent(String email) throws Exception {
        mvc.perform(postJson(BASE + "/request", "{\"email\":\"" + email + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("/problems/validation-error"))
                .andExpect(jsonPath("$.errors[0].field").value("email"))
                .andExpect(jsonPath("$.errors[0].message").value("Informe um e-mail válido."));

        verify(service, never()).request(anyString(), anyString());
    }

    @Test
    void requestWithEmailOver254CharactersIs400() throws Exception {
        String email = "a".repeat(250) + "@x.com";

        mvc.perform(postJson(BASE + "/request", "{\"email\":\"" + email + "\"}"))
                .andExpect(status().isBadRequest());

        verify(service, never()).request(anyString(), anyString());
    }

    @Test
    void requestWithoutEmailOrBodyIs400() throws Exception {
        mvc.perform(postJson(BASE + "/request", "{}")).andExpect(status().isBadRequest());
        mvc.perform(post(BASE + "/request")
                        .contentType(MediaType.APPLICATION_JSON)
                        .with(spaCsrf()))
                .andExpect(status().isBadRequest());

        verify(service, never()).request(anyString(), anyString());
    }

    @ParameterizedTest
    @ValueSource(strings = {"ana@x.com", "sem.conta@x.com", "outra.pessoa@dominio.org"})
    void requestAnswersTheSameForAnyValidEmail(String email) throws Exception {
        mvc.perform(postJson(BASE + "/request", "{\"email\":\"" + email + "\"}"))
                .andExpect(status().isAccepted())
                .andExpect(header().doesNotExist("Set-Cookie"))
                .andExpect(content().string(""));
    }

    // ---- /check ----

    @Test
    void checkAnswers204WhenTheLinkIsValid() throws Exception {
        mvc.perform(postJson(BASE + "/check", "{\"token\":\"abc\"}"))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));

        verify(service).check(eq("abc"), anyString());
    }

    @Test
    void checkWithAnInvalidLinkIs422WithTheSingleMessage() throws Exception {
        doThrow(new ResetLinkInvalidException()).when(service).check(anyString(), anyString());

        mvc.perform(postJson(BASE + "/check", "{\"token\":\"ruim\"}"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("/problems/reset-link-invalid"))
                .andExpect(jsonPath("$.detail").value("Este link não vale mais. Peça um novo."));
    }

    @Test
    void checkRateLimitedIs429WithRetryAfter() throws Exception {
        doThrow(new RateLimitExceededException(90)).when(service).check(anyString(), anyString());

        mvc.perform(postJson(BASE + "/check", "{\"token\":\"x\"}"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string("Retry-After", "90"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"token\":\"\"}", "{\"token\":\"   \"}"})
    void checkWithoutTokenIs400(String json) throws Exception {
        mvc.perform(postJson(BASE + "/check", json)).andExpect(status().isBadRequest());

        verify(service, never()).check(anyString(), anyString());
    }

    @Test
    void checkWithATokenLongerThan64CharactersIs400() throws Exception {
        mvc.perform(postJson(BASE + "/check", "{\"token\":\"" + "a".repeat(65) + "\"}"))
                .andExpect(status().isBadRequest());
    }

    // ---- /confirm ----

    @Test
    void confirmAnswers204AndDoesNotCreateASession() throws Exception {
        mvc.perform(postJson(BASE + "/confirm", "{\"token\":\"abc\",\"password\":\"senha-nova-forte\"}"))
                .andExpect(status().isNoContent())
                .andExpect(header().doesNotExist("Set-Cookie"));

        verify(service).confirm(eq("abc"), eq("senha-nova-forte"), anyString());
    }

    @Test
    void confirmWithAnInvalidLinkIs422() throws Exception {
        doThrow(new ResetLinkInvalidException()).when(service).confirm(anyString(), anyString(), anyString());

        mvc.perform(postJson(BASE + "/confirm", "{\"token\":\"ruim\",\"password\":\"senha-nova-forte\"}"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.type").value("/problems/reset-link-invalid"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"curta", "1234567", "xxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxx"})
    void confirmWithAPasswordOutsideTheRulesIs400BeforeTheLinkIsTouched(String password) throws Exception {
        mvc.perform(postJson(BASE + "/confirm", "{\"token\":\"abc\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("password"))
                .andExpect(jsonPath("$.errors[0].message").value("A senha deve ter entre 8 e 64 caracteres."));

        verify(service, never()).confirm(anyString(), anyString(), anyString());
    }

    @Test
    void confirmWithAPasswordOver72BytesIs400() throws Exception {
        // 40 caracteres de 2 bytes = 80 bytes, dentro do limite de 64 caracteres
        String password = "é".repeat(40);

        mvc.perform(postJson(BASE + "/confirm", "{\"token\":\"abc\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].message")
                        .value("A senha deve ter no máximo 72 bytes (acentos e emojis ocupam mais de um)."));

        verify(service, never()).confirm(anyString(), anyString(), anyString());
    }

    @Test
    void confirmWithoutTokenIs400() throws Exception {
        mvc.perform(postJson(BASE + "/confirm", "{\"password\":\"senha-nova-forte\"}"))
                .andExpect(status().isBadRequest());

        verify(service, never()).confirm(any(), any(), any());
    }

    @Test
    void theRequestBodyNeverEndsUpInTheErrorResponse() throws Exception {
        doThrow(new ResetLinkInvalidException()).when(service).confirm(anyString(), anyString(), anyString());

        String body = mvc.perform(
                        postJson(BASE + "/confirm", "{\"token\":\"SEGREDO-TOKEN\",\"password\":\"senha-nova-forte\"}"))
                .andReturn()
                .getResponse()
                .getContentAsString();

        org.assertj.core.api.Assertions.assertThat(body)
                .doesNotContain("SEGREDO-TOKEN")
                .doesNotContain("senha-nova-forte");
    }
}
