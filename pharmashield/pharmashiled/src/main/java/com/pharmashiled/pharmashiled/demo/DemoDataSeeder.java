package com.pharmashiled.pharmashiled.demo;

import com.pharmashiled.pharmashiled.dto.AdrReviewRequest;
import com.pharmashiled.pharmashiled.dto.VerificationDecisionRequest;
import com.pharmashiled.pharmashiled.entity.AdrReport;
import com.pharmashiled.pharmashiled.entity.AdrReportReview;
import com.pharmashiled.pharmashiled.entity.AppUser;
import com.pharmashiled.pharmashiled.entity.ExpertVerificationApplication;
import com.pharmashiled.pharmashiled.enums.AccountStatus;
import com.pharmashiled.pharmashiled.enums.AppRole;
import com.pharmashiled.pharmashiled.enums.ReviewStatus;
import com.pharmashiled.pharmashiled.repository.AdrReportRepository;
import com.pharmashiled.pharmashiled.repository.AdrReportReviewRepository;
import com.pharmashiled.pharmashiled.repository.AppUserRepository;
import com.pharmashiled.pharmashiled.repository.ExpertVerificationApplicationRepository;
import com.pharmashiled.pharmashiled.service.AdrReviewService;
import com.pharmashiled.pharmashiled.service.ExpertVerificationService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import javax.sql.DataSource;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/** Creates clearly marked demo records only when explicitly invoked from the dev profile. */
@Service
@Profile("dev")
public class DemoDataSeeder {

    public static final String MARKER = "[DEMO / SYNTHETIC]";
    public static final int PATIENT_COUNT = 50;
    public static final int RESEARCHER_COUNT = 5;
    public static final int REPORT_COUNT = 120;
    private static final String EMAIL_DOMAIN = "@pharmashield.invalid";
    private static final String SEED_NAMESPACE = "pharmashield-ey-demo-v1:";
    private static final int PENDING_COUNT = 60;
    private static final int APPROVED_COUNT = 30;

    private static final String[] MEDICINES = {
            "DEMO-CARDIONEX-01", "DEMO-NEUROVEX-02", "DEMO-IMMUNORA-03", "DEMO-GLYCORIN-04",
            "DEMO-ARTHRIXA-05", "DEMO-RESPIVAN-06", "DEMO-DERMALUX-07", "DEMO-GASTROVEX-08"
    };
    private static final String[][] SYMPTOMS = {
            {"nausea", "mild headache"}, {"itchy rash", "skin redness"},
            {"dizziness", "fatigue"}, {"stomach discomfort", "reduced appetite"},
            {"dry cough", "throat irritation"}, {"sleepiness", "light-headedness"},
            {"temporary flushing", "warm sensation"}, {"loose stool", "abdominal cramping"}
    };
    private static final String[] GENDERS = {
            "Woman (synthetic profile)", "Man (synthetic profile)", "Non-binary (synthetic profile)"
    };
    private static final String[] DOSAGES = {
            "DEMO regimen: 1 fictional 5 mg tablet once daily",
            "DEMO regimen: fictional 10 mg capsule with food",
            "DEMO regimen: fictional 2.5 mg tablet twice daily",
            "DEMO regimen: fictional 15 mg tablet every evening"
    };

    private final AppUserRepository users;
    private final AdrReportRepository reports;
    private final AdrReportReviewRepository reportReviews;
    private final ExpertVerificationApplicationRepository applications;
    private final ExpertVerificationService verificationService;
    private final AdrReviewService reviewService;
    private final PasswordEncoder passwordEncoder;
    private final DataSource dataSource;
    private final org.springframework.core.env.Environment environment;
    private final String demoPassword;

