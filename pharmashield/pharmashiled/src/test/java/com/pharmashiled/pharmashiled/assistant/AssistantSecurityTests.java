package com.pharmashiled.pharmashiled.assistant;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class AssistantSecurityTests {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AssistantService assistantService;

    @Test
    void rejectsUnauthenticatedAssistantRequest() throws Exception {
        mockMvc.perform(post("/api/assistant/chat")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody()))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(assistantService);
    }

    @Test
    void rejectsAuthenticatedAssistantRequestWithoutCsrf() throws Exception {
        mockMvc.perform(post("/api/assistant/chat")
                        .with(user("synthetic-user").roles("USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody()))
                .andExpect(status().isForbidden());

        verifyNoInteractions(assistantService);
    }

    private static String requestBody() {
        return "{\"intent\":\"CONVERSATION\",\"message\":\"Synthetic question\",\"allowExternalProcessing\":false}";
    }
}
