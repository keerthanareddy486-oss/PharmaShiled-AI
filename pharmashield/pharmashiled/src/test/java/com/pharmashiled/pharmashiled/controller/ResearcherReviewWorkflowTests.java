package com.pharmashiled.pharmashiled.controller;

import com.pharmashiled.pharmashiled.entity.AppUser;
import com.pharmashiled.pharmashiled.entity.ExpertVerificationApplication;
import com.pharmashiled.pharmashiled.enums.AppRole;
import com.pharmashiled.pharmashiled.repository.AppUserRepository;
import com.pharmashiled.pharmashiled.repository.AdrReportReviewRepository;
import com.pharmashiled.pharmashiled.repository.AdrReportRepository;
import com.pharmashiled.pharmashiled.repository.ExpertVerificationApplicationRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.UUID;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_EACH_TEST_METHOD)
class ResearcherReviewWorkflowTests {
    @Autowired private MockMvc mockMvc;
    @Autowired private AppUserRepository users;
    @Autowired private AdrReportRepository reports;
    @Autowired private AdrReportReviewRepository reviews;
    @Autowired private ExpertVerificationApplicationRepository applications;
    @Autowired private PasswordEncoder passwordEncoder;

    @Test
    void patientReportIsReviewedByAdminApprovedResearcherAndPublishedToPatientAndAdmin() throws Exception {
        MockHttpSession patient = AuthTestSupport.createAndLogin(mockMvc, users, passwordEncoder, AppRole.USER);
        MvcResult created = mockMvc.perform(post("/api/reports").session(patient).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"patientAge":34,"gender":"Not specified","medicineName":"DemoMedicine",
                                "dosage":"Synthetic 100 mg","reactionDate":"2026-12-15",
                                "reportedSymptoms":"Synthetic headache and nausea",
                                "description":"Fictional workflow test report."}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.reviewStatus").value("PENDING"))
                .andReturn();
        String reportId = created.getResponse().getHeader("Location").replace("/api/reports/", "");

        String pendingIdentity = "researcher-" + UUID.randomUUID().toString().substring(0, 8);
        AppUser pendingResearcher = new AppUser("Synthetic Researcher", pendingIdentity + "@example.test",
                pendingIdentity, passwordEncoder.encode(AuthTestSupport.PASSWORD), AppRole.USER);
        pendingResearcher.submitForVerification();
        users.saveAndFlush(pendingResearcher);
        ExpertVerificationApplication application = applications.saveAndFlush(new ExpertVerificationApplication(
                pendingResearcher, AppRole.RESEARCHER, "Synthetic Researcher", "Example Institute", "Synthetic ID"));
        MockHttpSession pendingSession = AuthTestSupport.login(mockMvc, pendingIdentity, AuthTestSupport.PASSWORD);
        mockMvc.perform(get("/api/reports").session(pendingSession)).andExpect(status().isForbidden());
        mockMvc.perform(post("/api/reports/{id}/review", reportId).session(pendingSession).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"APPROVED\"}"))
                .andExpect(status().isForbidden());

        String adminIdentity = "admin-" + UUID.randomUUID().toString().substring(0, 8);
        users.saveAndFlush(new AppUser("Synthetic Administrator", adminIdentity + "@example.test", adminIdentity,
                passwordEncoder.encode(AuthTestSupport.PASSWORD), AppRole.ADMIN));
        MockHttpSession admin = AuthTestSupport.login(mockMvc, adminIdentity, AuthTestSupport.PASSWORD);
        mockMvc.perform(get("/api/admin/verification-applications").session(admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].status").value("PENDING_VERIFICATION"));
        mockMvc.perform(post("/api/admin/verification-applications/{id}/decision", application.getId())
                        .session(admin).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"APPROVED\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ACTIVE"));
        org.junit.jupiter.api.Assertions.assertEquals(AppRole.RESEARCHER,
                users.findById(pendingResearcher.getId()).orElseThrow().getRole());

        MockHttpSession researcher = AuthTestSupport.login(mockMvc, pendingIdentity, AuthTestSupport.PASSWORD);
        mockMvc.perform(get("/api/reports").session(researcher))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].id").value(reportId));
        mockMvc.perform(post("/api/reports/{id}/review", reportId).session(researcher).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"status":"APPROVED","clinicalFindings":"Synthetic clinical findings",
                                "symptomAssessment":"Synthetic symptom assessment","reviewComments":"Synthetic review comments",
                                "recommendations":"Synthetic recommendation"}
                                """))
                .andExpect(status().isOk()).andExpect(jsonPath("$.review.reviewId").isNotEmpty())
                .andExpect(jsonPath("$.review.reviewerName").value("Synthetic Researcher"));

        mockMvc.perform(get("/api/reports/{id}", reportId).session(patient))
                .andExpect(status().isOk()).andExpect(jsonPath("$.reviewStatus").value("APPROVED"))
                .andExpect(jsonPath("$.review.clinicalFindings").value("Synthetic clinical findings"))
                .andExpect(jsonPath("$.review.recommendations").value("Synthetic recommendation"));
        mockMvc.perform(get("/api/reports/{id}", reportId).session(admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.review.reviewerName").value("Synthetic Researcher"));
        org.junit.jupiter.api.Assertions.assertTrue(reviews.existsByReport_Id(reportId));
        org.junit.jupiter.api.Assertions.assertEquals("APPROVED",
                reports.findById(reportId).orElseThrow().getReviewStatus().name());
    }
}
