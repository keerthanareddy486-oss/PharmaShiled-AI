"use strict";

(() => {
  // Keep the frontend and API on the same host name (localhost or 127.0.0.1)
  // so browser SameSite=Lax session and CSRF cookies are sent on API requests.
  const API_BASE_URL = `${window.location.protocol}//${window.location.hostname}:8081`;
  let csrfTokenValue = null;
  let signedInUser = null;

  async function getCsrfToken() {
    if (csrfTokenValue) return csrfTokenValue;
    let response;
    try {
      response = await fetch(`${API_BASE_URL}/api/auth/csrf`, { credentials: "include", signal: AbortSignal.timeout(15000) });
    } catch (error) {
      if (error.name === "TimeoutError" || error.name === "AbortError") {
        throw new Error("The API request timed out after 15 seconds. Try refreshing.");
      }
      throw new Error("Cannot reach the Spring Boot API. Make sure the backend is running on port 8081.");
    }
    const body = await response.json().catch(() => null);
    console.info("[PharmaShield API] CSRF bootstrap", {
      url: `${API_BASE_URL}/api/auth/csrf`,
      status: response.status,
      csrfTokenPresent: Boolean(body && body.token),
    });
    if (!response.ok || !body || !body.token) {
      throw new Error("Could not establish a secure request token. Reload the page and try again.");
    }
    csrfTokenValue = body.token;
    return csrfTokenValue;
  }

  async function request(path, options = {}, redirectOnUnauthorized = true) {
    const headers = new Headers(options.headers || {});
    const method = (options.method || "GET").toUpperCase();
    if (options.body && !(options.body instanceof FormData) && !headers.has("Content-Type")) {
      headers.set("Content-Type", "application/json");
    }
    if (!["GET", "HEAD", "OPTIONS", "TRACE"].includes(method)) {
      headers.set("X-XSRF-TOKEN", await getCsrfToken());
    }

    let response;
    try {
      const requestUrl = `${API_BASE_URL}${path}`;
      const csrfTokenPresent = headers.has("X-XSRF-TOKEN") && Boolean(headers.get("X-XSRF-TOKEN"));
      response = await fetch(requestUrl, {
        ...options,
        method,
        credentials: "include",
        headers,
        signal: options.signal || AbortSignal.timeout(15000),
      });
      console.info("[PharmaShield API] Request", {
        url: requestUrl,
        method,
        status: response.status,
        csrfTokenPresent,
      });
    } catch (error) {
      if (error.name === "TimeoutError" || error.name === "AbortError") {
        throw new Error("The API request timed out after 15 seconds. Try refreshing.");
      }
      throw new Error("Cannot reach the Spring Boot API. Make sure the backend is running on port 8081.");
    }

    const text = await response.text();
    let body = null;
    if (text) {
      try {
        body = JSON.parse(text);
      } catch {
        body = text;
      }
    }

    if (!response.ok) {
      if (response.status === 401 && redirectOnUnauthorized
          && !path.startsWith("/api/auth/login")
          && !path.startsWith("/api/auth/register")) {
        window.location.assign("/login.html");
      }
      const message = body && typeof body === "object"
        ? body.message || body.detail
        : body;
      const error = new Error(message || `The API request failed with HTTP ${response.status}.`);
      error.status = response.status;
      throw error;
    }
    return body;
  }

  function enforcePortalAccess(user) {
    const path = window.location.pathname.replace(/\/+$/, "").toLowerCase();
    const isPatientPage = path.endsWith("/index.html");
    const isExpertPage = path.endsWith("/frontend/cases.html");
    const isAdminPage = path.endsWith("/dashboard.html");
    if (user.accountStatus === "PENDING_VERIFICATION" && !path.endsWith("/verification-pending.html")) { window.location.replace("/verification-pending.html"); return; }
    if (user.accountStatus === "REJECTED" && !path.endsWith("/application-rejected.html")) { window.location.replace("/application-rejected.html"); return; }
    const allowed = (!isPatientPage || user.role === "USER")
      && (!isExpertPage || ["MEDICAL_REVIEWER", "MEDICAL_EXPERT", "RESEARCHER"].includes(user.role))
      && (!isAdminPage || user.role === "ADMIN");
    if (!allowed && user.redirectPath) window.location.replace(user.redirectPath);
  }

  function jsonRequest(method, body) {
    return { method, body: JSON.stringify(body) };
  }

  function updateProfile(user) {
    const roleLabel = { USER: "Patient", MEDICAL_REVIEWER: "Medical Expert", MEDICAL_EXPERT: "Medical Expert", RESEARCHER: "Researcher", ADMIN: "Administrator" }[user.role]
      || user.role.replaceAll("_", " ");
    document.querySelectorAll(".profile-copy strong, .topbar-profile strong").forEach((element) => {
      element.textContent = user.fullName;
    });
    document.querySelectorAll(".profile-copy small, .topbar-profile small").forEach((element) => {
      element.textContent = roleLabel;
    });
    const initials = user.fullName.split(/\s+/).filter(Boolean).slice(0, 2).map((part) => part[0]).join("").toUpperCase();
    document.querySelectorAll(".avatar, .topbar-avatar").forEach((element) => {
      element.textContent = initials;
    });
  }

  const api = Object.freeze({
    register: (details) => request("/api/auth/register", jsonRequest("POST", details)),
    submitExpertApplication: (form) => request("/api/auth/expert-applications", { method: "POST", body: form }),
    login: (identity, password) => request(
      "/api/auth/login",
      jsonRequest("POST", { identity, password }),
      false,
    ),
    logout: async () => {
      const result = await request("/api/auth/logout", { method: "POST" }, false);
      csrfTokenValue = null;
      signedInUser = null;
      return result;
    },
    getCurrentUser: async (refresh = false) => {
      if (refresh) signedInUser = null;
      if (signedInUser) return signedInUser;
      signedInUser = await request("/api/auth/me", {}, false);
      updateProfile(signedInUser);
      enforcePortalAccess(signedInUser);
      return signedInUser;
    },
    getReports: (status) => request(`/api/reports${status ? `?status=${encodeURIComponent(status)}` : ""}`),
    getReport: (id) => request(`/api/reports/${encodeURIComponent(id)}`),
    getDashboardSummary: () => request("/api/dashboard/summary"),
    analyze: (report) => request("/api/analysis/analyze", jsonRequest("POST", report)),
    assistantChat: (message) => request("/api/assistant/chat", jsonRequest("POST", message)),
    createReport: (report) => request("/api/reports", jsonRequest("POST", report)),
    reviewReport: (id, review) => request(
      `/api/reports/${encodeURIComponent(id)}/review`,
      jsonRequest("POST", review),
    ),
    getAdminUsers: () => request("/api/admin/users"),
    updateUserRole: (userId, role) => request(
      `/api/admin/users/${encodeURIComponent(userId)}/role`,
      jsonRequest("PUT", { role }),
    ),
    getVerificationApplications: () => request("/api/admin/verification-applications"),
    decideVerificationApplication: (id, decision, rejectionReason) => request(`/api/admin/verification-applications/${encodeURIComponent(id)}/decision`, jsonRequest("POST", { decision, rejectionReason })),
    verificationDocumentUrl: (applicationId, documentId) => `${API_BASE_URL}/api/admin/verification-applications/${encodeURIComponent(applicationId)}/documents/${encodeURIComponent(documentId)}`,
  });

  window.PharmaShieldApi = api;

  const authPage = /\/(login|register|login-selection|admin-login|expert-login|expert-register)\.html$/.test(window.location.pathname);
  api.getCurrentUser().then((user) => {
    if (authPage) window.location.assign(user.redirectPath);
  }).catch((error) => {
    if (!authPage && error.status === 401) {
      window.location.assign("/login.html");
    } else if (!authPage) {
      console.error("Could not load the signed-in account.", error);
    }
  });

  window.addEventListener("pageshow", (event) => {
    if (!event.persisted || authPage) return;
    api.getCurrentUser(true).catch(() => window.location.replace("/login.html"));
  });
})();
