package com.pharmashiled.pharmashiled.controller;

import com.pharmashiled.pharmashiled.entity.AppUser;
import com.pharmashiled.pharmashiled.enums.AppRole;
import com.pharmashiled.pharmashiled.repository.AppUserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.mock.web.MockHttpSession;

import java.util.UUID;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

final class AuthTestSupport {

    static final String PASSWORD = "DemoPassword!123";

    private AuthTestSupport() {
    }

    static MockHttpSession createAndLogin(
            MockMvc mockMvc,
            AppUserRepository userRepository,
            PasswordEncoder passwordEncoder,
            AppRole role
    ) throws Exception {
        String identity = "t-" + UUID.randomUUID().toString().substring(0, 8);
        userRepository.saveAndFlush(new AppUser(
                "Synthetic Test User",
                identity + "@example.test",
                identity,
                passwordEncoder.encode(PASSWORD),
                role
        ));
        return login(mockMvc, identity, PASSWORD);
    }

    static MockHttpSession login(MockMvc mockMvc, String identity, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .contentType("application/json")
                        .content("""
                                {"identity":"%s","password":"%s"}
                                """.formatted(identity, password)))
                .andExpect(status().isOk())
                .andReturn();
        return (MockHttpSession) result.getRequest().getSession(false);
    }
}
