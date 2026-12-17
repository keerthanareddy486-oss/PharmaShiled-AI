"use strict";

document.addEventListener("DOMContentLoaded", () => {
  const form = document.getElementById("assistant-form");
  const intentSelect = document.getElementById("assistant-intent");
  const medicineField = document.getElementById("medicine-field");
  const analysisFields = document.getElementById("analysis-fields");
  const messageInput = document.getElementById("assistant-message");
  const transcript = document.getElementById("assistant-transcript");
  const status = document.getElementById("assistant-status");
  const submitButton = document.getElementById("assistant-send");
  const consent = document.getElementById("assistant-consent");
  const history = [];

  function updateIntentFields() {
    medicineField.hidden = !["DRUG_SAFETY", "EXPLAIN_ANALYSIS"].includes(intentSelect.value);
    analysisFields.hidden = intentSelect.value !== "EXPLAIN_ANALYSIS";
    document.getElementById("assistant-medicine").required = ["DRUG_SAFETY", "EXPLAIN_ANALYSIS"].includes(intentSelect.value);
    document.getElementById("analysis-symptoms").required = intentSelect.value === "EXPLAIN_ANALYSIS";
  }

  function addMessage(role, content, citations = []) {
    const article = document.createElement("article");
    article.className = `assistant-message ${role === "user" ? "assistant-message--user" : "assistant-message--bot"}`;
    const heading = document.createElement("strong");
    heading.textContent = role === "user" ? "You" : "PharmaShield Assistant";
    const paragraph = document.createElement("p");
    paragraph.textContent = content;
    article.append(heading, paragraph);

    if (citations.length) {
      const list = document.createElement("ol");
      list.className = "assistant-citations";
      citations.forEach((citation) => {
        const item = document.createElement("li");
        const link = document.createElement("a");
        link.textContent = `${citation.title} — ${citation.publisher}${citation.jurisdiction ? ` (${citation.jurisdiction})` : ""}`;
        try {
          const url = new URL(citation.url);
          if (url.protocol === "https:") {
            link.href = url.href;
            link.target = "_blank";
            link.rel = "noopener noreferrer";
          } else {
            link.removeAttribute("href");
          }
        } catch {
          link.removeAttribute("href");
        }
        item.append(link);
        if (citation.updatedAt || citation.excerpt) {
          const detail = document.createElement("p");
          detail.textContent = [citation.updatedAt ? `Label date: ${citation.updatedAt}` : "", citation.excerpt || ""]
            .filter(Boolean).join(" · ");
          item.append(detail);
        }
        list.append(item);
      });
      article.append(list);
    }
    transcript.append(article);
    transcript.scrollTop = transcript.scrollHeight;
  }

  intentSelect.addEventListener("change", updateIntentFields);
  updateIntentFields();

  document.querySelectorAll("[data-prompt]").forEach((button) => {
    button.addEventListener("click", () => {
      intentSelect.value = button.dataset.intent;
      messageInput.value = button.dataset.prompt;
      updateIntentFields();
      messageInput.focus();
      document.getElementById("assistant-form").scrollIntoView({ behavior: "smooth", block: "center" });
    });
  });

  document.getElementById("clear-conversation").addEventListener("click", () => {
    history.length = 0;
    transcript.replaceChildren();
    addMessage("assistant", "Chat cleared. No conversation history is stored by PharmaShield.");
    status.textContent = "Chat history stays in this browser tab and is not saved by PharmaShield.";
    status.classList.remove("is-error");
  });

  form.addEventListener("submit", async (event) => {
    event.preventDefault();
    if (!form.reportValidity()) return;

    const intent = intentSelect.value;
    const message = messageInput.value.trim();
    const medicineName = document.getElementById("assistant-medicine").value.trim();
    const payload = {
      intent,
      message,
      medicineName: medicineName || null,
      allowExternalProcessing: consent.checked,
      history: history.slice(-8),
    };
    if (intent === "EXPLAIN_ANALYSIS") {
      payload.analysisRequest = {
        medicineName,
        dosage: document.getElementById("analysis-dosage").value.trim(),
        reportedSymptoms: document.getElementById("analysis-symptoms").value.trim(),
        description: document.getElementById("analysis-description").value.trim(),
      };
    }

    addMessage("user", message);
    messageInput.value = "";
    submitButton.disabled = true;
    status.textContent = consent.checked ? "Retrieving public references and preparing a response…" : "Preparing source links without external processing…";
    status.classList.remove("is-error");
    try {
      const response = await window.PharmaShieldApi.assistantChat(payload);
      const answer = `${response.answer}\n\n${response.disclaimer}`;
      addMessage("assistant", answer, response.citations || []);
      history.push({ role: "user", content: message }, { role: "assistant", content: response.answer });
      if (history.length > 8) history.splice(0, history.length - 8);
      status.textContent = response.aiGenerated
        ? "Answer generated with retrieved reference context. Review the cited sources."
        : "No external model response was generated. Review the linked sources and configuration notice.";
    } catch (error) {
      addMessage("assistant", error.message || "The assistant could not complete this request.");
      status.textContent = error.message || "The assistant could not complete this request.";
      status.classList.add("is-error");
    } finally {
      submitButton.disabled = false;
      messageInput.focus();
    }
  });
});