    public DemoDataSeeder(
            AppUserRepository users,
            AdrReportRepository reports,
            AdrReportReviewRepository reportReviews,
            ExpertVerificationApplicationRepository applications,
            ExpertVerificationService verificationService,
            AdrReviewService reviewService,
            PasswordEncoder passwordEncoder,
            DataSource dataSource,
            org.springframework.core.env.Environment environment,
            @Value("${PHARMASHIELD_DEMO_PASSWORD:}") String demoPassword
    ) {
        this.users = users;
        this.reports = reports;
        this.reportReviews = reportReviews;
        this.applications = applications;
        this.verificationService = verificationService;
        this.reviewService = reviewService;
        this.passwordEncoder = passwordEncoder;
        this.dataSource = dataSource;
        this.environment = environment;
        this.demoPassword = demoPassword;
    }

    /** A dry run validates every planned identifier and reports counts without writing data or files. */
    @Transactional
    public SeedResult run(boolean dryRun) {
        requireLocalDemoDatabase();
        if (!dryRun) requireDemoPassword();

        List<UserSlot> patients = inspectUsers(false);
        List<UserSlot> researchers = inspectUsers(true);
        List<ReportSlot> reportSlots = inspectReports(patients, researchers);
        boolean needsResearchers = researchers.stream().anyMatch(slot -> slot.user() == null);
        Optional<AppUser> activeAdmin = needsResearchers
                ? users.findFirstByRoleAndAccountStatus(AppRole.ADMIN, AccountStatus.ACTIVE)
                : Optional.empty();
        if (!dryRun && needsResearchers && activeAdmin.isEmpty()) {
            throw new IllegalStateException(
                    "Demo seeding needs an existing active administrator to approve synthetic researchers.");
        }
        AppUser approvingAdmin = activeAdmin.orElse(null);

        SeedResult plan = new SeedResult(
                countNew(patients), PATIENT_COUNT - countNew(patients),
                countNew(researchers), RESEARCHER_COUNT - countNew(researchers),
                countNewReports(reportSlots), REPORT_COUNT - countNewReports(reportSlots),
                dryRun
        );
        if (dryRun) return plan;

        List<AppUser> patientUsers = persistPatients(patients);
        List<AppUser> researcherUsers = persistResearchers(researchers, approvingAdmin);
        persistReports(reportSlots, patientUsers, researcherUsers);
        return plan;
    }

    private List<UserSlot> inspectUsers(boolean researcher) {
        List<UserSlot> slots = new ArrayList<>();
        int count = researcher ? RESEARCHER_COUNT : PATIENT_COUNT;
        for (int number = 1; number <= count; number++) {
            String email = accountEmail(researcher, number);
            String username = accountUsername(researcher, number);
            String name = accountName(researcher, number);
            Optional<AppUser> byEmail = users.findByEmailIgnoreCase(email);
            Optional<AppUser> byUsername = users.findByUsernameIgnoreCase(username);
            if (byEmail.isEmpty() && byUsername.isEmpty()) {
                slots.add(new UserSlot(number, null));
                continue;
            }
            if (byEmail.isEmpty() || byUsername.isEmpty()
                    || !byEmail.get().getId().equals(byUsername.get().getId())) {
                throw new IllegalStateException("A demo identifier is already in use by another account; no records were changed.");
            }

            AppUser existing = byEmail.get();
            AppRole expectedRole = researcher ? AppRole.RESEARCHER : AppRole.USER;
            if (!existing.getFullName().equals(name)
                    || !existing.getEmail().equalsIgnoreCase(email)
                    || !existing.getUsername().equalsIgnoreCase(username)
                    || !existing.getFullName().startsWith("DEMO SYNTHETIC ")
                    || existing.getRole() != expectedRole
                    || existing.getAccountStatus() != AccountStatus.ACTIVE) {
                throw new IllegalStateException("An existing account conflicts with a demo identifier; no records were changed.");
            }
            if (researcher) validateApprovedApplication(existing);
            slots.add(new UserSlot(number, existing));
        }
        return slots;
    }

