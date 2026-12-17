"use strict";

document.addEventListener("DOMContentLoaded", () => {
  const sidebar = document.getElementById("analysis-sidebar");
  const menuToggle = document.getElementById("menu-toggle");
  const sidebarScrim = document.getElementById("sidebar-scrim");
  const form = document.getElementById("analysis-form-element");
  const description = document.getElementById("reaction-description");
  const characterCount = document.getElementById("character-count");
  const results = document.getElementById("analysis-results");
  const analyzeButton = document.getElementById("analyze-button");
  const buttonLabel = document.getElementById("analyze-button-label");
  const formStatus = document.getElementById("form-status");
  const reactionDate = document.getElementById("reaction-date");

  const today = new Date();
  reactionDate.max = new Date(today.getTime() - today.getTimezoneOffset() * 60000).toISOString().slice(0, 10);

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
  sidebar.querySelectorAll(".nav-link").forEach((link) => {
    link.addEventListener("click", closeSidebar);
  });

  function updateCharacterCount() {
    characterCount.textContent = `${description.value.length} / ${description.maxLength}`;
  }
  description.addEventListener("input", updateCharacterCount);

  function renderAnalysis(analysis, report) {
    const medicine = document.getElementById("medicine-name").value.trim();
    const reportText = description.value.trim();
    document.getElementById("result-medicine").textContent = medicine;
    document.getElementById("result-symptoms").textContent = reportText;

    const keywordList = document.getElementById("result-keywords");
    keywordList.replaceChildren();
    const matchedKeywords = [...new Set([...(analysis.matchedKeywords || []), ...(analysis.matchedWarningKeywords || [])])];
    if (matchedKeywords.length === 0) {
      const emptyNote = document.createElement("span");
      emptyNote.className = "keyword-empty";
      emptyNote.textContent = "No configured keywords matched. Review the report text directly.";
      keywordList.append(emptyNote);
    } else {
      matchedKeywords.forEach((term) => {
        const chip = document.createElement("span");
        chip.className = "keyword-chip";
        chip.textContent = term;
        keywordList.append(chip);
      });
    }

    const priority = analysis.priority || "LOW";
    const priorityBadge = document.getElementById("review-priority");
    priorityBadge.className = `review-priority priority-${priority.toLowerCase()}`;
    priorityBadge.textContent = priority;

    const severeAlert = document.getElementById("severe-warning-alert");
    const severeTerms = [...new Set([...(analysis.matchedWarningKeywords || []), ...(analysis.matchedSeverePhrases || [])])];
    const isSevere = priority === "HIGH" || severeTerms.length > 0 || analysis.ruleBasedSafetyFlag === "SEVERE_WARNING_MATCHED";
    severeAlert.hidden = !isSevere;
    if (isSevere) {
      document.getElementById("severe-warning-message").textContent = severeTerms.length
        ? `Matched severe phrase(s): ${severeTerms.join(", ")}. Prompt qualified human assessment is required; ML cannot downgrade this priority.`
        : "Java safety rules assigned HIGH priority. Prompt qualified human assessment is required.";
    }

    const probabilityValue = document.getElementById("probability-value");
    const probabilityMeta = document.getElementById("probability-meta");
    const probabilityFill = document.getElementById("probability-fill");
    if (analysis.mlAvailable) {
      const category = analysis.predictedCategory || analysis.mlPrediction || "Available";
      const probs = analysis.modelProbabilities || {};
      const activeProb = typeof probs[category] === "number"
        ? probs[category]
        : (typeof probs[analysis.mlPrediction] === "number" ? probs[analysis.mlPrediction] : null);
      probabilityValue.textContent = category;
      probabilityMeta.textContent = activeProb !== null
        ? `Experimental (${Math.round(activeProb * 100)}%)`
        : "Experimental";
      probabilityFill.style.width = activeProb !== null ? `${Math.round(activeProb * 100)}%` : "50%";
    } else {
      probabilityValue.textContent = "Unavailable";
      probabilityMeta.textContent = "Java safety fallback active";
      probabilityFill.style.width = "0";
    }
    document.getElementById("analysis-explanation").textContent = [
      analysis.explanation || "No explanation was provided by the analysis service.",
      `Java priority: ${priority}.`,
      `Raw ML category: ${analysis.mlPrediction || "unavailable"}.`,
      `Final FastAPI category: ${analysis.predictedCategory || "unavailable"}.`,
      `FastAPI safety flag: ${analysis.ruleBasedSafetyFlag || "unavailable"}.`,
      analysis.matchedSeverePhrases && analysis.matchedSeverePhrases.length
        ? `Severe phrases matched: ${analysis.matchedSeverePhrases.join(", ")}.`
        : "",
      `Report ${report.id} saved with ${report.reviewStatus} review status.`,
    ].filter(Boolean).join(" ");
    results.hidden = false;
    results.scrollIntoView({ behavior: "smooth", block: "start" });
  }

  form.addEventListener("submit", async (event) => {
    event.preventDefault();
    if (!form.reportValidity()) return;

    analyzeButton.disabled = true;
    analyzeButton.classList.add("is-loading");
    buttonLabel.textContent = "Analyzing…";
    formStatus.textContent = "Sending synthetic report details to the backend for experimental analysis and storage.";
    results.hidden = true;
    const report = {
      patientAge: Number(document.getElementById("patient-age").value),
      gender: document.getElementById("patient-gender").value,
      medicineName: document.getElementById("medicine-name").value.trim(),
      dosage: document.getElementById("medicine-dosage").value.trim(),
      reactionDate: reactionDate.value,
      reportedSymptoms: description.value.trim(),
      description: description.value.trim(),
    };
    try {
      const analysis = await window.PharmaShieldApi.analyze({
        medicineName: report.medicineName,
        dosage: report.dosage,
        reportedSymptoms: report.reportedSymptoms,
        description: report.description,
      });
      const savedReport = await window.PharmaShieldApi.createReport(report);
      renderAnalysis(analysis, savedReport);
      formStatus.textContent = analysis.matchedWarningKeywords && analysis.matchedWarningKeywords.length
        ? "Severe warning detected. Prompt qualified human assessment is required; the report was saved for review."
        : "Analysis complete and report saved. This experimental output requires qualified human review.";
    } catch (error) {
      formStatus.textContent = error.message;
    } finally {
      analyzeButton.disabled = false;
      analyzeButton.classList.remove("is-loading");
      buttonLabel.textContent = "Analyze ADR";
    }
  });

  form.addEventListener("reset", () => {
    window.setTimeout(() => {
      updateCharacterCount();
      results.hidden = true;
      document.getElementById("severe-warning-alert").hidden = true;
      document.getElementById("probability-fill").style.width = "0";
      analyzeButton.disabled = false;
      analyzeButton.classList.remove("is-loading");
      buttonLabel.textContent = "Analyze ADR";
      formStatus.textContent = "";
    }, 0);
  });

  document.getElementById("notification-button").addEventListener("click", () => {
    formStatus.textContent = "Notifications are not connected in this frontend demonstration.";
  });
  document.getElementById("analysis-profile").addEventListener("click", async () => {
    try {
      const user = await window.PharmaShieldApi.getCurrentUser();
      formStatus.textContent = `Signed in as ${user.fullName} (${user.role.replaceAll("_", " ")}).`;
    } catch (error) {
      formStatus.textContent = error.message;
    }
  });
});
