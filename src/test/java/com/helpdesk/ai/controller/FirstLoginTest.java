package com.helpdesk.ai.controller;

import com.helpdesk.ai.config.SecurityConfig;
import com.helpdesk.ai.entity.AppUser;
import com.helpdesk.ai.entity.PasswordResetToken;
import com.helpdesk.ai.enums.UserRole;
import com.helpdesk.ai.repository.AppUserRepository;
import com.helpdesk.ai.repository.CustomerRepository;
import com.helpdesk.ai.repository.PasswordResetTokenRepository;
import com.helpdesk.ai.repository.SupportAgentRepository;
import com.helpdesk.ai.security.CustomAccessDeniedHandler;
import com.helpdesk.ai.security.CustomAuthenticationEntryPoint;
import com.helpdesk.ai.security.CustomUserDetailsService;
import com.helpdesk.ai.security.JwtAuthenticationFilter;
import com.helpdesk.ai.security.JwtService;
import com.helpdesk.ai.security.SecurityProblemDetailWriter;
import com.helpdesk.ai.security.TokenBlacklistService;
import com.helpdesk.ai.service.SupportAgentService;
import com.helpdesk.ai.service.impl.AuthServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.AdditionalAnswers.returnsFirstArg;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(controllers = {AuthController.class, SupportAgentController.class},
        properties = "app.jwt.secret=local-test-only-signing-key-for-first-login")
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, JwtService.class, CustomUserDetailsService.class,
        AuthServiceImpl.class, CustomAuthenticationEntryPoint.class, CustomAccessDeniedHandler.class,
        SecurityProblemDetailWriter.class})
class FirstLoginTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired JwtService jwt;
    @MockitoBean AppUserRepository users;
    @MockitoBean CustomerRepository customers;
    @MockitoBean SupportAgentRepository agents;
    @MockitoBean PasswordResetTokenRepository tokens;
    @MockitoBean TokenBlacklistService blacklist;
    @MockitoBean SupportAgentService agentService;

    private AppUser account;

    @BeforeEach
    void storeAccountInMemory() {
        when(users.save(any(AppUser.class))).thenAnswer(call -> {
            account = call.getArgument(0);
            if (account.getId() == null) {
                ReflectionTestUtils.setField(account, "id", UUID.randomUUID());
            }
            return account;
        });
        when(users.findByEmailIgnoreCase("arya@example.com")).thenAnswer(call -> Optional.ofNullable(account));
        when(customers.save(any())).thenAnswer(returnsFirstArg());
        when(agents.save(any())).thenAnswer(returnsFirstArg());
    }

    private String registration(UserRole role) {
        return """
                {"firstName":"Arya","lastName":"Vart","email":"arya@example.com",
                 "password":"temporary123","location":"Pune","role":"%s"}
                """.formatted(role);
    }

    private void registerAsAdmin(UserRole role) throws Exception {
        AppUser admin = new AppUser("admin@example.com", "unused", UserRole.ADMIN, true, false);
        ReflectionTestUtils.setField(admin, "id", UUID.randomUUID());
        mvc.perform(post("/api/v1/auth/register").header("Authorization", "Bearer " + jwt.generateAccessToken(admin))
                        .contentType(MediaType.APPLICATION_JSON).content(registration(role)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.mustChangePassword").value(true))
                .andExpect(jsonPath("$.accessToken").doesNotExist())
                .andExpect(jsonPath("$.expiresIn").value(0));
        assertTrue(account.isMustChangePassword());
    }

    private String login(String password, boolean restricted) throws Exception {
        var result = mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"arya@example.com","password":"%s"}
                                """.formatted(password)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mustChangePassword").value(restricted))
                .andReturn();
        return "Bearer " + mapper.readTree(result.getResponse().getContentAsString()).get("accessToken").asString();
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"AGENT", "CUSTOMER"})
    void adminAssignedPasswordRestrictsBusinessAccess(UserRole role) throws Exception {
        registerAsAdmin(role);
        String bearer = login("temporary123", true);
        for (String path : new String[]{"/tickets", "/tickets/123/history", "/customers", "/agents"}) {
            mvc.perform(get("/api/v1" + path).header("Authorization", bearer)).andExpect(status().isForbidden());
        }
        mvc.perform(get("/api/v1/auth/me").header("Authorization", bearer))
                .andExpect(status().isOk()).andExpect(jsonPath("$.mustChangePassword").value(true));
        mvc.perform(post("/api/v1/auth/logout").header("Authorization", bearer)).andExpect(status().isOk());
    }

    @Test
    void agentNeedsFreshLoginAfterChangingPassword() throws Exception {
        registerAsAdmin(UserRole.AGENT);
        String firstLogin = login("temporary123", true);
        mvc.perform(post("/api/v1/auth/change-password").header("Authorization", firstLogin)
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"currentPassword":"temporary123","newPassword":"personal456"}
                                """))
                .andExpect(status().isOk());
        assertFalse(account.isMustChangePassword());
        verify(blacklist).revoke(anyString(), any());
        // Even when revocation storage is unavailable, the old token cannot gain a role.
        mvc.perform(get("/api/v1/agents").header("Authorization", firstLogin)).andExpect(status().isForbidden());
        String freshLogin = login("personal456", false);
        mvc.perform(get("/api/v1/agents").header("Authorization", freshLogin)).andExpect(status().isOk());
    }

    @Test
    void resettingToSameTemporaryPasswordCannotClearFlag() throws Exception {
        registerAsAdmin(UserRole.AGENT);
        var token = new PasswordResetToken(account, "hash", Instant.now().plusSeconds(60));
        when(tokens.findByTokenHash(anyString())).thenReturn(Optional.of(token));
        mvc.perform(post("/api/v1/auth/reset-password").contentType(MediaType.APPLICATION_JSON).content("""
                        {"token":"sample","newPassword":"temporary123"}
                        """))
                .andExpect(status().isBadRequest());
        assertTrue(account.isMustChangePassword());
        assertFalse(token.isUsed());
    }

    @Test
    void customerSelfRegistrationStillSignsIn() throws Exception {
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(registration(UserRole.CUSTOMER)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.mustChangePassword").value(false))
                .andExpect(jsonPath("$.accessToken").isNotEmpty());
    }

    @Test
    void anonymousCallerCannotCreateAnAgent() throws Exception {
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(registration(UserRole.AGENT)))
                .andExpect(status().isUnauthorized());
        verify(users, never()).save(any());
    }
}
