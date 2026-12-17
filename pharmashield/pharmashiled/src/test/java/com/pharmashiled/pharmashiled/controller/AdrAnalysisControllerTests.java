package com.pharmashiled.pharmashiled.controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import com.pharmashiled.pharmashiled.enums.AppRole;
import com.pharmashiled.pharmashiled.repository.AppUserRepository;

import java.util.List;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class AdrAnalysisControllerTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AppUserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private MockHttpSession session;

    @BeforeEach
    void setUp() throws Exception {
        session = AuthTestSupport.createAndLogin(mockMvc, userRepository, passwordEncoder, AppRole.USER);
    }

    @Test
    void assessesMultipleReportedSymptomsAsMediumPriority() throws Exception {
        mockMvc.perform(post("/api/analysis/analyze")
                        .session(session)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request("DemoMedicine", "Headache and nausea")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.medicineName").value("DemoMedicine"))
                .andExpect(jsonPath("$.reportedSymptoms").value("Headache and nausea"))
                .andExpect(jsonPath("$.extractedSymptoms[0]").value("Headache"))
                .andExpect(jsonPath("$.extractedSymptoms[1]").value("Nausea"))
                .andExpect(jsonPath("$.matchedKeywords[0]").value("headache"))
                .andExpect(jsonPath("$.matchedKeywords[1]").value("nausea"))
                .andExpect(jsonPath("$.priority").value("MEDIUM"))
                .andExpect(jsonPath("$.requiresHumanReview").value(true))
                .andExpect(jsonPath("$.mlAvailable").value(false))
                .andExpect(jsonPath("$.disclaimer").value(
                        "Experimental software output from demo rules. Not a medical diagnosis or validated clinical risk score."));
    }

    @Test
    void assignsHighPriorityForSevereWarningKeyword() throws Exception {
        mockMvc.perform(post("/api/analysis/analyze")
                        .session(session)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request("DemoMedicine", "Difficulty breathing")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.priority").value("HIGH"))
                .andExpect(jsonPath("$.matchedWarningKeywords[0]").value("difficulty breathing"))
                .andExpect(jsonPath("$.requiresHumanReview").value(true));
    }

    @Test
    void assignsHighPriorityForEveryFastApiSevereWarningPhrase() throws Exception {
        List<String> severePhrases = List.of(
                "anaphylaxis",
                "difficulty breathing",
                "difficulty in breathing",
                "breathing difficulty",
                "shortness of breath",
                "trouble breathing",
                "unable to breathe",
                "cannot breathe",
                "hospitalization",
                "hospitalized"
        );

        for (String phrase : severePhrases) {
            mockMvc.perform(post("/api/analysis/analyze")
                            .session(session)
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(request("DemoMedicine", phrase)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.priority").value("HIGH"))
                    .andExpect(jsonPath("$.matchedWarningKeywords[0]").value(phrase))
                    .andExpect(jsonPath("$.requiresHumanReview").value(true));
        }
    }

    @Test
    void returnsLowPriorityWithoutInventingUnmatchedInformation() throws Exception {
        mockMvc.perform(post("/api/analysis/analyze")
                        .session(session)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request("UnlistedMedicine", "Unlisted symptom")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.medicineName").doesNotExist())
                .andExpect(jsonPath("$.identifiedMedicineNames").isEmpty())
                .andExpect(jsonPath("$.reportedSymptoms").value("Unlisted symptom"))
                .andExpect(jsonPath("$.extractedSymptoms").isEmpty())
                .andExpect(jsonPath("$.matchedKeywords").isEmpty())
                .andExpect(jsonPath("$.priority").value("LOW"))
                .andExpect(jsonPath("$.explanation").value(
                        org.hamcrest.Matchers.containsString("No medicine from the configured demo list matched")));
    }

    @Test
    void rejectsEmptySymptomsAndMissingMedicineName() throws Exception {
        mockMvc.perform(post("/api/analysis/analyze")
                        .session(session)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request("DemoMedicine", " ")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.reportedSymptoms").exists());

        mockMvc.perform(post("/api/analysis/analyze")
                        .session(session)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request("", "Headache")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.medicineName").exists());
    }

    private String request(String medicineName, String reportedSymptoms) {
        return """
                {
                  "medicineName": "%s",
                  "dosage": "500 mg",
                  "reportedSymptoms": "%s",
                  "description": "Synthetic demonstration report"
                }
                """.formatted(medicineName, reportedSymptoms);
    }
}
