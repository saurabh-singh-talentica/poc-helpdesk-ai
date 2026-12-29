package com.helpdesk.ai.controller;

import com.helpdesk.ai.config.SecurityConfig;
import com.helpdesk.ai.security.CustomAccessDeniedHandler;
import com.helpdesk.ai.security.CustomAuthenticationEntryPoint;
import com.helpdesk.ai.security.JwtAuthenticationFilter;
import com.helpdesk.ai.security.JwtService;
import com.helpdesk.ai.security.SecurityProblemDetailWriter;
import com.helpdesk.ai.security.TokenBlacklistService;
import com.helpdesk.ai.service.AuthService;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AuthController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, CustomAuthenticationEntryPoint.class,
        CustomAccessDeniedHandler.class, SecurityProblemDetailWriter.class})
class RegistrationValidationTest {
    @Autowired MockMvc mvc;
    @MockitoBean AuthService authService;
    @MockitoBean JwtService jwtService;
    @MockitoBean TokenBlacklistService tokenBlacklistService;

    @ParameterizedTest
    @CsvSource({
            "'', Role is required",
            "'   ', Role is required",
            "Postman, Invalid user role. Use CUSTOMER or AGENT."
    })
    void rejectsInvalidRoleWithoutAuthentication(String role, String message) throws Exception {
        mvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"firstName":"Arya","lastName":"Vart","email":"arya@example.com",
                                 "password":"example123","location":"Pune","role":"%s"}
                                """.formatted(role)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.role").value(message));
        verifyNoInteractions(authService);
    }
}