    private void validateApprovedApplication(AppUser researcher) {
        ExpertVerificationApplication application = applications.findByUser_Id(researcher.getId())
                .orElseThrow(() -> new IllegalStateException(
                        "An existing synthetic researcher lacks its verification record; no records were changed."));
        if (application.getRequestedRole() != AppRole.RESEARCHER
                || application.getStatus() != AccountStatus.ACTIVE
                || !application.getDesignation().startsWith(MARKER)) {
            throw new IllegalStateException("An existing synthetic researcher has conflicting verification data; no records were changed.");
        }
    }

    private List<ReportSlot> inspectReports(List<UserSlot> patients, List<UserSlot> researchers) {
        List<ReportSlot> slots = new ArrayList<>();
        for (int number = 1; number <= REPORT_COUNT; number++) {
            String id = reportId(number);
            ReviewStatus status = statusFor(number);
            Optional<AdrReport> existing = reports.findById(id);
            if (existing.isEmpty()) {
                slots.add(new ReportSlot(number, status, null));
                continue;
            }
            AdrReport report = existing.get();
            int ownerNumber = ((number - 1) % PATIENT_COUNT) + 1;
            String expectedOwnerEmail = accountEmail(false, ownerNumber);
            if (report.getDescription() == null || !report.getDescription().startsWith(MARKER)
                    || !report.getMedicineName().startsWith("DEMO-")
                    || report.getOwner() == null
                    || !report.getOwner().getEmail().equalsIgnoreCase(expectedOwnerEmail)
                    || report.getReviewStatus() != status) {
                throw new IllegalStateException("A report identifier conflicts with a demo report; no records were changed.");
            }
            Optional<AdrReportReview> savedReview = reportReviews.findByReport_Id(id);
            if (status == ReviewStatus.PENDING && savedReview.isPresent()) {
                throw new IllegalStateException("A demo report has unexpected review data; no records were changed.");
            }
            if (status != ReviewStatus.PENDING) {
                if (savedReview.isEmpty() || savedReview.get().getFinalDecision() != status
                        || !savedReview.get().getReviewer().getEmail().startsWith("demo.researcher.")) {
                    throw new IllegalStateException("A finalized demo report lacks its synthetic publication review; no records were changed.");
                }
            }
            slots.add(new ReportSlot(number, status, report));
        }
        return slots;
    }

    private List<AppUser> persistPatients(List<UserSlot> slots) {
        List<AppUser> result = new ArrayList<>();
        for (UserSlot slot : slots) {
            AppUser user = slot.user();
            if (user == null) {
                user = new AppUser(accountName(false, slot.number()), accountEmail(false, slot.number()),
                        accountUsername(false, slot.number()), passwordEncoder.encode(demoPassword), AppRole.USER);
                users.saveAndFlush(user);
            }
            result.add(user);
        }
        return result;
    }

    private List<AppUser> persistResearchers(List<UserSlot> slots, AppUser approvingAdmin) {
        List<AppUser> result = new ArrayList<>();
        for (UserSlot slot : slots) {
            AppUser user = slot.user();
            if (user == null) {
                String name = accountName(true, slot.number());
                verificationService.submit(name, accountEmail(true, slot.number()), accountUsername(true, slot.number()),
                        demoPassword, AppRole.RESEARCHER.name(), MARKER + " synthetic researcher",
                        MARKER + " presentation institution",
                        MARKER + " fictional qualifications; no real credential.", true,
                        List.of(syntheticCredential(slot.number())));
                user = users.findByEmailIgnoreCase(accountEmail(true, slot.number())).orElseThrow();
                ExpertVerificationApplication application = applications.findByUser_Id(user.getId()).orElseThrow();
                verificationService.decide(application.getId(),
                        new VerificationDecisionRequest("APPROVED", null), approvingAdmin.getId());
            }
            result.add(user);
        }
        return result;
    }

