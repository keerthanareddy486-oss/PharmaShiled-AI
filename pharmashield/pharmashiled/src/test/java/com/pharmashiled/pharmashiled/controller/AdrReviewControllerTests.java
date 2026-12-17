package com.pharmashiled.pharmashiled.controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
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
import com.pharmashiled.pharmashiled.repository.AdrReportReviewRepository;
import com.pharmashiled.pharmashiled.entity.AppUser;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class AdrReviewControllerTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AppUserRepository userRepository;

    @Autowired
    private AdrReportRepository reportRepository;

    @Autowired
    private AdrReportReviewRepository reviewRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private MockHttpSession session;

    @BeforeEach
    void setUp() throws Exception {
        reviewRepository.deleteAll();
        reportRepository.deleteAll();
        session = AuthTestSupport.createAndLogin(
                mockMvc, userRepository, passwordEncoder, AppRole.MEDICAL_REVIEWER
        );
    }

    @Test
    void reviewsReportAsPendingAndPreservesOriginalReportFields() throws Exception {
        String reportId = createReport();

        mockMvc.perform(get("/api/reports/{id}", reportId).session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reviewStatus").value("PENDING"));

        mockMvc.perform(post("/api/reports/{id}/review", reportId)
                        .session(session)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reviewRequest("PENDING", "Reviewed for demonstration purposes.")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reportId").value(reportId))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.reviewerNotes").value("Reviewed for demonstration purposes."))
                .andExpect(jsonPath("$.message").value(containsString("does not establish medical causation")));

        mockMvc.perform(get("/api/reports/{id}", reportId).session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reviewStatus").value("PENDING"))
                .andExpect(jsonPath("$.reviewerNotes").value("Reviewed for demonstration purposes."))
                .andExpect(jsonPath("$.medicineName").value("DemoMedicine"))
                .andExpect(jsonPath("$.reportedSymptoms").value("Headache and nausea"))
                .andExpect(jsonPath("$.patientAge").value(25));
    }

    @Test
    void canApproveOrRejectReportsStillPending() throws Exception {
        String approvedReportId = createReport();
        mockMvc.perform(post("/api/reports/{id}/review", approvedReportId)
                        .session(session)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reviewRequest("APPROVED", "Reviewed for demonstration purposes.")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));

        String rejectedReportId = createReport();
        mockMvc.perform(post("/api/reports/{id}/review", rejectedReportId)
                        .session(session)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reviewRequest("REJECTED", "Reviewed for demonstration purposes.")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"));
    }

    @Test
    void rejectsInvalidStatusAndEmptyReviewRequest() throws Exception {
        String reportId = createReport();

        mockMvc.perform(post("/api/reports/{id}/review", reportId)
                        .session(session)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reviewRequest("INVALID", "Reviewed for demonstration purposes.")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("status PENDING, APPROVED, or REJECTED")));

        mockMvc.perform(post("/api/reports/{id}/review", reportId)
                        .session(session)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.status").exists());
    }

    @Test
    void returnsNotFoundForMissingReportAndConflictForFinalizedStatusChange() throws Exception {
        mockMvc.perform(post("/api/reports/{id}/review", "missing-report")
                        .session(session)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reviewRequest("APPROVED", "Reviewed for demonstration purposes.")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("ADR report not found for ID: missing-report"));

        String reportId = createReport();
        mockMvc.perform(post("/api/reports/{id}/review", reportId)
                        .session(session)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reviewRequest("APPROVED", "Reviewed for demonstration purposes.")))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/reports/{id}/review", reportId)
                        .session(session)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reviewRequest("REJECTED", "Reviewed for demonstration purposes.")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(containsString("finalized review cannot be changed")));

        mockMvc.perform(get("/api/reports/{id}", reportId).session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reviewStatus").value("APPROVED"));
    }

    @Test
    void savesDetailedReviewOnceAndPublishesItOnTheOriginalReport() throws Exception {
        String reportId = createReport();
        String review = """
                {
                  "status":"APPROVED",
                  "clinicalFindings":"Synthetic finding",
                  "symptomAssessment":"Synthetic symptom assessment",
                  "reviewComments":"Synthetic reviewer comment",
                  "recommendations":"Contact the care team if symptoms worsen"
                }
                """;
        mockMvc.perform(post("/api/reports/{id}/review", reportId)
                        .session(session).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(review))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.review.reviewId").isNotEmpty())
                .andExpect(jsonPath("$.review.reviewerName").isNotEmpty());

        mockMvc.perform(get("/api/reports/{id}", reportId).session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reviewStatus").value("APPROVED"))
                .andExpect(jsonPath("$.review.clinicalFindings").value("Synthetic finding"))
                .andExpect(jsonPath("$.review.symptomAssessment").value("Synthetic symptom assessment"))
                .andExpect(jsonPath("$.review.recommendations").value("Contact the care team if symptoms worsen"));

        mockMvc.perform(post("/api/reports/{id}/review", reportId)
                        .session(session).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(review))
                .andExpect(status().isConflict());
    }

    @Test
    void incompleteFinalReviewIsRejectedAndLeavesReportPending() throws Exception {
        String reportId = createReport();
        mockMvc.perform(post("/api/reports/{id}/review", reportId)
                        .session(session).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"APPROVED\",\"reviewerNotes\":\"Synthetic notes only\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("Clinical review findings is required")));
        mockMvc.perform(get("/api/reports/{id}", reportId).session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reviewStatus").value("PENDING"))
                .andExpect(jsonPath("$.review").value(org.hamcrest.Matchers.nullValue()));
    }

    @Test
    void activeResearcherCanViewQueueAndSubmitReview() throws Exception {
        String reportId = createReport();
        String identity = "researcher-" + java.util.UUID.randomUUID().toString().substring(0, 8);
        userRepository.saveAndFlush(new AppUser("Synthetic Researcher", identity + "@example.test", identity,
                passwordEncoder.encode(AuthTestSupport.PASSWORD), AppRole.RESEARCHER));
        MockHttpSession researcherSession = AuthTestSupport.login(mockMvc, identity, AuthTestSupport.PASSWORD);

        mockMvc.perform(get("/api/reports").session(researcherSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(reportId));
        mockMvc.perform(post("/api/reports/{id}/review", reportId)
                        .session(researcherSession).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"APPROVED","clinicalFindings":"Synthetic findings",
                                "symptomAssessment":"Synthetic assessment","reviewComments":"Synthetic comments",
                                "recommendations":"Synthetic recommendations"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.review.reviewerName").value("Synthetic Researcher"));
    }

    private String createReport() throws Exception {
        String reportBody = """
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
                        .content(reportBody))
                .andExpect(status().isCreated())
                .andReturn();

        String location = result.getResponse().getHeader("Location");
        return location.substring(location.lastIndexOf('/') + 1);
    }

    private String reviewRequest(String status, String reviewerNotes) {
        return """
                {
                  "status": "%s",
                  "reviewerNotes": "%s",
                  "clinicalFindings": "Synthetic clinical findings",
                  "symptomAssessment": "Synthetic symptom assessment",
                  "reviewComments": "Synthetic review comments",
                  "recommendations": "Synthetic recommendations"
                }
                """.formatted(status, reviewerNotes);
    }
}
