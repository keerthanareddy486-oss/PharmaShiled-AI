package com.pharmashiled.pharmashiled.demo;

import com.pharmashiled.pharmashiled.entity.AdrReport;
import com.pharmashiled.pharmashiled.entity.AppUser;
import com.pharmashiled.pharmashiled.enums.AppRole;
import com.pharmashiled.pharmashiled.enums.ReviewStatus;
import com.pharmashiled.pharmashiled.repository.AdrReportRepository;
import com.pharmashiled.pharmashiled.repository.AdrReportReviewRepository;
import com.pharmashiled.pharmashiled.repository.AppUserRepository;
import com.pharmashiled.pharmashiled.repository.ExpertVerificationApplicationRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDate;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "pharmashield.demo-data.enabled=false",
        "PHARMASHIELD_DEMO_PASSWORD=TestOnlyDemoPassword!234"
})
@ActiveProfiles({"dev", "test"})
@AutoConfigureMockMvc
class DemoDataSeederIntegrationTests {

    private static final String TEST_PASSWORD = "TestOnlyDemoPassword!234";

    @Autowired private DemoDataSeeder seeder;
    @Autowired private AppUserRepository users;
    @Autowired private AdrReportRepository reports;
    @Autowired private AdrReportReviewRepository reviews;
    @Autowired private ExpertVerificationApplicationRepository applications;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private MockMvc mockMvc;

