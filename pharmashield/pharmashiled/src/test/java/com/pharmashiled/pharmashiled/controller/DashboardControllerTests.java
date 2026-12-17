package com.pharmashiled.pharmashiled.controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import com.pharmashiled.pharmashiled.service.AdrMlClientService;
import com.pharmashiled.pharmashiled.enums.AppRole;
import com.pharmashiled.pharmashiled.repository.AppUserRepository;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import com.pharmashiled.pharmashiled.dto.AdrAnalysisRequest;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_EACH_TEST_METHOD)
class DashboardControllerTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AppUserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private MockHttpSession session;

    @BeforeEach
    void setUp() throws Exception {
        session = AuthTestSupport.createAndLogin(
                mockMvc, userRepository, passwordEncoder, AppRole.MEDICAL_REVIEWER
        );
    }

    @MockitoBean
    private AdrMlClientService adrMlClientService;

    @Test
    void returnsZeroCountsAndEmptyListsWhenNoReportsExist() throws Exception {
        mockMvc.perform(get("/api/dashboard/summary").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalReports").value(0))
                .andExpect(jsonPath("$.highPriority").value(0))
                .andExpect(jsonPath("$.mediumPriority").value(0))
                .andExpect(jsonPath("$.lowPriority").value(0))
                .andExpect(jsonPath("$.pendingReview").value(0))
                .andExpect(jsonPath("$.approvedReview").value(0))
                .andExpect(jsonPath("$.rejectedReview").value(0))
                .andExpect(jsonPath("$.topSymptoms").isEmpty())
                .andExpect(jsonPath("$.topMedicines").isEmpty())
                .andExpect(jsonPath("$.dataNote").value(containsString("inference snapshot captured at submission")));
    }

    @Test
    void calculatesSummaryForOneReport() throws Exception {
        createReport("DemoMedicine", "Headache and nausea");

        mockMvc.perform(get("/api/dashboard/summary").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalReports").value(1))
                .andExpect(jsonPath("$.highPriority").value(0))
                .andExpect(jsonPath("$.mediumPriority").value(1))
                .andExpect(jsonPath("$.lowPriority").value(0))
                .andExpect(jsonPath("$.pendingReview").value(1))
                .andExpect(jsonPath("$.topSymptoms[0].symptom").value("Headache"))
                .andExpect(jsonPath("$.topSymptoms[0].count").value(1))
                .andExpect(jsonPath("$.topSymptoms[1].symptom").value("Nausea"))
                .andExpect(jsonPath("$.topMedicines[0].medicineName").value("DemoMedicine"))
                .andExpect(jsonPath("$.topMedicines[0].count").value(1));
    }

    @Test
    void countsPriorityAndReviewStatusesAcrossMultipleReports() throws Exception {
        String highPriorityId = createReport("DemoMedicine", "Difficulty breathing");
        String mediumPriorityId = createReport("DemoMedicine", "Headache and nausea");
        createReport("OtherMedicine", "Headache");
        reviewReport(highPriorityId, "APPROVED");
        reviewReport(mediumPriorityId, "REJECTED");

        mockMvc.perform(get("/api/dashboard/summary").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalReports").value(3))
                .andExpect(jsonPath("$.highPriority").value(1))
                .andExpect(jsonPath("$.mediumPriority").value(1))
                .andExpect(jsonPath("$.lowPriority").value(1))
                .andExpect(jsonPath("$.pendingReview").value(1))
                .andExpect(jsonPath("$.approvedReview").value(1))
                .andExpect(jsonPath("$.rejectedReview").value(1))
                .andExpect(jsonPath("$.topSymptoms[0].symptom").value("Headache"))
                .andExpect(jsonPath("$.topSymptoms[0].count").value(2))
                .andExpect(jsonPath("$.topMedicines[0].medicineName").value("DemoMedicine"))
                .andExpect(jsonPath("$.topMedicines[0].count").value(2));
    }

    @Test
    void countsRepeatedSymptomsOnlyOncePerReport() throws Exception {
        createReport("DemoMedicine", "Headache, headache, and nausea");
        createReport("OtherMedicine", "Headache");

        mockMvc.perform(get("/api/dashboard/summary").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalReports").value(2))
                .andExpect(jsonPath("$.topSymptoms[0].symptom").value("Headache"))
                .andExpect(jsonPath("$.topSymptoms[0].count").value(2))
                .andExpect(jsonPath("$.topSymptoms[1].symptom").value("Nausea"))
                .andExpect(jsonPath("$.topSymptoms[1].count").value(1));
    }

    @Test
    void reflectsReportsAddedAfterAnEarlierDashboardRequest() throws Exception {
        createReport("DemoMedicine", "Headache");
        mockMvc.perform(get("/api/dashboard/summary").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalReports").value(1));

        createReport("DemoMedicine", "Nausea");
        mockMvc.perform(get("/api/dashboard/summary").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalReports").value(2))
                .andExpect(jsonPath("$.topMedicines[0].count").value(2));
    }

    @Test
    void reportSubmissionCallsMlButDashboardDoesNotAndAllowsLocalFrontend() throws Exception {
        createReport("DemoMedicine", "Difficulty in breathing");

        mockMvc.perform(get("/api/dashboard/summary")
                        .session(session)
                        .header("Origin", "http://localhost:5500"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5500"))
                .andExpect(header().string("Access-Control-Allow-Credentials", "true"))
                .andExpect(jsonPath("$.highPriority").value(1))
                .andExpect(jsonPath("$.dataNote").value(containsString("no ML requests are made")));

        verify(adrMlClientService, times(1)).predict(any(AdrAnalysisRequest.class));
    }

    @Test
    void severeReportsRemainHighPriorityAndEachSubmissionUsesMl() throws Exception {
        createReport("DemoMedicine", "Anaphylaxis");
        createReport("OtherMedicine", "Patient was hospitalized after dose");

        mockMvc.perform(get("/api/dashboard/summary").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalReports").value(2))
                .andExpect(jsonPath("$.highPriority").value(2))
                .andExpect(jsonPath("$.pendingReview").value(2));

        mockMvc.perform(get("/api/reports").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].priority").value("HIGH"))
                .andExpect(jsonPath("$[1].priority").value("HIGH"));

        verify(adrMlClientService, times(2)).predict(any(AdrAnalysisRequest.class));
    }

    private String createReport(String medicineName, String symptoms) throws Exception {
        String body = """
                {
                  "patientAge": 25,
                  "gender": "Female",
                  "medicineName": "%s",
                  "dosage": "500 mg",
                  "reactionDate": "2026-12-12",
                  "reportedSymptoms": "%s",
                  "description": "Synthetic demonstration report"
                }
                """.formatted(medicineName, symptoms);

        MvcResult result = mockMvc.perform(post("/api/reports")
                        .session(session)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();
        String location = result.getResponse().getHeader("Location");
        return location.substring(location.lastIndexOf('/') + 1);
    }

    private void reviewReport(String reportId, String status) throws Exception {
        mockMvc.perform(post("/api/reports/{id}/review", reportId)
                        .session(session)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "status": "%s",
                                  "reviewerNotes": "Reviewed for demonstration purposes.",
                                  "clinicalFindings": "Synthetic clinical findings",
                                  "symptomAssessment": "Synthetic symptom assessment",
                                  "reviewComments": "Synthetic review comments",
                                  "recommendations": "Synthetic recommendations"
                                }
                                """.formatted(status)))
                .andExpect(status().isOk());
    }
}
