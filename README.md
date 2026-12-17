# PharmaShield AI — integrated demonstration

PharmaShield AI is an academic prototype for synthetic adverse drug reaction (ADR) reporting and safety-review workflows. The frontend, Spring Boot backend, MySQL database, and FastAPI classifier are integrated. It is not a clinical system: priorities and model outputs are experimental, do not establish causality or diagnosis, and require qualified human review. Use synthetic data only.

## Project layout

- `index.html`, `dashboard.html`, `script.js`, `dashboard.js` — overview and database-backed dashboard.
- `frontend/` — analysis, voice reporting, drug insights, case review, and the evidence-linked assistant, plus the shared API client at `frontend/js/api.js`.
- `pharmashield/pharmashiled/` — Java 21 / Spring Boot 4.2 / Maven API and MySQL persistence.
- `pharmashield/pharmashiled/pharmashield-ml/` — Python 3.11 / FastAPI experimental text classifier trained only on synthetic examples.

## APIs

- `GET /api/health` — backend status.
- `GET /api/auth/csrf` — obtain a CSRF token for a browser session.
- `POST /api/auth/register` — create a USER account; submitted roles are never accepted.
- `POST /api/auth/login`, `GET /api/auth/me`, and `POST /api/auth/logout` — session authentication.
- `POST /api/reports`, `GET /api/reports`, and `GET /api/reports/{id}` — create/retrieve reports. USER accounts are restricted to their own reports.
- `POST /api/reports/{id}/review` — reviewers/admins update review status (`PENDING`, `APPROVED`, or `REJECTED`) and reviewer notes.
- `POST /api/analysis/analyze` — Java safety triage plus optional FastAPI model fields (authenticated).
- `POST /api/assistant/chat` — authenticated assistant request with optional public label retrieval and user-scoped analysis/dashboard context. Chat is not persisted; the endpoint never creates or edits reports.
- `GET /api/dashboard/summary` — dynamic summary scoped to USER reports or all reports for reviewers/admins.
- `PUT /api/admin/users/{userId}/role` — ADMIN-only role assignment for `USER`, `MEDICAL_REVIEWER`, or `ADMIN`.
- `GET /api/admin/users` — ADMIN-only user listing with account identity and role fields; credentials are never returned.
- FastAPI: `GET /health` and `POST /predict` on port 8000.

The assistant retrieves U.S. drug-label excerpts from openFDA only when the user enables the request consent control. It links Indian users to IPC/PvPI and CDSCO reporting references; DailyMed is not queried at runtime. The language-model adapter accepts an OpenAI-compatible `/chat/completions` endpoint and reads `PHARMASHIELD_ASSISTANT_BASE_URL`, `PHARMASHIELD_ASSISTANT_API_KEY`, and `PHARMASHIELD_ASSISTANT_MODEL` from the Spring Boot environment. The provider URL must use HTTPS, except for local loopback development. Optional timeout settings are `PHARMASHIELD_ASSISTANT_CONNECT_TIMEOUT_MS` (default 3000) and `PHARMASHIELD_ASSISTANT_READ_TIMEOUT_MS` (default 12000). If the provider settings are absent or invalid, the assistant returns source links and a configuration notice without generating an answer. A best-effort identifier check blocks common email, phone, and name patterns before external processing; it is not a de-identification guarantee. Use synthetic data only and do not send real patient information to an external provider.

## Role portals

The existing role values map to the portal labels Patient (`USER`), Medical Expert (`MEDICAL_REVIEWER`), and Administrator (`ADMIN`). Login redirects from the authenticated backend response to the patient overview (`index.html`), expert report review (`frontend/cases.html`), or administrator analytics and user management (`dashboard.html`). Frontend page checks improve navigation only; Spring Security and report ownership rules enforce access on every API request. Patients can view their own report details and status; only medical reviewers and administrators can update review workflow status. Review status is not a clinical verification. Expert screens can request a fresh, unsaved experimental Java/ML analysis for context.

There are no preloaded demonstration accounts or default passwords. Register two fictional Patient accounts through the existing registration page. Use an existing administrator account to promote a separately registered fictional account to `MEDICAL_REVIEWER`; use the existing administrator bootstrap procedure only for a clean database that has no administrator. Do not represent a demonstration account as a qualified clinician. No accounts are created automatically by this application.

Java's severe-warning rules operate independently of ML. A severe warning remains HIGH priority even if the ML service is unavailable or returns an invalid response. Dashboard and report-list calculations skip ML inference.

