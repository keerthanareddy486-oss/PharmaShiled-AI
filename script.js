"use strict";

document.addEventListener("DOMContentLoaded", () => {
  const modal = document.getElementById("report-modal");
  const reportDetailsModal = document.getElementById("report-details-modal");
  const form = document.getElementById("report-form");
  const medicineInput = document.getElementById("medicine-input");
  const reactionInput = document.getElementById("reaction-input");
  const patientAgeInput = document.getElementById("patient-age-input");
  const patientGenderInput = document.getElementById("patient-gender-input");
  const dosageInput = document.getElementById("dosage-input");
  const reactionDateInput = document.getElementById("reaction-date-input");
  const languageSelect = document.getElementById("report-language");
  const voiceStatus = document.getElementById("voice-status");
  const voiceButton = document.getElementById("voice-button");
  const recordButton = document.getElementById("record-button");
  const audioPlayback = document.getElementById("audio-playback");
  const reportRows = document.getElementById("report-rows");
  const toastRegion = document.getElementById("toast-region");
  let recognition = null;
  let mediaRecorder = null;
  let audioStream = null;
  let audioUrl = null;
  let storedReports = [];
  let dashboardSummary = null;

  function localDateString(date = new Date()) {
    return new Date(date.getTime() - date.getTimezoneOffset() * 60000).toISOString().slice(0, 10);
  }

  reactionDateInput.max = localDateString();
  reactionDateInput.value = localDateString();

  document.getElementById("overview-date").textContent = new Intl.DateTimeFormat("en", {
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
    window.setTimeout(() => toast.remove(), 3800);
  }

  function closeModal() {
    modal.hidden = true;
    document.body.style.overflow = "";
    stopRecognition();
    stopRecording();
    audioPlayback.pause();
    audioPlayback.removeAttribute("src");
    audioPlayback.hidden = true;
    if (audioUrl) {
      URL.revokeObjectURL(audioUrl);
      audioUrl = null;
    }
  }

  function closeReportDetails() {
    reportDetailsModal.hidden = true;
    document.body.style.overflow = "";
  }

  function showReportDetails(report) {
    const values = {
      "patient-detail-id": report.id,
      "patient-detail-medicine": report.medicineName,
      "patient-detail-dosage": report.dosage || "Not provided",
      "patient-detail-age": report.patientAge == null ? "Not provided" : `${report.patientAge} years (synthetic)`,
      "patient-detail-gender": report.gender || "Not provided",
      "patient-detail-date": new Intl.DateTimeFormat("en", { dateStyle: "medium" })
        .format(new Date(`${report.reactionDate}T12:00:00`)),
      "patient-detail-priority": report.priority || "Not available",
      "patient-detail-symptoms": report.reportedSymptoms || "Not provided",
      "patient-detail-description": report.description || "Not provided",
      "patient-detail-notes": report.reviewerNotes || "No reviewer notes have been added.",
    };
    Object.entries(values).forEach(([id, value]) => {
      document.getElementById(id).textContent = String(value);
    });
    const review = report.review;
    const publishedReview = document.getElementById("patient-published-review");
    publishedReview.hidden = !review;
    if (review) {
      document.getElementById("patient-review-decision").textContent = review.finalDecision;
      document.getElementById("patient-review-findings").textContent = review.clinicalFindings;
      document.getElementById("patient-review-assessment").textContent = review.symptomAssessment;
      document.getElementById("patient-review-comments").textContent = review.reviewComments;
      document.getElementById("patient-review-recommendations").textContent = review.recommendations;
      document.getElementById("patient-reviewer-name").textContent = review.reviewerName;
      document.getElementById("patient-review-date").textContent = new Date(review.reviewedAt).toLocaleString();
    }
    const status = document.getElementById("patient-detail-status");
    status.textContent = statusLabel(report.reviewStatus);
    status.className = `patient-status status-${String(report.reviewStatus).toLowerCase()}`;
    reportDetailsModal.hidden = false;
    document.body.style.overflow = "hidden";
    document.getElementById("close-report-details").focus();
  }

  function openModal() {
    modal.hidden = false;
    document.body.style.overflow = "hidden";
    window.setTimeout(() => medicineInput.focus(), 30);
  }

  function stopRecognition() {
    if (recognition) {
      recognition.stop();
      recognition = null;
    }
    voiceButton.classList.remove("is-active");
    voiceButton.querySelector("span").textContent = "Start voice input";
  }

  function stopRecording() {
    if (mediaRecorder && mediaRecorder.state !== "inactive") mediaRecorder.stop();
  }

  document.getElementById("open-report").addEventListener("click", openModal);
  document.getElementById("close-report").addEventListener("click", closeModal);
  document.getElementById("cancel-report").addEventListener("click", closeModal);
  document.getElementById("close-report-details").addEventListener("click", closeReportDetails);
  reportDetailsModal.addEventListener("click", (event) => {
    if (event.target === reportDetailsModal) closeReportDetails();
  });
  modal.addEventListener("click", (event) => {
    if (event.target === modal) closeModal();
  });
  document.addEventListener("keydown", (event) => {
    if (event.key === "Escape" && !reportDetailsModal.hidden) closeReportDetails();
    else if (event.key === "Escape" && !modal.hidden) closeModal();
  });

  document.getElementById("dismiss-notice").addEventListener("click", () => {
    document.querySelector(".notice-banner").remove();
  });
  document.querySelector(".notification-button").addEventListener("click", () => {
    showToast("You are viewing sample notifications. No live alerts are connected.");
  });
  document.querySelector(".profile-button").addEventListener("click", async () => {
    try {
      const user = await window.PharmaShieldApi.getCurrentUser();
      showToast(`Signed in as ${user.fullName} (${user.role.replaceAll("_", " ")}).`);
    } catch (error) {
      showToast(error.message);
    }
  });
  document.getElementById("logout-button").addEventListener("click", async () => {
    try {
      await window.PharmaShieldApi.logout();
      window.location.assign("/login.html");
    } catch (error) {
      showToast(`Logout failed: ${error.message}`);
    }
  });

  const searchInput = document.getElementById("report-search");
  const statusFilter = document.getElementById("status-filter");
  const emptyState = document.getElementById("empty-state");
  const visibleCount = document.getElementById("visible-count");

  function filterReports() {
    const searchTerm = searchInput.value.trim().toLowerCase();
    const status = statusFilter.value;
    let visible = 0;
    [...reportRows.rows].forEach((row) => {
      const matchesSearch = row.textContent.toLowerCase().includes(searchTerm);
      const matchesStatus = status === "all" || row.dataset.status === status;
      const show = matchesSearch && matchesStatus;
      row.hidden = !show;
      if (show) visible += 1;
    });
    visibleCount.textContent = String(visible);
    emptyState.textContent = storedReports.length
      ? "No reports match your search. Try another term or status."
      : "No stored reports are available.";
    emptyState.hidden = visible !== 0;
    document.getElementById("report-total-count").textContent = String(storedReports.length);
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
        row.insertCell().textContent = new Intl.DateTimeFormat("en", {
          month: "short",
          day: "numeric",
          year: "numeric",
        }).format(new Date(`${report.reactionDate}T12:00:00`));

        const reviewCell = row.insertCell();
        const review = document.createElement("span");
        review.className = `status-badge ${report.reviewStatus === "APPROVED" ? "status-complete" : report.reviewStatus === "REJECTED" ? "status-progress" : "status-review"}`;
        const statusDot = document.createElement("i");
        review.append(statusDot, document.createTextNode(statusLabel(report.reviewStatus)));
        reviewCell.append(review);

        const actionCell = row.insertCell();
        const action = document.createElement("button");
        action.className = "row-menu";
        action.type = "button";
        action.textContent = "↗";
        action.setAttribute("aria-label", `View report ${report.id}`);
        action.addEventListener("click", async () => {
          try {
            const details = await window.PharmaShieldApi.getReport(report.id);
            showReportDetails(details);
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
    document.getElementById("overview-total-reports").textContent = String(summary.totalReports);
    document.getElementById("overview-pending-reviews").textContent = String(summary.pendingReview);
    document.getElementById("overview-reviewed-reports").textContent = String(summary.approvedReview + summary.rejectedReview);
    document.getElementById("overview-high-priority").textContent = String(summary.highPriority);
    document.getElementById("overview-chart-total").textContent = String(summary.totalReports);
    document.getElementById("overview-priority-total").textContent = String(summary.totalReports);
    document.getElementById("overview-chart-high").textContent = String(summary.highPriority);
    document.getElementById("overview-chart-medium").textContent = String(summary.mediumPriority);
    document.getElementById("overview-chart-low").textContent = String(summary.lowPriority);
  }

  function updateCharts() {
    if (!window.activityChart || !window.priorityChart) return;
    const monthCount = Number(document.getElementById("activity-range").value);
    const currentMonth = new Date();
    const months = Array.from({ length: monthCount }, (_, index) => {
      const monthDate = new Date(currentMonth.getFullYear(), currentMonth.getMonth() - monthCount + index + 1, 1);
      return {
        key: `${monthDate.getFullYear()}-${String(monthDate.getMonth() + 1).padStart(2, "0")}`,
        label: new Intl.DateTimeFormat("en", { month: "short" }).format(monthDate),
      };
    });
    const reportsByMonth = months.map(({ key }) => storedReports.filter((report) => report.reactionDate.startsWith(key)).length);
    const reviewedByMonth = months.map(({ key }) => storedReports.filter((report) =>
      report.reactionDate.startsWith(key) && report.reviewStatus !== "PENDING").length);

    window.activityChart.data.labels = months.map(({ label }) => label);
    window.activityChart.data.datasets[0].data = reportsByMonth;
    window.activityChart.data.datasets[1].data = reviewedByMonth;
    window.activityChart.options.scales.y.min = 0;
    window.activityChart.options.scales.y.max = undefined;
    window.activityChart.update();

    if (dashboardSummary) {
      window.priorityChart.data.datasets[0].data = [
        dashboardSummary.highPriority,
        dashboardSummary.mediumPriority,
        dashboardSummary.lowPriority,
      ];
      window.priorityChart.update();
    }
  }

  async function loadWorkspaceData() {
    emptyState.textContent = "Loading stored reports…";
    emptyState.hidden = false;
    reportRows.setAttribute("aria-busy", "true");
    try {
      const [reports, summary] = await Promise.all([
        window.PharmaShieldApi.getReports(),
        window.PharmaShieldApi.getDashboardSummary(),
      ]);
      storedReports = reports;
      dashboardSummary = summary;
      renderReports();
      updateSummary(summary);
      updateCharts();
    } catch (error) {
      storedReports = [];
      reportRows.replaceChildren();
      visibleCount.textContent = "0";
      document.getElementById("report-total-count").textContent = "0";
      emptyState.textContent = error.message;
      emptyState.hidden = false;
      showToast(error.message);
    } finally {
      reportRows.removeAttribute("aria-busy");
    }
  }

  searchInput.addEventListener("input", filterReports);
  statusFilter.addEventListener("change", filterReports);
  document.getElementById("view-all-reports").addEventListener("click", () => {
    searchInput.value = "";
    statusFilter.value = "all";
    filterReports();
    document.getElementById("reports").scrollIntoView({ behavior: "smooth" });
    searchInput.focus({ preventScroll: true });
  });
  document.querySelectorAll(".nav-link").forEach((link) => {
    link.addEventListener("click", () => {
      document.querySelectorAll(".nav-link").forEach((item) => item.classList.remove("active"));
      link.classList.add("active");
      closeSidebar();
    });
  });

  const sidebar = document.getElementById("sidebar");
  const menuToggle = document.getElementById("menu-toggle");
  const sidebarScrim = document.getElementById("sidebar-scrim");

  function closeSidebar() {
    sidebar.classList.remove("is-open");
    sidebarScrim.classList.remove("is-visible");
    menuToggle.setAttribute("aria-expanded", "false");
  }

  menuToggle.addEventListener("click", () => {
    const isOpen = sidebar.classList.toggle("is-open");
    sidebarScrim.classList.toggle("is-visible", isOpen);
    menuToggle.setAttribute("aria-expanded", String(isOpen));
  });
  sidebarScrim.addEventListener("click", closeSidebar);

  voiceButton.addEventListener("click", () => {
    if (recognition) {
      stopRecognition();
      voiceStatus.textContent = "Voice input stopped.";
      return;
    }
    const SpeechRecognition = window.SpeechRecognition || window.webkitSpeechRecognition;
    if (!SpeechRecognition) {
      voiceStatus.textContent = "Speech recognition is not available in this browser. You can type the report instead.";
      return;
    }

    recognition = new SpeechRecognition();
    recognition.lang = languageSelect.value;
    recognition.interimResults = false;
    recognition.continuous = false;
    recognition.onstart = () => {
      voiceButton.classList.add("is-active");
      voiceButton.querySelector("span").textContent = "Listening…";
      voiceStatus.textContent = "Listening for one phrase. Your browser may ask for microphone permission.";
    };
    recognition.onresult = (event) => {
      const transcript = event.results[0][0].transcript.trim();
      if (!transcript) return;
      if (document.activeElement === medicineInput || (!medicineInput.value && !reactionInput.value)) {
        medicineInput.value = medicineInput.value ? `${medicineInput.value} ${transcript}` : transcript;
      } else {
        reactionInput.value = reactionInput.value ? `${reactionInput.value} ${transcript}` : transcript;
      }
      voiceStatus.textContent = "Voice text added. Please check and correct it before submitting.";
    };
    recognition.onerror = (event) => {
      voiceStatus.textContent = event.error === "not-allowed"
        ? "Microphone permission was denied. You can type the report instead."
        : `Voice input could not start (${event.error}). You can type the report instead.`;
      stopRecognition();
    };
    recognition.onend = () => {
      recognition = null;
      voiceButton.classList.remove("is-active");
      voiceButton.querySelector("span").textContent = "Start voice input";
    };
    recognition.start();
  });

  languageSelect.addEventListener("change", () => {
    if (recognition) {
      stopRecognition();
      voiceStatus.textContent = "Language changed. Start voice input again to use the selected language.";
    }
  });

  recordButton.addEventListener("click", async () => {
    if (mediaRecorder && mediaRecorder.state === "recording") {
      stopRecording();
      return;
    }
    if (!navigator.mediaDevices || !navigator.mediaDevices.getUserMedia || !window.MediaRecorder) {
      voiceStatus.textContent = "Audio recording is not supported in this browser. You can use voice input or type instead.";
      return;
    }
    try {
      audioStream = await navigator.mediaDevices.getUserMedia({ audio: true });
      const chunks = [];
      mediaRecorder = new MediaRecorder(audioStream);
      mediaRecorder.ondataavailable = (event) => {
        if (event.data.size > 0) chunks.push(event.data);
      };
      mediaRecorder.onstop = () => {
        audioStream.getTracks().forEach((track) => track.stop());
        audioStream = null;
        if (chunks.length && !modal.hidden) {
          if (audioUrl) URL.revokeObjectURL(audioUrl);
          audioUrl = URL.createObjectURL(new Blob(chunks, { type: mediaRecorder.mimeType || "audio/webm" }));
          audioPlayback.src = audioUrl;
          audioPlayback.hidden = false;
          voiceStatus.textContent = "Recording ready for playback. Audio stays in this browser tab and is not uploaded.";
        }
        recordButton.classList.remove("is-active");
        recordButton.querySelector("span:last-child").textContent = "Record audio";
      };
      mediaRecorder.start();
      recordButton.classList.add("is-active");
      recordButton.querySelector("span:last-child").textContent = "Stop recording";
      voiceStatus.textContent = "Recording in progress. Select “Stop recording” when finished.";
    } catch (error) {
      voiceStatus.textContent = error.name === "NotAllowedError"
        ? "Microphone permission was denied. You can type the report instead."
        : "Could not access the microphone. Check browser permissions or type the report instead.";
    }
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
        description: "Synthetic demonstration report submitted from the overview page.",
      });
      form.reset();
      reactionDateInput.value = localDateString();
      audioPlayback.pause();
      audioPlayback.removeAttribute("src");
      audioPlayback.hidden = true;
      closeModal();
      searchInput.value = "";
      statusFilter.value = "all";
      await loadWorkspaceData();
      showToast(savedReport.priority === "HIGH"
        ? "HIGH safety warning saved. Prompt qualified human assessment is required."
        : "Synthetic report saved. Its review status is PENDING.");
      document.getElementById("reports").scrollIntoView({ behavior: "smooth" });
    } catch (error) {
      voiceStatus.textContent = error.message;
      showToast(error.message);
    } finally {
      submitButton.disabled = false;
      submitButton.innerHTML = 'Save synthetic report <span aria-hidden="true">→</span>';
    }
  });

  document.getElementById("activity-range").addEventListener("change", updateCharts);

  if (window.Chart) {
    Chart.defaults.font.family = '"DM Sans", sans-serif';
    Chart.defaults.color = "#92a0b0";
    Chart.defaults.animation.duration = 650;
    const activityCanvas = document.getElementById("activity-chart");
    window.activityChart = new Chart(activityCanvas, {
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
        plugins: { legend: { display: false }, tooltip: { backgroundColor: "#17304f", padding: 10, cornerRadius: 6, titleFont: { size: 10 }, bodyFont: { size: 10 }, displayColors: true, boxWidth: 7, boxHeight: 7 } },
        scales: {
          x: { grid: { display: false, drawBorder: false }, border: { display: false }, ticks: { color: "#9aa6b5", font: { size: 9 }, padding: 8 } },
          y: { beginAtZero: true, ticks: { precision: 0, color: "#a1acb9", font: { size: 8 }, padding: 8 }, grid: { color: "#f0f3f6", drawBorder: false }, border: { display: false } },
        },
      },
    });

    window.priorityChart = new Chart(document.getElementById("priority-chart"), {
      type: "doughnut",
      data: {
        labels: ["HIGH", "MEDIUM", "LOW"],
        datasets: [{ data: [0, 0, 0], backgroundColor: ["#e79686", "#efc16b", "#63b99b"], borderWidth: 3, borderColor: "#fff", hoverOffset: 3 }],
      },
      options: { responsive: true, maintainAspectRatio: false, cutout: "76%", plugins: { legend: { display: false }, tooltip: { backgroundColor: "#17304f", padding: 9, cornerRadius: 5, titleFont: { size: 9 }, bodyFont: { size: 9 } } } },
    });
  } else {
    document.querySelectorAll(".chart-summary, .priority-legend").forEach((element) => {
      const note = document.createElement("p");
      note.className = "voice-hint";
      note.textContent = "Charts need an internet connection to load the Chart.js library.";
      element.after(note);
    });
  }

  loadWorkspaceData();

  window.addEventListener("beforeunload", () => {
    if (audioUrl) URL.revokeObjectURL(audioUrl);
    if (audioStream) audioStream.getTracks().forEach((track) => track.stop());
  });
});
