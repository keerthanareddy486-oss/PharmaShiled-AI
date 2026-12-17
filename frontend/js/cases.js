"use strict";

document.addEventListener("DOMContentLoaded", () => {
  const $ = (id) => document.getElementById(id);
  const tableBody = $("cases-table-body");
  const modal = $("case-modal-backdrop");
  const toastRegion = $("cases-toast");
  const search = $("case-search");
  const statusFilter = $("case-status-filter");
  let reports = [];
  let activeId = null;
  let canReview = false;

  function toast(message) {
    const item = document.createElement("div"); item.className = "cases-toast"; item.textContent = message;
    toastRegion.append(item); window.setTimeout(() => item.remove(), 3500);
  }
  function statusBadge(status) {
    const badge = document.createElement("span"); badge.className = `case-status status-${String(status).toLowerCase()}`; badge.textContent = status; return badge;
  }
  function filtered() {
    const query = search.value.trim().toLowerCase();
    return reports.filter((report) => {
      const matchesQuery = !query || report.id.toLowerCase().includes(query) || report.medicine.toLowerCase().includes(query);
      const selected = statusFilter.value;
      const matchesStatus = !selected || (selected === "REVIEWED" ? Boolean(report.review) : report.status === selected);
      const matchesPriority = !$("case-priority-filter").value || report.priority === $("case-priority-filter").value;
      const matchesDate = !$("case-date-filter").value || report.date === $("case-date-filter").value;
      return matchesQuery && matchesStatus && matchesPriority && matchesDate;
    });
  }
  function renderReviewed() {
    const body = $("reviewed-reports-body"); body.replaceChildren();
    const reviewed = reports.filter((report) => report.review);
    $("reviewed-reports-empty").hidden = reviewed.length > 0;
    reviewed.forEach((report) => {
      const row = body.insertRow();
      row.insertCell().textContent = report.id; row.insertCell().textContent = report.medicine;
      row.insertCell().append(statusBadge(report.review.finalDecision));
      row.insertCell().textContent = report.review.reviewerName || "Verified reviewer";
      row.insertCell().textContent = report.review.reviewedAt ? new Date(report.review.reviewedAt).toLocaleString() : "—";
      const button = document.createElement("button"); button.type = "button"; button.className = "view-case-button"; button.textContent = "View review";
      button.addEventListener("click", () => openDetails(report.id)); row.insertCell().append(button);
    });
  }
  function render() {
    const rows = filtered(); tableBody.replaceChildren();
    $("cases-empty-state").hidden = rows.length > 0;
    $("case-queue-count").textContent = `${rows.length} matching reports`;
    $("cases-table-footer-count").textContent = `Showing ${rows.length} stored reports`;
    const count = $("case-result-count"); count.replaceChildren(document.createTextNode("Showing "));
    const bold = document.createElement("strong"); bold.textContent = String(rows.length); count.append(bold, document.createTextNode(` of ${reports.length} stored reports`));
    $("total-cases").textContent = String(reports.length);
    $("pending-cases").textContent = String(reports.filter((r) => r.status === "PENDING").length);
    $("approved-cases").textContent = String(reports.filter((r) => r.status === "APPROVED").length);
    $("rejected-cases").textContent = String(reports.filter((r) => r.status === "REJECTED").length);
    rows.forEach((report) => {
      const row = tableBody.insertRow();
      row.insertCell().textContent = report.id;
      row.insertCell().textContent = report.age === "Not provided" ? report.age : `${report.age} years`;
      row.insertCell().textContent = report.medicine;
      row.insertCell().textContent = report.reaction;
      row.insertCell().textContent = new Date(`${report.date}T12:00:00`).toLocaleDateString();
      row.insertCell().textContent = report.priority;
      row.insertCell().textContent = report.mlPrediction || "Unavailable";
      row.insertCell().append(statusBadge(report.status));
      const button = document.createElement("button"); button.type = "button"; button.className = "view-case-button"; button.textContent = report.review ? "View Review" : "Review Report";
      button.addEventListener("click", () => openDetails(report.id)); row.insertCell().append(button);
    });
    renderReviewed();
  }
  function openDetails(id) {
    const report = reports.find((item) => item.id === id); if (!report) return;
    activeId = id;
    $("detail-case-id").textContent = report.id; $("detail-patient-age").textContent = `${report.age} years (synthetic)`;
    $("detail-patient-gender").textContent = report.gender; $("detail-report-date").textContent = new Date(`${report.date}T12:00:00`).toLocaleDateString();
    $("detail-medicine").textContent = report.medicine; $("detail-dosage").textContent = report.dosage;
    $("detail-priority").textContent = report.priority; $("detail-status").textContent = report.status;
    $("detail-ml-category").textContent = report.mlPrediction || "Unavailable";
    $("detail-status-label").textContent = report.status; $("detail-description").textContent = report.description;
    $("detail-priority-explanation").textContent = report.explanation;
    const symptoms = $("detail-symptoms"); symptoms.replaceChildren();
    report.symptoms.forEach((text) => { const tag = document.createElement("span"); tag.className = "case-symptom-tag"; tag.textContent = text; symptoms.append(tag); });
    const review = report.review;
    $("saved-review-panel").hidden = !review;
    if (review) {
      $("saved-review-findings").textContent = review.clinicalFindings; $("saved-review-assessment").textContent = review.symptomAssessment;
      $("saved-review-comments").textContent = review.reviewComments; $("saved-review-recommendations").textContent = review.recommendations;
      $("saved-reviewer").textContent = review.reviewerName; $("saved-reviewed-at").textContent = new Date(review.reviewedAt).toLocaleString();
    }
    const form = $("report-review-form"); form.hidden = !canReview || Boolean(review) || report.status !== "PENDING"; form.reset();
    $("detail-ml-result").textContent = report.mlPrediction
      ? `Saved model category: ${report.mlPrediction}. This is experimental output and not a clinical conclusion.`
      : "No valid model prediction was saved for this report. Java rules remain available; this is not a clinical conclusion.";
    modal.hidden = false; document.body.style.overflow = "hidden"; $("close-case-modal").focus();
  }
  async function load() {
    const empty = $("cases-empty-state"); empty.hidden = false; empty.textContent = "Loading reports…"; tableBody.setAttribute("aria-busy", "true");
    try {
      const user = await window.PharmaShieldApi.getCurrentUser();
      canReview = user.accountStatus === "ACTIVE" && ["MEDICAL_REVIEWER", "MEDICAL_EXPERT", "RESEARCHER", "ADMIN"].includes(user.role);
      const data = await window.PharmaShieldApi.getReports();
      reports = data.map((r) => ({ id:String(r.id), age:r.patientAge == null ? "Not provided" : r.patientAge, gender:r.gender || "Not provided", medicine:r.medicineName, dosage:r.dosage || "Not provided", reaction:r.reportedSymptoms, symptoms:r.extractedSymptoms?.length ? r.extractedSymptoms : [r.reportedSymptoms], date:r.createdAt ? String(r.createdAt).slice(0,10) : r.reactionDate, priority:r.priority || "LOW", status:r.reviewStatus, reviewerNotes:r.reviewerNotes || "", review:r.review || null, mlPrediction:r.mlPredictedCategory || null, description:r.description || r.reportedSymptoms, explanation:"Java rule-based priority is experimental and does not establish drug causality or a diagnosis." }));
      empty.textContent = "No reports match your search and filters."; render();
    } catch (error) { empty.hidden = false; empty.textContent = error.message; toast(error.message); }
    finally { tableBody.removeAttribute("aria-busy"); }
  }
  $("report-review-form").addEventListener("submit", async (event) => {
    event.preventDefault(); const form = event.currentTarget; if (!activeId || !canReview || !form.reportValidity()) return;
    const button = $("submit-review"); button.disabled = true;
    try {
      await window.PharmaShieldApi.reviewReport(activeId, { status:$("review-final-decision").value, clinicalFindings:$("review-clinical-findings").value.trim(), symptomAssessment:$("review-symptom-assessment").value.trim(), reviewComments:$("review-comments").value.trim(), recommendations:$("review-recommendations").value.trim() });
      const reportId = activeId; await load(); openDetails(reportId); toast("Review saved and published to the patient and administrator views.");
    } catch (error) { toast(error.message); }
    finally { button.disabled = false; }
  });
  $("cases-logout").addEventListener("click", async () => { try { await window.PharmaShieldApi.logout(); window.location.assign("/login.html"); } catch (e) { toast(`Logout failed: ${e.message}`); } });
  $("cases-profile").addEventListener("click", async () => { try { const u = await window.PharmaShieldApi.getCurrentUser(); toast(`Signed in as ${u.fullName} (${u.role.replaceAll("_", " ")}).`); } catch (e) { toast(e.message); } });
  $("cases-notifications").addEventListener("click", () => toast("Report updates appear in the review queue."));
  $("close-case-modal").addEventListener("click", () => { modal.hidden = true; document.body.style.overflow = ""; activeId = null; });
  modal.addEventListener("click", (e) => { if (e.target === modal) $("close-case-modal").click(); });
  document.addEventListener("keydown", (e) => { if (e.key === "Escape" && !modal.hidden) $("close-case-modal").click(); });
  [search, statusFilter, $("case-priority-filter"), $("case-date-filter")].forEach((el) => el.addEventListener("input", render));
  $("reset-case-filters").addEventListener("click", () => { search.value = ""; statusFilter.value = ""; $("case-priority-filter").value = ""; $("case-date-filter").value = ""; render(); });
  const sidebar = $("cases-sidebar"), scrim = $("cases-scrim"), toggle = $("cases-menu-toggle");
  toggle.addEventListener("click", () => { const open = sidebar.classList.toggle("is-open"); scrim.classList.toggle("is-visible", open); toggle.setAttribute("aria-expanded", String(open)); });
  scrim.addEventListener("click", () => { sidebar.classList.remove("is-open"); scrim.classList.remove("is-visible"); toggle.setAttribute("aria-expanded", "false"); });
  $("run-report-analysis").addEventListener("click", async (event) => {
    const r = reports.find((item) => item.id === activeId); if (!r) return;
    const button = event.currentTarget; button.disabled = true;
    try { const a = await window.PharmaShieldApi.analyze({ medicineName:r.medicine, dosage:r.dosage, reportedSymptoms:r.reaction, description:r.description }); $("detail-ml-result").textContent = `Fresh experimental result (not saved): ${a.predictedCategory || "unavailable"}. ${a.disclaimer || "Not a clinical conclusion."}`; }
    catch (e) { $("detail-ml-result").textContent = `Analysis unavailable: ${e.message}`; }
    finally { button.disabled = false; }
  });
  statusFilter.value = "PENDING";
  load();
});