    @Test
    void dryRunIsInsertOnlyAndPatientResearcherAdminAndPublicAccessRemainScoped() throws Exception {
        AppUser admin = saveUser("Fixture Admin", "fixture-admin@example.test", "fixture_admin", AppRole.ADMIN);
        AppUser realPatient = saveUser("Existing Patient", "existing-patient@example.test", "existing_patient", AppRole.USER);
        AdrReport realReport = reports.saveAndFlush(new AdrReport(
                "fixture-real-report", 41, "Synthetic test fixture", "Existing medicine",
                "1 tablet daily", LocalDate.now().minusDays(4), "Existing report symptom",
                "Existing report description", ReviewStatus.PENDING, null, realPatient));

        AppUser identifierCollision = saveUser("Unrelated Existing Account",
                "demo.patient.001@pharmashield.invalid", "demo_patient_001", AppRole.USER);
        assertThrows(IllegalStateException.class, () -> seeder.run(false));
        assertEquals(3, users.count(), "collision preflight must stop before inserting any demo record");
        assertEquals(1, reports.count());
        assertEquals("Existing report description", reports.findById(realReport.getId()).orElseThrow().getDescription());
        assertEquals("Unrelated Existing Account", users.findById(identifierCollision.getId()).orElseThrow().getFullName());

        // This fixture exists only in the isolated H2 test database; remove it so the successful path can be tested.
        users.delete(identifierCollision);
        DemoDataSeeder.SeedResult preview = seeder.run(true);
        assertTrue(preview.dryRun());
        assertEquals(50, preview.patientsToCreate());
        assertEquals(5, preview.researchersToCreate());
        assertEquals(120, preview.reportsToCreate());
        assertEquals(2, users.count(), "dry run must not write accounts");
        assertEquals(1, reports.count(), "dry run must not write reports");

        DemoDataSeeder.SeedResult seeded = seeder.run(false);
        assertFalse(seeded.dryRun());
        assertEquals(50, seeded.patientsToCreate());
        assertEquals(5, seeded.researchersToCreate());
        assertEquals(120, seeded.reportsToCreate());
        assertEquals("Existing Patient", users.findById(realPatient.getId()).orElseThrow().getFullName());
        assertEquals("Existing report description", reports.findById(realReport.getId()).orElseThrow().getDescription());

        var demoPatients = users.findAll().stream()
                .filter(user -> user.getUsername().startsWith("demo_patient_")).toList();
        var demoResearchers = users.findAll().stream()
                .filter(user -> user.getUsername().startsWith("demo_researcher_")).toList();
        var demoReports = reports.findAll().stream()
                .filter(report -> report.getDescription() != null
                        && report.getDescription().startsWith(DemoDataSeeder.MARKER)).toList();
        assertEquals(50, demoPatients.size());
        assertEquals(5, demoResearchers.size());
        assertEquals(120, demoReports.size());
        assertTrue(demoPatients.stream().allMatch(user -> user.getRole() == AppRole.USER
                && passwordEncoder.matches(TEST_PASSWORD, user.getPasswordHash())));
        assertTrue(demoResearchers.stream().allMatch(user -> user.getRole() == AppRole.RESEARCHER
                && passwordEncoder.matches(TEST_PASSWORD, user.getPasswordHash())));
        assertEquals(5, applications.count());
        assertEquals(60, reviews.count(), "approved and rejected demos use the existing publication review workflow");
        assertEquals(60, demoReports.stream().filter(report -> report.getReviewStatus() == ReviewStatus.PENDING).count());
        assertEquals(30, demoReports.stream().filter(report -> report.getReviewStatus() == ReviewStatus.APPROVED).count());
        assertEquals(30, demoReports.stream().filter(report -> report.getReviewStatus() == ReviewStatus.REJECTED).count());
        assertTrue(demoReports.stream().allMatch(report -> report.getOwner() != null
                && report.getMedicineName().startsWith("DEMO-")));
        for (AdrReport report : demoReports) {
            AppUser owner = users.findById(report.getOwner().getId()).orElseThrow();
            assertTrue(owner.getEmail().endsWith("@pharmashield.invalid"));
        }

        DemoDataSeeder.SeedResult repeated = seeder.run(false);
        assertEquals(0, repeated.patientsToCreate());
        assertEquals(50, repeated.patientsToSkip());
        assertEquals(0, repeated.researchersToCreate());
        assertEquals(5, repeated.researchersToSkip());
        assertEquals(0, repeated.reportsToCreate());
        assertEquals(120, repeated.reportsToSkip());
        assertEquals(57, users.count());
        assertEquals(121, reports.count());
        assertEquals(60, reviews.count());

        MockHttpSession patientSession = login("demo_patient_001");
        mockMvc.perform(get("/api/auth/me").session(patientSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("USER"));
        mockMvc.perform(get("/api/reports").session(patientSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", org.hamcrest.Matchers.hasSize(3)))
                .andExpect(content().string(not(containsString("DEMO SYNTHETIC Patient 001"))))
                .andExpect(jsonPath("$[0].owner").doesNotExist());

        MockHttpSession researcherSession = login("demo_researcher_001");
        mockMvc.perform(get("/api/auth/me").session(researcherSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("RESEARCHER"));
        mockMvc.perform(get("/api/reports").session(researcherSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", org.hamcrest.Matchers.hasSize(121)));

        MockHttpSession adminSession = login("fixture_admin");
        mockMvc.perform(get("/api/admin/users").session(adminSession))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("DEMO SYNTHETIC Patient 001")))
                .andExpect(content().string(containsString("DEMO SYNTHETIC Researcher 001")));
        mockMvc.perform(get("/api/dashboard/summary").session(adminSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalReports").value(121))
                .andExpect(jsonPath("$.pendingReview").value(61))
                .andExpect(jsonPath("$.approvedReview").value(30))
                .andExpect(jsonPath("$.rejectedReview").value(30));

        mockMvc.perform(get("/api/reports"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/users"))
                .andExpect(status().isUnauthorized());
    }

    private AppUser saveUser(String fullName, String email, String username, AppRole role) {
        return users.saveAndFlush(new AppUser(fullName, email, username,
                passwordEncoder.encode(TEST_PASSWORD), role));
    }

    private MockHttpSession login(String username) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"identity":"%s","password":"%s"}
                                """.formatted(username, TEST_PASSWORD)))
                .andExpect(status().isOk())
                .andReturn();
        return (MockHttpSession) result.getRequest().getSession(false);
    }
}
