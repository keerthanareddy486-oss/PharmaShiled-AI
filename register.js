"use strict";

document.addEventListener("DOMContentLoaded", () => {
  const form = document.getElementById("register-form");
  const message = document.getElementById("register-message");
  const fields = [
    { input: document.getElementById("register-name"), error: document.getElementById("name-error") },
    { input: document.getElementById("register-email"), error: document.getElementById("email-error") },
    { input: document.getElementById("register-username"), error: document.getElementById("username-error") },
    { input: document.getElementById("register-password"), error: document.getElementById("register-password-error") },
    { input: document.getElementById("confirm-password"), error: document.getElementById("confirm-password-error") },
  ];

  document.querySelectorAll("[data-password-toggle]").forEach((button) => {
    button.addEventListener("click", () => {
      const input = document.getElementById(button.dataset.passwordToggle);
      const revealPassword = input.type === "password";
      input.type = revealPassword ? "text" : "password";
      button.textContent = revealPassword ? "Hide" : "Show";
      button.setAttribute("aria-label", `${revealPassword ? "Hide" : "Show"} ${input.labels[0].textContent}`);
      button.setAttribute("aria-pressed", String(revealPassword));
      input.focus();
    });
  });

  form.addEventListener("submit", async (event) => {
    event.preventDefault();
    message.hidden = true;
    fields.forEach(({ input, error }) => {
      error.textContent = "";
      input.removeAttribute("aria-invalid");
    });

    let firstInvalidField = null;
    const [name, email, username, password, confirmation] = fields.map(({ input }) => input);
    const validationErrors = [
      name.value.trim() ? "" : "Enter your full name.",
      !email.value.trim()
        ? "Enter your email address."
        : email.validity.typeMismatch
          ? "Enter a valid email address."
          : "",
      !username.value.trim()
        ? "Choose a username."
        : username.value.trim().length < 3
          ? "Username must be at least 3 characters."
          : "",
      !password.value
        ? "Enter a password."
        : password.value.length < 12
          ? "Use at least 12 characters for your password."
          : "",
      !confirmation.value
        ? "Confirm your password."
        : password.value !== confirmation.value
          ? "Passwords do not match."
          : "",
    ];

    validationErrors.forEach((error, index) => {
      if (!error) return;
      fields[index].error.textContent = error;
      fields[index].input.setAttribute("aria-invalid", "true");
      firstInvalidField = firstInvalidField || fields[index].input;
    });

    if (firstInvalidField) {
      firstInvalidField.focus();
      return;
    }

    if (!/^[A-Za-z0-9._-]+$/.test(username.value.trim())) {
      fields[2].error.textContent = "Use only letters, numbers, dots, underscores, and hyphens.";
      username.setAttribute("aria-invalid", "true");
      username.focus();
      return;
    }

    const submitButton = form.querySelector('button[type="submit"]');
    submitButton.disabled = true;
    submitButton.querySelector("span").textContent = "Creating account…";
    message.classList.remove("error");
    try {
      await window.PharmaShieldApi.register({
        fullName: name.value.trim(),
        email: email.value.trim(),
        username: username.value.trim(),
        password: password.value,
      });
      message.textContent = "Patient account created. You can now sign in.";
      password.value = "";
      confirmation.value = "";
      message.hidden = false;
    } catch (error) {
      message.textContent = error.message;
      message.classList.add("error");
      message.hidden = false;
    } finally {
      submitButton.disabled = false;
      submitButton.querySelector("span").textContent = "Create Account";
    }
  });
});
