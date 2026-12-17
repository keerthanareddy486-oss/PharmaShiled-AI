package com.pharmashiled.pharmashiled.controller;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import com.pharmashiled.pharmashiled.enums.AppRole;
import com.pharmashiled.pharmashiled.repository.AppUserRepository;
import com.pharmashiled.pharmashiled.repository.AdrReportRepository;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class AdrReportControllerTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AppUserRepository userRepository;

    @Autowired
    private AdrReportRepository reportRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private MockHttpSession session;

    @BeforeEach
    void setUp() throws Exception {
        reportRepository.deleteAll();
        session = AuthTestSupport.createAndLogin(mockMvc, userRepository, passwordEncoder, AppRole.USER);
    }

    @Test
    void createsListsAndRetrievesReportAndReturnsNotFoundForUnknownId() throws Exception {
        mockMvc.perform(get("/api/reports").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$").isEmpty());

        String requestBody = """
                {
                  "patientAge": 25,
                  "gender": "Female",
                  "medicineName": "DemoMedicine",
                  "dosage": "500 mg",
                  "reactionDate": "2026-12-12",
                  "reportedSymptoms": "Headache and nausea",
                  "description": "Synthetic demonstration report"
                }
                """;

        MvcResult result = mockMvc.perform(post("/api/reports")
                        .session(session)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andExpect(jsonPath("$.medicineName").value("DemoMedicine"))
                .andExpect(jsonPath("$.reactionDate").value("2026-12-12"))
                .andReturn();

        String location = result.getResponse().getHeader("Location");
        String reportId = location.substring(location.lastIndexOf('/') + 1);

        mockMvc.perform(get("/api/reports").session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(reportId)));

        mockMvc.perform(get("/api/reports/{id}", reportId).session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(reportId))
                .andExpect(jsonPath("$.reportedSymptoms").value("Headache and nausea"));

        mockMvc.perform(get("/api/reports/{id}", "missing-report").session(session))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("ADR report not found."));
    }

    @Test
    void returnsBadRequestForInvalidFieldsAndReactionDate() throws Exception {
        String invalidFields = invalidRequest(121);

        mockMvc.perform(post("/api/reports")
                        .session(session)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidFields))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Request validation failed"))
                .andExpect(jsonPath("$.errors.patientAge").exists())
                .andExpect(jsonPath("$.errors.gender").exists())
                .andExpect(jsonPath("$.errors.medicineName").exists())
                .andExpect(jsonPath("$.errors.dosage").exists())
                .andExpect(jsonPath("$.errors.reportedSymptoms").exists());

        mockMvc.perform(post("/api/reports")
                        .session(session)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidRequest(0)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.patientAge").exists());

        String invalidDate = """
                {
                  "patientAge": 25,
                  "gender": "Female",
                  "medicineName": "DemoMedicine",
                  "dosage": "500 mg",
                  "reactionDate": "12/12/2026",
                  "reportedSymptoms": "Headache and nausea"
                }
                """;

        mockMvc.perform(post("/api/reports")
                        .session(session)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidDate))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(
                        "Invalid request body. Use the required field types and reactionDate format YYYY-MM-DD."));
    }

    private String invalidRequest(int age) {
        return """
                {
                  "patientAge": %d,
                  "gender": "",
                  "medicineName": " ",
                  "dosage": "",
                  "reactionDate": "2026-12-12",
                  "reportedSymptoms": "",
                  "description": "Synthetic demonstration report"
                }
                """.formatted(age);
    }
}
