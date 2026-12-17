package com.pharmashiled.pharmashiled.controller;

import com.pharmashiled.pharmashiled.entity.AppUser;
import com.pharmashiled.pharmashiled.enums.AppRole;
import com.pharmashiled.pharmashiled.repository.AppUserRepository;
import com.pharmashiled.pharmashiled.repository.AdrReportRepository;
import com.pharmashiled.pharmashiled.repository.AdrReportReviewRepository;
import org.junit.jupiter.api.BeforeEach;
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

import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_CLASS)
class AuthControllerTests {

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

    @BeforeEach
    void clearSyntheticReports() {
        reviewRepository.deleteAll();
        reportRepository.deleteAll();
    }

    @Test
    void registrationAlwaysCreatesUserAndStoresOnlyBcryptHash() throws Exception {
        String email = "registration-" + UUID.randomUUID() + "@example.test";
        String username = "user-" + UUID.randomUUID().toString().substring(0, 8);

        MvcResult result = mockMvc.perform(post("/api/auth/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName":"Synthetic User",
                                  "email":"%s",
                                  "username":"%s",
                                  "password":"%s",
                                  "role":"ADMIN"
                                }
                                """.formatted(email, username, AuthTestSupport.PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("USER"))
                .andReturn();

        String userId = com.jayway.jsonpath.JsonPath.read(result.getResponse().getContentAsString(), "$.userId");
        AppUser storedUser = userRepository.findById(userId).orElseThrow();
        org.junit.jupiter.api.Assertions.assertNotEquals(AuthTestSupport.PASSWORD, storedUser.getPasswordHash());
        org.junit.jupiter.api.Assertions.assertTrue(storedUser.getPasswordHash().startsWith("$2"));
        org.junit.jupiter.api.Assertions.assertTrue(passwordEncoder.matches(
                AuthTestSupport.PASSWORD,
                storedUser.getPasswordHash()
        ));
    }

    @Test
    void pendingAndRejectedApplicantsCannotAccessResearchReviewApis() throws Exception {
        for (String state : java.util.List.of("PENDING", "REJECTED")) {
            String identity = "blocked-" + state.toLowerCase() + "-" + UUID.randomUUID().toString().substring(0, 8);
            AppUser applicant = new AppUser("Synthetic Applicant", identity + "@example.test", identity,
                    passwordEncoder.encode(AuthTestSupport.PASSWORD), AppRole.USER);
            if (state.equals("PENDING")) applicant.submitForVerification();
            else applicant.rejectVerification();
            userRepository.saveAndFlush(applicant);
            MockHttpSession session = AuthTestSupport.login(mockMvc, identity, AuthTestSupport.PASSWORD);

            mockMvc.perform(get("/api/reports").session(session)).andExpect(status().isForbidden());
            mockMvc.perform(post("/api/reports/{id}/review", "synthetic-report")
                            .session(session).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"status\":\"APPROVED\"}"))
                    .andExpect(status().isForbidden());
        }
    }

    @Test
    void rejectsDuplicateEmailOrUsernameWithoutReturningSensitiveData() throws Exception {
        String email = "duplicate-" + UUID.randomUUID() + "@example.test";
        String username = "duplicate-" + UUID.randomUUID().toString().substring(0, 8);
        String body = registrationBody("Synthetic User", email, username, AuthTestSupport.PASSWORD);
        mockMvc.perform(post("/api/auth/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/auth/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registrationBody("Another User", email.toUpperCase(), username + "2", AuthTestSupport.PASSWORD)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(containsString("already exists")));

        mockMvc.perform(post("/api/auth/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registrationBody("Another User", "other-" + UUID.randomUUID() + "@example.test", username, AuthTestSupport.PASSWORD)))
                .andExpect(status().isConflict());
    }

    @Test
    void loginAcceptsUsernameOrEmailAndRejectsInvalidCredentials() throws Exception {
        String identity = "login-" + UUID.randomUUID().toString().substring(0, 8);
        String email = identity + "@example.test";
        userRepository.saveAndFlush(new AppUser(
                "Synthetic Login User",
                email,
                identity,
                passwordEncoder.encode(AuthTestSupport.PASSWORD),
                AppRole.USER
        ));

        mockMvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody(identity, AuthTestSupport.PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("USER"))
                .andExpect(jsonPath("$.redirectPath").value("/index.html"));

        mockMvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody(email, AuthTestSupport.PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email));

        mockMvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody(identity, "incorrect-password")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid email/username or password."));
    }

    @Test
    void protectedApisRequireLoginAndMutationsRequireCsrf() throws Exception {
        mockMvc.perform(get("/api/reports"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registrationBody("Synthetic User", "csrf-" + UUID.randomUUID() + "@example.test", "csrf-user", AuthTestSupport.PASSWORD)))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/health"))
                .andExpect(status().isOk());
    }

    @Test
    void logoutInvalidatesSessionAndClearsCookiesForPatientResearcherAndAdmin() throws Exception {
        for (AppRole role : java.util.List.of(AppRole.USER, AppRole.RESEARCHER, AppRole.ADMIN)) {
            MockHttpSession session = AuthTestSupport.createAndLogin(
                    mockMvc,
                    userRepository,
                    passwordEncoder,
                    role
            );

            mockMvc.perform(post("/api/auth/logout").session(session))
                    .andExpect(status().isForbidden());
            org.junit.jupiter.api.Assertions.assertFalse(session.isInvalid(),
                    role + " session should remain active when logout omits CSRF");

            MvcResult result = mockMvc.perform(post("/api/auth/logout")
                            .session(session)
                            .with(csrf()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.message").value("Signed out."))
                    .andReturn();

            org.junit.jupiter.api.Assertions.assertTrue(session.isInvalid(), role + " session should be invalidated");
            java.util.List<String> setCookies = result.getResponse().getHeaders("Set-Cookie");
            org.junit.jupiter.api.Assertions.assertTrue(setCookies.stream().anyMatch(cookie ->
                            cookie.startsWith("JSESSIONID=;")
                                    && cookie.contains("Max-Age=0")
                                    && cookie.contains("HttpOnly")
                                    && cookie.contains("SameSite=Lax")),
                    role + " logout should expire the configured session cookie");
            org.junit.jupiter.api.Assertions.assertTrue(setCookies.stream().anyMatch(cookie ->
                            cookie.startsWith("XSRF-TOKEN=;") && cookie.contains("Max-Age=0")),
                    role + " logout should clear the CSRF cookie");

            mockMvc.perform(get("/api/auth/me"))
                    .andExpect(status().isUnauthorized());
        }
    }

    @Test
    void usersOnlyAccessTheirOwnReportsAndReviewersCanReviewAnyReport() throws Exception {
        MockHttpSession ownerSession = AuthTestSupport.createAndLogin(
                mockMvc, userRepository, passwordEncoder, AppRole.USER
        );
        String reportId = createReport(ownerSession, "synthetic owner report");

        MockHttpSession otherUserSession = AuthTestSupport.createAndLogin(
                mockMvc, userRepository, passwordEncoder, AppRole.USER
        );
        mockMvc.perform(get("/api/reports").session(otherUserSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());
        mockMvc.perform(get("/api/dashboard/summary").session(otherUserSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalReports").value(0));
        mockMvc.perform(get("/api/dashboard/summary").session(ownerSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalReports").value(1));
        mockMvc.perform(get("/api/reports/{id}", reportId).session(otherUserSession))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/api/reports/{id}/review", reportId)
                        .session(ownerSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"APPROVED\",\"reviewerNotes\":\"Synthetic review\",\"clinicalFindings\":\"Synthetic findings\",\"symptomAssessment\":\"Synthetic assessment\",\"reviewComments\":\"Synthetic comments\",\"recommendations\":\"Synthetic recommendations\"}"))
                .andExpect(status().isForbidden());

        MockHttpSession reviewerSession = AuthTestSupport.createAndLogin(
                mockMvc, userRepository, passwordEncoder, AppRole.MEDICAL_REVIEWER
        );
        mockMvc.perform(get("/api/auth/me").session(reviewerSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.redirectPath").value("/frontend/cases.html"));
        mockMvc.perform(get("/api/reports/{id}", reportId).session(reviewerSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(reportId));
        mockMvc.perform(get("/api/dashboard/summary").session(reviewerSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalReports").value(1));
        mockMvc.perform(post("/api/reports/{id}/review", reportId)
                        .session(reviewerSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"APPROVED\",\"reviewerNotes\":\"Synthetic review\",\"clinicalFindings\":\"Synthetic findings\",\"symptomAssessment\":\"Synthetic assessment\",\"reviewComments\":\"Synthetic comments\",\"recommendations\":\"Synthetic recommendations\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));
    }

    @Test
    void onlyAdminsCanChangeRolesAndLastAdministratorCannotBeDemoted() throws Exception {
        String identity = "role-user-" + UUID.randomUUID().toString().substring(0, 8);
        AppUser targetUser = userRepository.saveAndFlush(new AppUser(
                "Synthetic Role User",
                identity + "@example.test",
                identity,
                passwordEncoder.encode(AuthTestSupport.PASSWORD),
                AppRole.USER
        ));
        MockHttpSession userSession = AuthTestSupport.login(mockMvc, identity, AuthTestSupport.PASSWORD);
        String reportId = createReport(userSession, "synthetic role-change report");

        mockMvc.perform(put("/api/admin/users/{userId}/role", targetUser.getId())
                        .session(userSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"MEDICAL_REVIEWER\"}"))
                .andExpect(status().isForbidden());

        String adminIdentity = "admin-" + UUID.randomUUID().toString().substring(0, 8);
        AppUser admin = userRepository.saveAndFlush(new AppUser(
                "Synthetic Admin",
                "admin-" + UUID.randomUUID() + "@example.test",
                adminIdentity,
                passwordEncoder.encode(AuthTestSupport.PASSWORD),
                AppRole.ADMIN
        ));
        MockHttpSession adminSession = AuthTestSupport.login(
                mockMvc, adminIdentity, AuthTestSupport.PASSWORD
        );
        mockMvc.perform(get("/api/auth/me").session(adminSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.redirectPath").value("/dashboard.html"));
        mockMvc.perform(get("/api/admin/users").session(userSession))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/users").session(adminSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$[0].userId").exists())
                .andExpect(jsonPath("$[0].password").doesNotExist());
        mockMvc.perform(put("/api/admin/users/{userId}/role", targetUser.getId())
                        .session(adminSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"MEDICAL_REVIEWER\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("MEDICAL_REVIEWER"));

        mockMvc.perform(post("/api/reports/{id}/review", reportId)
                        .session(userSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"APPROVED\",\"reviewerNotes\":\"Synthetic review\",\"clinicalFindings\":\"Synthetic findings\",\"symptomAssessment\":\"Synthetic assessment\",\"reviewComments\":\"Synthetic comments\",\"recommendations\":\"Synthetic recommendations\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(put("/api/admin/users/{userId}/role", admin.getId())
                        .session(adminSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"USER\"}"))
                .andExpect(status().isConflict());

        mockMvc.perform(put("/api/admin/users/{userId}/role", targetUser.getId())
                        .session(adminSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"USER\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/reports/{id}/review", reportId)
                        .session(userSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"APPROVED\",\"reviewerNotes\":\"Synthetic review\",\"clinicalFindings\":\"Synthetic findings\",\"symptomAssessment\":\"Synthetic assessment\",\"reviewComments\":\"Synthetic comments\",\"recommendations\":\"Synthetic recommendations\"}"))
                .andExpect(status().isForbidden());
    }

    private String createReport(MockHttpSession session, String symptoms) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/reports")
                        .session(session)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "patientAge":32,
                                  "gender":"Not specified",
                                  "medicineName":"Synthetic medicine",
                                  "dosage":"Demo dose",
                                  "reactionDate":"2026-12-01",
                                  "reportedSymptoms":"%s",
                                  "description":"Synthetic authentication test report"
                                }
                                """.formatted(symptoms)))
                .andExpect(status().isCreated())
                .andReturn();
        String location = result.getResponse().getHeader("Location");
        return location.substring(location.lastIndexOf('/') + 1);
    }

    private static String registrationBody(String fullName, String email, String username, String password) {
        return """
                {"fullName":"%s","email":"%s","username":"%s","password":"%s"}
                """.formatted(fullName, email, username, password);
    }

    private static String loginBody(String identity, String password) {
        return """
                {"identity":"%s","password":"%s"}
                """.formatted(identity, password);
    }
}
