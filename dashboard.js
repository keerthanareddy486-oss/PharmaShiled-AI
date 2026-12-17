"use strict";

document.addEventListener("DOMContentLoaded", () => {
  const sidebar = document.getElementById("sidebar");
  const menuToggle = document.getElementById("menu-toggle");
  const sidebarScrim = document.getElementById("sidebar-scrim");
  const modal = document.getElementById("report-modal");
  const form = document.getElementById("dashboard-report-form");
  const medicineInput = document.getElementById("report-medicine");
  const reactionInput = document.getElementById("report-reaction");
  const patientAgeInput = document.getElementById("dashboard-patient-age");
  const patientGenderInput = document.getElementById("dashboard-patient-gender");
  const dosageInput = document.getElementById("dashboard-dosage");
  const reactionDateInput = document.getElementById("dashboard-reaction-date");
  const languageSelect = document.getElementById("report-language");
  const voiceStatus = document.getElementById("voice-input-status");
  const voiceButton = document.getElementById("voice-input-button");
  const reportRows = document.getElementById("dashboard-report-rows");
  const searchInput = document.getElementById("dashboard-search");
  const emptyState = document.getElementById("reports-empty-state");
  const reportCount = document.getElementById("report-count");
  const reportNavCount = document.getElementById("dashboard-report-nav-count");
  const toastRegion = document.getElementById("dashboard-toast");
  let recognition = null;
  let storedReports = [];
  let dashboardSummary = null;
  let adminUsers = [];
  let verificationApplications = [];
  let currentUserId = null;

  function localDateString(date = new Date()) {
    return new Date(date.getTime() - date.getTimezoneOffset() * 60000).toISOString().slice(0, 10);
  }

  reactionDateInput.max = localDateString();
  reactionDateInput.value = localDateString();

  document.getElementById("dashboard-date").textContent = new Intl.DateTimeFormat("en", {
    weekday: "long",
    day: "numeric",
    month: "long",
    year: "numeric",
  }).format(new Date()).toUpperCase();

  function showToast(message) {
    const toast = document.createElement("div");
    toast.className = "toast";
    toast.textContent = message;
    toastRegion.append(toast);
    window.setTimeout(() => toast.remove(), 3600);
  }

  function renderAdminUsers() {
    const body = document.getElementById("admin-user-rows");
    const empty = document.getElementById("admin-users-empty");
    const query = document.getElementById("admin-user-search").value.trim().toLowerCase();
    const matches = adminUsers.filter((user) =>
      `${user.fullName} ${user.email} ${user.username} ${user.role}`.toLowerCase().includes(query));
    body.replaceChildren();
    document.getElementById("admin-user-count").textContent = String(adminUsers.length);
    empty.hidden = matches.length > 0;
    matches.forEach((user) => {
      const row = document.createElement("tr");
      row.insertCell().textContent = user.fullName;
      row.insertCell().textContent = user.email;
      row.insertCell().textContent = user.username;
      const roleCell = row.insertCell();
      const statusCell = row.insertCell();
      statusCell.textContent = (user.accountStatus || "ACTIVE").replaceAll("_", " ");
      const roleSelect = document.createElement("select");
      roleSelect.className = "admin-role-select";
      roleSelect.setAttribute("aria-label", `Role for ${user.username}`);
      ["USER", "MEDICAL_REVIEWER", "ADMIN"].forEach((role) => {
        const option = document.createElement("option");
        option.value = role;
        option.textContent = role === "USER" ? "Patient (USER)"
          : role === "MEDICAL_REVIEWER" ? "Medical Reviewer" : "Administrator";
        option.selected = user.role === role;
        roleSelect.append(option);
      });
      roleSelect.disabled = user.userId === currentUserId || user.accountStatus !== "ACTIVE";
      if (user.userId === currentUserId) roleSelect.title = "Manage your own role from another administrator account.";
      if (user.accountStatus !== "ACTIVE") roleSelect.title = "Pending and rejected access is managed through verification review.";
      roleCell.append(roleSelect);

      const actionCell = row.insertCell();
      const saveButton = document.createElement("button");
      saveButton.className = "admin-role-save";
      saveButton.type = "button";
      saveButton.textContent = "Save role";
      saveButton.disabled = roleSelect.disabled;
      saveButton.addEventListener("click", async () => {
        if (roleSelect.value === user.role) {
          showToast("Choose a different role before saving.");
          return;
        }
        saveButton.disabled = true;
        saveButton.textContent = "Saving…";
        try {
          const updated = await window.PharmaShieldApi.updateUserRole(user.userId, roleSelect.value);
          user.role = updated.role;
          user.redirectPath = updated.redirectPath;
          user.accountStatus = updated.accountStatus;
          renderAdminUsers();
          showToast(`Role updated for ${user.username}.`);
        } catch (error) {
          saveButton.disabled = false;
          saveButton.textContent = "Save role";
          showToast(error.message);
        }
      });
      actionCell.append(saveButton);
      body.append(row);
    });
  }

  async function loadAdminUsers() {
    const body = document.getElementById("admin-user-rows");
    const empty = document.getElementById("admin-users-empty");
    body.setAttribute("aria-busy", "true");
    empty.hidden = false;
    empty.querySelector("strong").textContent = "Loading accounts…";
    empty.querySelector("span").textContent = "Please wait while the account list loads.";
    try {
      adminUsers = await window.PharmaShieldApi.getAdminUsers();
      renderAdminUsers();
    } catch (error) {
      adminUsers = [];
      renderAdminUsers();
      empty.hidden = false;
      empty.querySelector("strong").textContent = "Could not load accounts";
      empty.querySelector("span").textContent = error.message || "Try refreshing the account list.";
    } finally {
      body.removeAttribute("aria-busy");
    }
  }

  async function loadVerificationApplications() {
    const list = document.getElementById("verification-application-list");
    const status = document.getElementById("verification-load-status");
    status.textContent = "Loading verification requests…";
    list.setAttribute("aria-busy", "true");
    try {
      verificationApplications = await window.PharmaShieldApi.getVerificationApplications();
      renderVerificationApplications();
      status.textContent = verificationApplications.length ? `${verificationApplications.length} applications` : "No verification applications yet.";
    } catch (error) {
      status.textContent = `Could not load verification requests: ${error.message}`;
    } finally { list.removeAttribute("aria-busy"); }
  }

  function renderVerificationApplications() {
    const list = document.getElementById("verification-application-list");
    list.replaceChildren();
    verificationApplications.forEach((application) => {
      const card = document.createElement("article"); card.className = "verification-card";
      const title = document.createElement("h3"); title.textContent = application.fullName;
      const status = document.createElement("p"); status.textContent = `${application.requestedRole.replaceAll("_", " ")} · ${application.status.replaceAll("_", " ")}`;
      const details = document.createElement("p"); details.textContent = `${application.email} · ${application.username} · ${application.designation} · ${application.institution}`;
      const qualification = document.createElement("p"); qualification.textContent = `Qualification / ID: ${application.qualificationDetails}`;
      const files = document.createElement("div"); files.className = "verification-files";
      application.documents.forEach((doc) => { const a = document.createElement("a"); a.href = window.PharmaShieldApi.verificationDocumentUrl(application.applicationId,doc.documentId); a.textContent = `View ${doc.filename} (${Math.ceil(doc.sizeBytes/1024)} KB)`; a.target="_blank"; a.rel="noopener"; files.append(a); });
      card.append(title,status,details,qualification,files);
      if(application.status === "PENDING_VERIFICATION") {
        const actions=document.createElement("div"); actions.className="verification-actions";
        const reason=document.createElement("input"); reason.placeholder="Reason required if rejecting"; reason.maxLength=1000; reason.setAttribute("aria-label","Rejection reason");
        const approve=document.createElement("button"); approve.className="admin-role-save"; approve.textContent="Approve";
        const reject=document.createElement("button"); reject.className="admin-role-save"; reject.textContent="Reject";
        approve.addEventListener("click",()=>decideVerification(application,"APPROVED",reason.value,approve));
        reject.addEventListener("click",()=>decideVerification(application,"REJECTED",reason.value,reject));
        actions.append(reason,approve,reject); card.append(actions);
      } else if(application.rejectionReason) { const rejection=document.createElement("p"); rejection.textContent=`Rejection reason: ${application.rejectionReason}`; card.append(rejection); }
      list.append(card);
    });
  }

  async function decideVerification(application, decision, reason, button) {
    if(decision === "REJECTED" && !reason.trim()){showToast("Enter a rejection reason before rejecting.");return;}
    button.disabled=true;
    try { await window.PharmaShieldApi.decideVerificationApplication(application.applicationId,decision,reason); showToast(`Application ${decision.toLowerCase()}.`); await loadVerificationApplications(); await loadAdminUsers(); }
    catch(error){showToast(error.message);button.disabled=false;}
  }

  function closeSidebar() {
    sidebar.classList.remove("is-open");
    sidebarScrim.classList.remove("is-visible");
    menuToggle.setAttribute("aria-expanded", "false");
  }

  function stopVoiceInput() {
    if (recognition) {
      recognition.stop();
      recognition = null;
    }
    voiceButton.classList.remove("is-active");
    voiceButton.querySelector("span").textContent = "Start voice input";
  }

  function openReportModal(focusVoice) {
    modal.hidden = false;
    document.body.style.overflow = "hidden";
    window.setTimeout(() => (focusVoice ? voiceButton : medicineInput).focus(), 30);
  }

  function closeReportModal() {
    modal.hidden = true;
    document.body.style.overflow = "";
    stopVoiceInput();
  }

  menuToggle.addEventListener("click", () => {
    const isOpen = sidebar.classList.toggle("is-open");
    sidebarScrim.classList.toggle("is-visible", isOpen);
    menuToggle.setAttribute("aria-expanded", String(isOpen));
  });
  sidebarScrim.addEventListener("click", closeSidebar);

  document.querySelectorAll("#dashboard-navigation .nav-link").forEach((link) => {
    link.addEventListener("click", closeSidebar);
  });

  document.getElementById("open-report").addEventListener("click", () => openReportModal(false));
  document.getElementById("analyze-button").addEventListener("click", () => openReportModal(false));
  document.getElementById("voice-report-button").addEventListener("click", () => openReportModal(true));
  document.getElementById("close-report").addEventListener("click", closeReportModal);
  document.getElementById("cancel-report").addEventListener("click", closeReportModal);
  modal.addEventListener("click", (event) => {
    if (event.target === modal) closeReportModal();
  });
  document.addEventListener("keydown", (event) => {
    if (event.key === "Escape" && !modal.hidden) closeReportModal();
    if ((event.metaKey || event.ctrlKey) && event.key.toLowerCase() === "k") {
      event.preventDefault();
      searchInput.focus();
    }
  });

  function filterReports() {
    const searchTerm = searchInput.value.trim().toLowerCase();
    let visibleRows = 0;
    [...reportRows.rows].forEach((row) => {
      const matches = row.textContent.toLowerCase().includes(searchTerm);
      row.hidden = !matches;
      if (matches) visibleRows += 1;
    });
    reportCount.textContent = String(visibleRows);
    emptyState.querySelector("strong").textContent = storedReports.length
      ? "No matching reports"
      : "No stored reports";
    emptyState.querySelector("span").textContent = storedReports.length
      ? "Try another medicine, report ID, reaction, or status."
      : "No reports have been submitted yet.";
    emptyState.hidden = visibleRows !== 0;
  }

  function statusLabel(status) {
    return { PENDING: "Pending", APPROVED: "Approved", REJECTED: "Rejected" }[status] || status;
  }

  function renderReports() {
    reportRows.replaceChildren();
    [...storedReports]
      .sort((left, right) => right.reactionDate.localeCompare(left.reactionDate))
      .forEach((report) => {
        const row = document.createElement("tr");
        row.dataset.priority = report.priority || "LOW";
        row.dataset.status = report.reviewStatus;

        const idCell = row.insertCell();
        const id = document.createElement("span");
        id.className = "report-id";
        id.textContent = report.id;
        idCell.append(id);

        const medicineCell = row.insertCell();
        const medicine = document.createElement("span");
        medicine.className = "medicine-name";
        medicine.textContent = report.medicineName;
        medicineCell.append(medicine);
        const storedLabel = document.createElement("small");
        storedLabel.className = "table-secondary";
        storedLabel.textContent = "Stored report";
        medicineCell.append(storedLabel);

        const reactionCell = row.insertCell();
        const reaction = document.createElement("span");
        reaction.className = "reaction-text";
        reaction.textContent = report.reportedSymptoms;
        reactionCell.append(reaction);

        const priorityCell = row.insertCell();
        const priority = document.createElement("span");
        priority.className = `priority-pill priority-${(report.priority || "LOW").toLowerCase()}`;
        priority.textContent = report.priority || "LOW";
        priorityCell.append(priority);

        row.insertCell().textContent = new Intl.DateTimeFormat("en", {
          month: "short",
          day: "numeric",
          year: "numeric",
        }).format(new Date(`${report.reactionDate}T12:00:00`));

        const statusCell = row.insertCell();
        const status = document.createElement("span");
        status.className = `status-badge ${report.reviewStatus === "APPROVED" ? "status-complete" : report.reviewStatus === "REJECTED" ? "status-progress" : "status-review"}`;
        status.append(document.createElement("i"), document.createTextNode(statusLabel(report.reviewStatus)));
        statusCell.append(status);

        const actionCell = row.insertCell();
        const action = document.createElement("button");
        action.className = "row-menu";
        action.type = "button";
        action.textContent = "↗";
        action.setAttribute("aria-label", `View report ${report.id}`);
        action.addEventListener("click", async () => {
          try {
            const details = await window.PharmaShieldApi.getReport(report.id);
            if (!details.review) {
              showToast(`${details.medicineName}: ${details.priority} priority, ${statusLabel(details.reviewStatus)}. No completed clinical review is available.`);
              return;
            }
            const fields = {
              "admin-review-report-id": details.id,
              "admin-review-medicine": details.medicineName,
              "admin-review-decision": details.review.finalDecision,
              "admin-reviewer-name": details.review.reviewerName,
              "admin-reviewed-at": new Date(details.review.reviewedAt).toLocaleString(),
              "admin-review-findings": details.review.clinicalFindings,
              "admin-review-assessment": details.review.symptomAssessment,
              "admin-review-comments": details.review.reviewComments,
              "admin-review-recommendations": details.review.recommendations,
            };
            Object.entries(fields).forEach(([elementId, value]) => { document.getElementById(elementId).textContent = value || "Not provided"; });
            const detailsPanel = document.getElementById("admin-report-review-details");
            detailsPanel.hidden = false;
            detailsPanel.scrollIntoView({ behavior: "smooth", block: "start" });
          } catch (error) {
            showToast(error.message);
          }
        });
        actionCell.append(action);
        reportRows.append(row);
      });
    filterReports();
  }

  function updateSummary(summary) {
    document.getElementById("dashboard-total").textContent = String(summary.totalReports);
    reportNavCount.textContent = String(summary.totalReports);
    document.getElementById("dashboard-medium").textContent = String(summary.mediumPriority);
    document.getElementById("dashboard-high").textContent = String(summary.highPriority);
    document.getElementById("dashboard-pending").textContent = String(summary.pendingReview);
    document.getElementById("dashboard-chart-total").textContent = String(summary.totalReports);
    document.getElementById("dashboard-status-pending").textContent = String(summary.pendingReview);
    document.getElementById("dashboard-status-approved").textContent = String(summary.approvedReview);
    document.getElementById("dashboard-status-rejected").textContent = String(summary.rejectedReview);
  }

  function updateCharts() {
    if (!window.reportsTrendChart || !dashboardSummary) return;
    const monthCount = Number(document.getElementById("chart-range").value);
    const currentMonth = new Date();
    const months = Array.from({ length: monthCount }, (_, index) => {
      const monthDate = new Date(currentMonth.getFullYear(), currentMonth.getMonth() - monthCount + index + 1, 1);
      return {
        key: `${monthDate.getFullYear()}-${String(monthDate.getMonth() + 1).padStart(2, "0")}`,
        label: new Intl.DateTimeFormat("en", { month: "short" }).format(monthDate),
      };
    });
    window.reportsTrendChart.data.labels = months.map(({ label }) => label);
    window.reportsTrendChart.data.datasets[0].data = months.map(({ key }) =>
      storedReports.filter((report) => report.reactionDate.startsWith(key)).length);
    window.reportsTrendChart.data.datasets[1].data = months.map(({ key }) =>
      storedReports.filter((report) => report.reactionDate.startsWith(key) && report.reviewStatus !== "PENDING").length);
    window.reportsTrendChart.options.scales.y.beginAtZero = true;
    window.reportsTrendChart.update();

    window.statusDistributionChart.data.datasets[0].data = [
      dashboardSummary.pendingReview,
      dashboardSummary.approvedReview,
      dashboardSummary.rejectedReview,
    ];
    window.statusDistributionChart.update();

    const medicines = dashboardSummary.topMedicines.slice(0, 5);
    window.drugReportChart.data.labels = medicines.map((item) => item.medicineName);
    window.drugReportChart.data.datasets[0].data = medicines.map((item) => item.count);
    window.drugReportChart.update();
  }

  function renderRecentActivity() {
    const list = document.getElementById("dashboard-activity-list");
    list.replaceChildren();
    storedReports.slice(0, 3).forEach((report) => {
      const item = document.createElement("li");
      const summary = document.createElement("div");
      const title = document.createElement("strong");
      title.textContent = "Stored ADR report";
      const details = document.createElement("p");
      details.textContent = `${report.medicineName} · ${report.id}`;
      const status = document.createElement("time");
      status.textContent = statusLabel(report.reviewStatus);
      summary.append(title, details, status);
      item.append(summary);
      list.append(item);
    });
    if (!storedReports.length) {
      const empty = document.createElement("li");
      empty.textContent = "No reports have been submitted yet.";
      list.append(empty);
    }
  }

  async function loadDashboardData() {
    emptyState.hidden = false;
    emptyState.querySelector("strong").textContent = "Loading stored reports…";
    emptyState.querySelector("span").textContent = "Fetching summary and reports from the backend.";
    reportRows.setAttribute("aria-busy", "true");
    try {
      const [reports, summary] = await Promise.all([
        window.PharmaShieldApi.getReports(),
        window.PharmaShieldApi.getDashboardSummary(),
      ]);
      storedReports = reports.sort((left, right) => right.reactionDate.localeCompare(left.reactionDate));
      dashboardSummary = summary;
      renderReports();
      updateSummary(summary);
      updateCharts();
      renderRecentActivity();
    } catch (error) {
      storedReports = [];
      reportRows.replaceChildren();
      reportCount.textContent = "0";
      emptyState.hidden = false;
      emptyState.querySelector("strong").textContent = "Could not load stored reports";
      emptyState.querySelector("span").textContent = error.message;
      showToast(error.message);
    } finally {
      reportRows.removeAttribute("aria-busy");
    }
  }

  searchInput.addEventListener("input", filterReports);
  document.getElementById("clear-search").addEventListener("click", () => {
    searchInput.value = "";
    filterReports();
    searchInput.focus();
  });
  document.getElementById("reset-reports").addEventListener("click", () => {
    searchInput.value = "";
    loadDashboardData();
  });
  document.getElementById("admin-user-search").addEventListener("input", renderAdminUsers);
  document.getElementById("refresh-admin-users").addEventListener("click", loadAdminUsers);
  document.getElementById("refresh-verification-applications").addEventListener("click", loadVerificationApplications);
  window.PharmaShieldApi.getCurrentUser().then((user) => {
    if (user.role !== "ADMIN") return;
    currentUserId = user.userId;
    document.getElementById("user-management").hidden = false;
    loadAdminUsers();
    document.getElementById("verification-management").hidden = false;
    loadVerificationApplications();
  }).catch(() => {});

  document.querySelectorAll("[data-toast]").forEach((button) => {
    button.addEventListener("click", () => showToast(button.dataset.toast));
  });
  document.getElementById("notifications-button").addEventListener("click", () => {
    showToast("You are viewing sample notifications. No live alerts are connected.");
  });
  voiceButton.addEventListener("click", () => {
    if (recognition) {
      stopVoiceInput();
      voiceStatus.textContent = "Voice input stopped.";
      return;
    }
    const SpeechRecognition = window.SpeechRecognition || window.webkitSpeechRecognition;
    if (!SpeechRecognition) {
      voiceStatus.textContent = "Speech recognition is not available in this browser. You can type the reaction instead.";
      return;
    }

    recognition = new SpeechRecognition();
    recognition.lang = languageSelect.value;
    recognition.interimResults = false;
    recognition.continuous = false;
    recognition.onstart = () => {
      voiceButton.classList.add("is-active");
      voiceButton.querySelector("span").textContent = "Listening…";
      voiceStatus.textContent = "Listening for one phrase. Your browser may request microphone permission.";
    };
    recognition.onresult = (event) => {
      const transcript = event.results[0][0].transcript.trim();
      if (!transcript) return;
      reactionInput.value = reactionInput.value ? `${reactionInput.value} ${transcript}` : transcript;
      voiceStatus.textContent = "Transcript added. Review and correct it before submitting.";
    };
    recognition.onerror = (event) => {
      voiceStatus.textContent = event.error === "not-allowed"
        ? "Microphone permission was denied. You can type the reaction instead."
        : `Voice input could not start (${event.error}). You can type the reaction instead.`;
      stopVoiceInput();
    };
    recognition.onend = () => {
      recognition = null;
      voiceButton.classList.remove("is-active");
      voiceButton.querySelector("span").textContent = "Start voice input";
    };
    recognition.start();
  });

  languageSelect.addEventListener("change", () => {
    if (!recognition) return;
    stopVoiceInput();
    voiceStatus.textContent = "Language changed. Start voice input again to use the selected language.";
  });

  form.addEventListener("submit", async (event) => {
    event.preventDefault();
    if (!form.reportValidity()) return;

    const submitButton = form.querySelector('button[type="submit"]');
    submitButton.disabled = true;
    submitButton.textContent = "Saving…";
    try {
      const savedReport = await window.PharmaShieldApi.createReport({
        patientAge: Number(patientAgeInput.value),
        gender: patientGenderInput.value,
        medicineName: medicineInput.value.trim(),
        dosage: dosageInput.value.trim(),
        reactionDate: reactionDateInput.value,
        reportedSymptoms: reactionInput.value.trim(),
        description: "Synthetic demonstration report submitted from the dashboard.",
      });
      form.reset();
      reactionDateInput.value = localDateString();
      closeReportModal();
      searchInput.value = "";
      await loadDashboardData();
      showToast(savedReport.priority === "HIGH"
        ? "HIGH safety warning saved. Prompt qualified human assessment is required."
        : "Synthetic report saved. Its review status is PENDING.");
      document.getElementById("recent-reports").scrollIntoView({ behavior: "smooth" });
    } catch (error) {
      voiceStatus.textContent = error.message;
      showToast(error.message);
    } finally {
      submitButton.disabled = false;
      submitButton.innerHTML = 'Save synthetic report <span aria-hidden="true">→</span>';
    }
  });

  document.getElementById("chart-range").addEventListener("change", updateCharts);

  if (!window.Chart) {
    document.querySelectorAll(".dashboard-chart-grid canvas").forEach((canvas) => {
      canvas.hidden = true;
      const fallback = canvas.parentElement.querySelector(".chart-fallback");
      if (fallback) fallback.hidden = false;
    });
    loadDashboardData();
    return;
  }

  Chart.defaults.font.family = '"DM Sans", sans-serif';
  Chart.defaults.color = "#92a0b0";
  Chart.defaults.animation.duration = 550;

  window.reportsTrendChart = new Chart(document.getElementById("reports-over-time"), {
    type: "line",
    data: {
      labels: [],
      datasets: [
        { label: "Reports", data: [], borderColor: "#5b91e5", backgroundColor: "rgba(91,145,229,.10)", fill: true, tension: .38, borderWidth: 2, pointRadius: 2.5, pointHoverRadius: 4, pointBackgroundColor: "#fff", pointBorderWidth: 2 },
        { label: "Reviewed", data: [], borderColor: "#55b693", backgroundColor: "transparent", fill: false, tension: .38, borderWidth: 2, pointRadius: 2.5, pointHoverRadius: 4, pointBackgroundColor: "#fff", pointBorderWidth: 2 },
      ],
    },
    options: {
      responsive: true,
      maintainAspectRatio: false,
      interaction: { intersect: false, mode: "index" },
      plugins: {
        legend: { display: false },
        tooltip: { backgroundColor: "#17304f", padding: 9, cornerRadius: 6, titleFont: { size: 9 }, bodyFont: { size: 9 }, boxWidth: 7, boxHeight: 7 },
      },
      scales: {
        x: { grid: { display: false }, border: { display: false }, ticks: { color: "#9aa6b5", font: { size: 8 }, padding: 7 } },
        y: { beginAtZero: true, ticks: { precision: 0, color: "#a1acb9", font: { size: 8 }, padding: 7 }, grid: { color: "#f0f3f6" }, border: { display: false } },
      },
    },
  });

  window.statusDistributionChart = new Chart(document.getElementById("reaction-categories"), {
    type: "doughnut",
    data: {
      labels: ["Pending", "Approved", "Rejected"],
      datasets: [{ data: [], backgroundColor: ["#5b91e5", "#59b596", "#efbd65"], borderColor: "#fff", borderWidth: 3, hoverOffset: 4 }],
    },
    options: {
      responsive: true,
      maintainAspectRatio: false,
      cutout: "76%",
      plugins: { legend: { display: false }, tooltip: { backgroundColor: "#17304f", padding: 9, cornerRadius: 5, titleFont: { size: 9 }, bodyFont: { size: 9 } } },
    },
  });

  window.drugReportChart = new Chart(document.getElementById("drug-reports"), {
    type: "bar",
    data: {
      labels: [],
      datasets: [{ label: "Reports", data: [], backgroundColor: ["#5b91e5", "#72a2e8", "#86afe9", "#9abbea", "#aec8eb"], borderRadius: 4, borderSkipped: false, maxBarThickness: 42 }],
    },
    options: {
      responsive: true,
      maintainAspectRatio: false,
      plugins: { legend: { display: false }, tooltip: { backgroundColor: "#17304f", padding: 9, cornerRadius: 5, titleFont: { size: 9 }, bodyFont: { size: 9 } } },
      scales: {
        x: { grid: { display: false }, border: { display: false }, ticks: { color: "#7f8da0", font: { size: 9 } } },
        y: { beginAtZero: true, ticks: { precision: 0, color: "#9ca8b6", font: { size: 8 }, padding: 7 }, grid: { color: "#f0f3f6" }, border: { display: false } },
      },
    },
  });

  loadDashboardData();
});