    private void persistReports(List<ReportSlot> slots, List<AppUser> patients, List<AppUser> researchers) {
        for (ReportSlot slot : slots) {
            if (slot.report() != null) continue;
            int zeroBased = slot.number() - 1;
            int medicineIndex = zeroBased % MEDICINES.length;
            String[] symptoms = SYMPTOMS[zeroBased % SYMPTOMS.length];
            String symptomText = String.join(", ", symptoms);
            LocalDate reactionDate = LocalDate.now().minusDays(3L + ((zeroBased * 19L) % 720L));
            String description = MARKER + " Fictional training case " + String.format(Locale.ROOT, "%03d", slot.number())
                    + ". No real patient, medicine, or clinical event is represented. "
                    + "The fictional participant reported " + symptomText + " after the fictional demo regimen.";
            AdrReport report = new AdrReport(
                    reportId(slot.number()),
                    18 + ((zeroBased * 7) % 65),
                    GENDERS[zeroBased % GENDERS.length],
                    MEDICINES[medicineIndex],
                    DOSAGES[zeroBased % DOSAGES.length],
                    reactionDate,
                    symptomText,
                    description,
                    ReviewStatus.PENDING,
                    null,
                    patients.get(zeroBased % PATIENT_COUNT)
            );
            reports.saveAndFlush(report);

            if (slot.status() != ReviewStatus.PENDING) {
                AppUser reviewer = researchers.get(zeroBased % RESEARCHER_COUNT);
                String number = String.format(Locale.ROOT, "%03d", slot.number());
                String note = MARKER + " training-only review for fictional case " + number + ".";
                reviewService.reviewReport(report.getId(), new AdrReviewRequest(
                        slot.status(),
                        note,
                        MARKER + " Fictional findings; no causality or clinical validation is implied.",
                        MARKER + " Symptoms are synthetic and were generated for presentation use.",
                        note,
                        MARKER + " No medical recommendation; this is presentation-only data."
                ), reviewer);
            }
        }
    }

    private void requireLocalDemoDatabase() {
        String jdbcUrl;
        try (var connection = dataSource.getConnection()) {
            jdbcUrl = connection.getMetaData().getURL();
        } catch (SQLException exception) {
            throw new IllegalStateException("Could not verify the configured demo database; no records were changed.");
        }
        boolean localMySql = jdbcUrl != null && jdbcUrl.matches(
                "^jdbc:mysql://(?:localhost|127\\.0\\.0\\.1|\\[::1\\])(?::\\d+)?/pharmashield_ai(?:\\?.*)?$");
        boolean isolatedTestDb = List.of(environment.getActiveProfiles()).contains("test")
                && jdbcUrl != null && jdbcUrl.startsWith("jdbc:h2:mem:pharmashield_test");
        if (!localMySql && !isolatedTestDb) {
            throw new IllegalStateException("Demo seeding is restricted to local pharmashield_ai MySQL or the isolated H2 test database.");
        }
    }

    private void requireDemoPassword() {
        int byteLength = demoPassword.getBytes(StandardCharsets.UTF_8).length;
        if (demoPassword.isBlank() || demoPassword.length() < 12 || byteLength > 72) {
            throw new IllegalStateException(
                    "Set PHARMASHIELD_DEMO_PASSWORD to a nonblank password of 12 to 72 UTF-8 bytes before seeding.");
        }
    }

    private static String accountEmail(boolean researcher, int number) {
        return researcher
                ? String.format(Locale.ROOT, "demo.researcher.%03d%s", number, EMAIL_DOMAIN)
                : String.format(Locale.ROOT, "demo.patient.%03d%s", number, EMAIL_DOMAIN);
    }

    private static String accountUsername(boolean researcher, int number) {
        return String.format(Locale.ROOT, researcher ? "demo_researcher_%03d" : "demo_patient_%03d", number);
    }

    private static String accountName(boolean researcher, int number) {
        return String.format(Locale.ROOT, "DEMO SYNTHETIC %s %03d", researcher ? "Researcher" : "Patient", number);
    }

    private static String reportId(int number) {
        return UUID.nameUUIDFromBytes((SEED_NAMESPACE + "report:" + number).getBytes(StandardCharsets.UTF_8)).toString();
    }

