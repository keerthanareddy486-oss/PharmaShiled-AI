"use strict";

document.addEventListener("DOMContentLoaded", () => {
  const logoutButtons = [
    document.getElementById("logout-button"),
    document.getElementById("profile-menu-logout"),
  ].filter(Boolean);
  if (logoutButtons.length === 0) return;

  async function logoutFrom(button) {
    const label = button.querySelector("span");
    button.disabled = true;
    button.setAttribute("aria-busy", "true");
    if (label) label.textContent = "Signing out...";

    try {
      await window.PharmaShieldApi.logout();
      window.location.replace("/login.html");
    } catch (error) {
      button.disabled = false;
      button.removeAttribute("aria-busy");
      if (label) label.textContent = "Logout";

      const message = "Logout failed: " + (error.message || "The session could not be ended. Please try again.");
      const toastRegion = document.getElementById("dashboard-toast");
      if (!toastRegion) {
        window.alert(message);
        return;
      }

      const toast = document.createElement("div");
      toast.className = "toast";
      toast.setAttribute("role", "alert");
      toast.textContent = message;
      toastRegion.append(toast);
      window.setTimeout(() => toast.remove(), 3600);
    }
  }

  logoutButtons.forEach((button) => {
    button.addEventListener("click", () => logoutFrom(button));
  });
});
