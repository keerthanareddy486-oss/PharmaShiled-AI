"use strict";

document.addEventListener("DOMContentLoaded", () => {
  const form = document.getElementById("login-form");
  const identity = document.getElementById("login-identity");
  const password = document.getElementById("login-password");
  const passwordToggle = document.getElementById("password-toggle");
  const message = document.getElementById("form-message");
  const identityError = document.getElementById("identity-error");
  const passwordError = document.getElementById("password-error");
  const portalChoices = Array.from(document.querySelectorAll(".portal-choice"));
  const registerPrompt = document.getElementById("patient-register-prompt");
  const researcherPrompt = document.getElementById("researcher-apply-prompt");
  const adminPrompt = document.getElementById("admin-access-prompt");
  const intro = document.getElementById("login-intro");

  const portals = {
    patient: {
      label: "Patient / User",
      destination: "/index.html",
      roles: ["USER"],
      intro: "Sign in to view and manage your own reports.",
    },
    researcher: {
      label: "Researcher",
      destination: "/frontend/cases.html",
      roles: ["RESEARCHER", "MEDICAL_REVIEWER", "MEDICAL_EXPERT"],
      intro: "Sign in with an active, approved researcher or medical expert account.",
    },
    admin: {
      label: "Administrator",
      destination: "/dashboard.html",
      roles: ["ADMIN"],
      intro: "Sign in with an active administrator account.",
    },
  };

  const pagePath = window.location.pathname.toLowerCase();
  let selectedPortal = pagePath.endsWith("/admin-login.html")
    ? "admin"
    : pagePath.endsWith("/expert-login.html") ? "researcher" : "patient";

  function selectPortal(portalKey) {
    if (!portals[portalKey]) return;
    selectedPortal = portalKey;
    portalChoices.forEach((choice) => {
      choice.setAttribute("aria-pressed", String(choice.dataset.portal === selectedPortal));
    });
    if (intro) intro.textContent = portals[selectedPortal].intro;
    if (registerPrompt) registerPrompt.hidden = selectedPortal !== "patient";
    if (researcherPrompt) researcherPrompt.hidden = selectedPortal !== "researcher";
    if (adminPrompt) adminPrompt.hidden = selectedPortal !== "admin";
    const buttonLabel = document.querySelector("#login-button span");
    if (buttonLabel) buttonLabel.textContent = "Continue to " + portals[selectedPortal].label + " Portal";
    message.hidden = true;
  }

  portalChoices.forEach((choice) => {
    choice.addEventListener("click", () => selectPortal(choice.dataset.portal));
  });
  selectPortal(selectedPortal);

  function showMessage(text, isError = false) {
    message.textContent = text;
    message.classList.toggle("error", isError);
    message.hidden = false;
  }

  function clearFieldErrors() {
    identityError.textContent = "";
    passwordError.textContent = "";
    identity.removeAttribute("aria-invalid");
    password.removeAttribute("aria-invalid");
  }

  passwordToggle.addEventListener("click", () => {
    const revealPassword = password.type === "password";
    password.type = revealPassword ? "text" : "password";
    passwordToggle.textContent = revealPassword ? "Hide" : "Show";
    passwordToggle.setAttribute("aria-label", revealPassword ? "Hide password" : "Show password");
    passwordToggle.setAttribute("aria-pressed", String(revealPassword));
    password.focus();
  });

  form.addEventListener("submit", async (event) => {
    event.preventDefault();
    clearFieldErrors();
    message.hidden = true;

    let firstInvalidField = null;
    if (!identity.value.trim()) {
      identityError.textContent = "Enter your email or username.";
      identity.setAttribute("aria-invalid", "true");
      firstInvalidField = identity;
    }
    if (!password.value) {
      passwordError.textContent = "Enter your password.";
      password.setAttribute("aria-invalid", "true");
      firstInvalidField = firstInvalidField || password;
    }

    if (firstInvalidField) {
      firstInvalidField.focus();
      return;
    }

    const button = document.getElementById("login-button");
    button.disabled = true;
    button.querySelector("span").textContent = "Signing in…";
    try {
      const user = await window.PharmaShieldApi.login(identity.value.trim(), password.value);
      const portal = portals[selectedPortal];
      let accessError = "";
      if (user.accountStatus !== "ACTIVE") {
        accessError = user.accountStatus === "PENDING_VERIFICATION"
          ? "Your account is awaiting administrator approval. You cannot enter this portal yet."
          : user.accountStatus === "REJECTED"
            ? "This account was not approved for portal access. Contact an administrator for help."
            : "This account is not active and cannot enter this portal.";
      } else if (!portal.roles.includes(user.role)) {
        accessError = "This account does not have " + portal.label + " access. Choose the portal that matches your approved account role.";
      }

      if (accessError) {
        try {
          await window.PharmaShieldApi.logout();
          showMessage(accessError, true);
        } catch (logoutError) {
          showMessage(accessError + " The sign-in session could not be cleared: " + logoutError.message, true);
        }
        return;
      }

      window.location.assign(portal.destination);
    } catch (error) {
      showMessage(error.message, true);
    } finally {
      button.disabled = false;
      button.querySelector("span").textContent = "Continue to " + portals[selectedPortal].label + " Portal";
    }
  });

  document.getElementById("forgot-password")?.addEventListener("click", (event) => {
    event.preventDefault();
    showMessage("Password recovery is not available because no recovery service is configured.");
  });

});
