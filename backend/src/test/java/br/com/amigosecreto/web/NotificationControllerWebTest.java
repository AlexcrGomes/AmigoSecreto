package br.com.amigosecreto.web;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.amigosecreto.auth.AuthenticatedUser;
import br.com.amigosecreto.auth.CurrentUser;
import br.com.amigosecreto.common.ProblemResponseWriter;
import br.com.amigosecreto.config.SecurityConfig;
import br.com.amigosecreto.notification.NotificationController;
import br.com.amigosecreto.notification.NotificationSettingsService;
import br.com.amigosecreto.notification.dto.NotificationSettings;
import jakarta.servlet.http.Cookie;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Preferências de aviso (contracts/openapi.yaml da 007). */
@WebMvcTest(controllers = NotificationController.class)
@Import({SecurityConfig.class, ProblemResponseWriter.class, CurrentUser.class})
class NotificationControllerWebTest {

    private static final AuthenticatedUser ANA = new AuthenticatedUser(UUID.randomUUID(), "Ana", "ana@x.com");
    private static final String SETTINGS = "/api/v1/notifications/settings";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private NotificationSettingsService settings;

    private static RequestPostProcessor ana() {
        return authentication(UsernamePasswordAuthenticationToken.authenticated(ANA, null, List.of()));
    }

    private static RequestPostProcessor spaCsrf() {
        return request -> {
            request.setCookies(new Cookie("XSRF-TOKEN", "token-de-teste"));
            request.addHeader("X-XSRF-TOKEN", "token-de-teste");
            return request;
        };
    }

    @Test
    void showsTheSettingsOfTheSessionAccount() throws Exception {
        when(settings.get(ANA.id())).thenReturn(new NotificationSettings(true, false, null));

        mvc.perform(get(SETTINGS).with(ana()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statusEmailEnabled").value(true))
                .andExpect(jsonPath("$.emailAvailable").value(false))
                .andExpect(jsonPath("$.pushPublicKey").isEmpty());
    }

    @Test
    void changesOnlyTheSessionAccount() throws Exception {
        when(settings.changeStatusEmail(ANA.id(), false)).thenReturn(new NotificationSettings(false, true, null));

        mvc.perform(put(SETTINGS)
                        .with(ana())
                        .with(spaCsrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"statusEmailEnabled\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statusEmailEnabled").value(false));
        verify(settings).changeStatusEmail(ANA.id(), false);
    }

    @Test
    void refusesWithoutTheValue() throws Exception {
        mvc.perform(put(SETTINGS)
                        .with(ana())
                        .with(spaCsrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(settings);
    }

    @Test
    void requiresSessionAndCsrf() throws Exception {
        mvc.perform(get(SETTINGS)).andExpect(status().isUnauthorized());
        mvc.perform(put(SETTINGS)
                        .with(ana())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"statusEmailEnabled\":false}"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(settings);
    }
}