Spring Security uses BCrypt password hashes, 30-minute idle HTTP sessions, CSRF protection for state-changing requests, and credentialed CORS restricted to the local Live Server origins. Login, registration, and the shared API client manage CSRF and session cookies without saving passwords or session tokens in browser storage. There is no persistent “remember me” option.

Public registration always creates a `USER`. Reviewers and admins must be assigned by an existing admin. To create the first admin, set `AUTH_BOOTSTRAP_ADMIN_ENABLED=true`, `AUTH_BOOTSTRAP_ADMIN_FULL_NAME`, `AUTH_BOOTSTRAP_ADMIN_EMAIL`, `AUTH_BOOTSTRAP_ADMIN_USERNAME`, and `AUTH_BOOTSTRAP_ADMIN_PASSWORD` in the same terminal before starting Spring Boot. The bootstrap runs only when the database has no administrator; the password is encoded with BCrypt. Keep these values in your local environment, never in source control. For local setup, prompt for the password rather than typing it into a command:

```powershell
$env:AUTH_BOOTSTRAP_ADMIN_ENABLED = "true"
$env:AUTH_BOOTSTRAP_ADMIN_FULL_NAME = Read-Host "Initial admin full name"
$env:AUTH_BOOTSTRAP_ADMIN_EMAIL = Read-Host "Initial admin email"
$env:AUTH_BOOTSTRAP_ADMIN_USERNAME = Read-Host "Initial admin username"
$secret = Read-Host "Initial admin password" -AsSecureString
$pointer = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secret)
try {
  $env:AUTH_BOOTSTRAP_ADMIN_PASSWORD = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($pointer)
} finally {
  [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($pointer)
}
```

After confirming the administrator exists, disable bootstrap for later starts. Set `SESSION_COOKIE_SECURE=true` when serving the application over HTTPS; the local HTTP demonstration defaults to `false`.

## Start the services (Windows PowerShell)

1. Make sure MySQL 8 is running and `pharmashield_ai` exists. Set `DB_USERNAME` and `DB_PASSWORD` in your local environment; do not put credentials in source files or commit them.
2. Start FastAPI in one terminal:

   ```powershell
   Set-Location .\pharmashield\pharmashiled\pharmashield-ml
   .\venv\Scripts\python.exe -m uvicorn app.main:app --reload --port 8000
   ```

   If the existing virtual environment is absent, create it using Python 3.11 and install `requirements.txt`. If the trained model file is absent, run `python train.py` once before starting the service.

3. Start Spring Boot in another terminal after setting the MySQL environment variables:

   ```powershell
   Set-Location .\pharmashield\pharmashiled
   .\mvnw.cmd spring-boot:run "-Dspring-boot.run.arguments=--spring.jpa.hibernate.ddl-auto=none,--spring.jpa.show-sql=false,--spring.sql.init.mode=never"
   ```

   Hibernate schema updates and SQL initialization are disabled by default (`ddl-auto=none`, `spring.sql.init.mode=never`) and SQL statement logging is off. This application start does not create or migrate database objects; provision the expected schema separately before starting it.

4. Serve the workspace root with VS Code Live Server on port 5500 or 5501, then open `login.html` to sign in or register. The frontend API uses the same host as the page on port 8080. Direct `file://` access does not work for session cookies, API calls, or browser voice features.

## Demonstration

1. Register a USER account or sign in with an administrator-provisioned account. USERS land on `index.html`, reviewers on `frontend/cases.html`, and admins on `dashboard.html`.
2. Enter synthetic medicine, reaction, age, gender, dosage, and reaction date details in an intake form and save.
3. View the persisted report on the overview, dashboard, insights, or cases page. A USER sees only their own reports.
4. On the analysis page, submit synthetic details to view Java priority and experimental ML categories separately.
5. As a reviewer/admin, in the cases page, add reviewer notes and save a review status.
6. Reload the dashboard and verify that the report, review state, and summary counts persist.
7. Open `frontend/assistant.html` to ask a synthetic question, explain a fresh analysis, request scoped dashboard insight, or draft report wording for manual review.

Voice recognition is browser-dependent. The optional audio recording is local to the browser and is not uploaded; only the confirmed text report is sent to the backend.

## Tests

Run Java tests from the Spring Boot module:

```powershell
Set-Location .\pharmashield\pharmashiled
.\mvnw.cmd test
```

Run FastAPI tests from its service folder:

```powershell
Set-Location .\pharmashield\pharmashiled\pharmashield-ml
.\venv\Scripts\python.exe -m pytest -q
```

Chart.js and the optional font are loaded from external CDNs and require an internet connection.