    private static MultipartFile syntheticCredential(int number) {
        String suffix = String.format(Locale.ROOT, "%03d", number);
        byte[] bytes = syntheticPdf(MARKER + " Fictional researcher profile " + suffix
                + ". Presentation use only; this is not proof of a real qualification.");
        return new SyntheticPdfMultipartFile("documents", "DEMO-SYNTHETIC-researcher-" + suffix + ".pdf", bytes);
    }

    private static byte[] syntheticPdf(String message) {
        String safeMessage = message.replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)");
        String stream = "BT /F1 14 Tf 72 720 Td (" + safeMessage + ") Tj ET";
        List<String> objects = List.of(
                "1 0 obj << /Type /Catalog /Pages 2 0 R >> endobj\n",
                "2 0 obj << /Type /Pages /Kids [3 0 R] /Count 1 >> endobj\n",
                "3 0 obj << /Type /Page /Parent 2 0 R /MediaBox [0 0 612 792] /Resources << /Font << /F1 4 0 R >> >> /Contents 5 0 R >> endobj\n",
                "4 0 obj << /Type /Font /Subtype /Type1 /BaseFont /Helvetica >> endobj\n",
                "5 0 obj << /Length " + stream.length() + " >> stream\n" + stream + "\nendstream endobj\n"
        );
        ByteArrayOutputStream pdf = new ByteArrayOutputStream();
        List<Integer> offsets = new ArrayList<>();
        writeAscii(pdf, "%PDF-1.4\n%DEMO\n");
        for (String object : objects) {
            offsets.add(pdf.size());
            writeAscii(pdf, object);
        }
        int xrefOffset = pdf.size();
        writeAscii(pdf, "xref\n0 " + (objects.size() + 1) + "\n0000000000 65535 f \n");
        for (int offset : offsets) writeAscii(pdf, String.format(Locale.ROOT, "%010d 00000 n \n", offset));
        writeAscii(pdf, "trailer << /Size " + (objects.size() + 1) + " /Root 1 0 R >>\nstartxref\n"
                + xrefOffset + "\n%%EOF\n");
        return pdf.toByteArray();
    }

    private static void writeAscii(ByteArrayOutputStream output, String text) {
        output.writeBytes(text.getBytes(StandardCharsets.US_ASCII));
    }

    private static ReviewStatus statusFor(int number) {
        if (number <= PENDING_COUNT) return ReviewStatus.PENDING;
        if (number <= PENDING_COUNT + APPROVED_COUNT) return ReviewStatus.APPROVED;
        return ReviewStatus.REJECTED;
    }

    private static int countNew(List<UserSlot> slots) {
        return (int) slots.stream().filter(slot -> slot.user() == null).count();
    }

    private static int countNewReports(List<ReportSlot> slots) {
        return (int) slots.stream().filter(slot -> slot.report() == null).count();
    }

    private record UserSlot(int number, AppUser user) { }
    private record ReportSlot(int number, ReviewStatus status, AdrReport report) { }

    private static final class SyntheticPdfMultipartFile implements MultipartFile {
        private final String name;
        private final String originalFilename;
        private final byte[] bytes;

        private SyntheticPdfMultipartFile(String name, String originalFilename, byte[] bytes) {
            this.name = name;
            this.originalFilename = originalFilename;
            this.bytes = bytes;
        }

        @Override public String getName() { return name; }
        @Override public String getOriginalFilename() { return originalFilename; }
        @Override public String getContentType() { return "application/pdf"; }
        @Override public boolean isEmpty() { return bytes.length == 0; }
        @Override public long getSize() { return bytes.length; }
        @Override public byte[] getBytes() { return bytes.clone(); }
        @Override public InputStream getInputStream() { return new ByteArrayInputStream(bytes); }
        @Override public void transferTo(File destination) throws IOException {
            java.nio.file.Files.write(destination.toPath(), bytes);
        }
    }

    public record SeedResult(int patientsToCreate, int patientsToSkip,
                             int researchersToCreate, int researchersToSkip,
                             int reportsToCreate, int reportsToSkip, boolean dryRun) { }
}
