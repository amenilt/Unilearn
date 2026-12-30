package com.unilearn.quiz.security;

import com.unilearn.quiz.config.KeycloakRoleConverter;
import com.unilearn.quiz.config.SecurityConfig;
import com.unilearn.quiz.controller.QuizController;
import com.unilearn.quiz.dto.QuizResponse;
import com.unilearn.quiz.exception.GlobalExceptionHandler;
import com.unilearn.quiz.service.QuizService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Droits de MS2 : 401 sans jeton, 403 si le role ne suffit pas, sinon la requete passe. */
@WebMvcTest(QuizController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class})
class QuizSecurityTest {
    private static final String QUIZ_JSON = """
            {"courseId":1,"title":"Java","duration":20,"questions":[{"text":"Q?","points":1,
             "options":[{"text":"Oui","correct":true},{"text":"Non","correct":false}]}]}""";

    @Autowired
    private MockMvc mockMvc;
    @MockBean
    private QuizService quizService;
    @MockBean
    private JwtDecoder jwtDecoder;

    @Test
    void withoutTokenReturns401() throws Exception {
        mockMvc.perform(get("/api/quizzes")).andExpect(status().isUnauthorized());
    }

    @Test
    void studentCanReadQuizzes() throws Exception {
        when(quizService.findAll(any())).thenReturn(List.of());
        mockMvc.perform(get("/api/quizzes").with(jwt().authorities(new SimpleGrantedAuthority("ROLE_STUDENT"))))
                .andExpect(status().isOk());
    }

    @Test
    void studentCannotCreateQuiz() throws Exception {
        mockMvc.perform(post("/api/quizzes").contentType(MediaType.APPLICATION_JSON).content(QUIZ_JSON)
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_STUDENT"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void teacherCanCreateQuiz() throws Exception {
        when(quizService.create(any())).thenReturn(new QuizResponse(9L, 1L, "Java", 20, List.of()));
        mockMvc.perform(post("/api/quizzes").contentType(MediaType.APPLICATION_JSON).content(QUIZ_JSON)
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_TEACHER"))))
                .andExpect(status().isCreated());
    }

    @Test
    void teacherCannotDelete() throws Exception {
        mockMvc.perform(delete("/api/quizzes/1").with(jwt().authorities(new SimpleGrantedAuthority("ROLE_TEACHER"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void keycloakAdminRoleAllowsDelete() throws Exception {
        // jeton au format Keycloak : realm_access.roles = ["admin"] -> converti en ROLE_ADMIN
        mockMvc.perform(delete("/api/quizzes/1").with(jwt()
                        .jwt(token -> token.claim("realm_access", Map.of("roles", List.of("admin"))))
                        .authorities(new KeycloakRoleConverter())))
                .andExpect(status().isNoContent());
    }
}
