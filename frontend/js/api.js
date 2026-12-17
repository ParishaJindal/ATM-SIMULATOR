/**
 * ATM Simulation System - API Client Module
 * Course: Programming in Java (25CSE0202)
 * Pure vanilla JavaScript REST client communicating with Java HttpServer endpoints.
 */

const API = {
  getBaseUrl() {
    // If opened directly from file system (file:///), target local server
    if (window.location.protocol === "file:") {
      return "http://localhost:8080/api";
    }
    return "/api";
  },

  /**
   * Generic request helper using fetch(), async/await, and Promises.
   */
  async request(endpoint, options = {}) {
    const config = {
      method: options.method || "GET",
      headers: {
        "Content-Type": "application/json",
        "X-Requested-With": "XMLHttpRequest",
        ...options.headers
      },
      credentials: "include", // Send & receive HttpOnly session cookies
      ...options
    };

    // Fallback Bearer token support for cross-origin or file:// contexts
    const token = sessionStorage.getItem("ATM_SESSION_TOKEN");
    if (token) {
      config.headers["Authorization"] = `Bearer ${token}`;
    }

    if (options.body && typeof options.body === "object") {
      config.body = JSON.stringify(options.body);
    }

    const controller = typeof AbortController !== "undefined" ? new AbortController() : null;
    if (controller && !config.signal) {
      config.signal = controller.signal;
    }
    const timeoutId = controller ? setTimeout(() => controller.abort(), 15000) : null;

    try {
      const response = await fetch(`${this.getBaseUrl()}${endpoint}`, config);

      // Handle CSV or file downloads
      const contentType = response.headers.get("content-type");
      if (contentType && contentType.includes("text/csv")) {
        const text = await response.text();
        return { success: true, isBlob: true, data: text };
      }

      const result = await response.json();

      if (!response.ok) {
        // If unauthorized and not on public authentication pages, redirect to login
        const path = window.location.pathname;
        const isPublicAuthPage = path.includes("login.html") ||
                                 path.includes("signup.html") ||
                                 path.includes("forgot-password.html") ||
                                 path.includes("index.html") ||
                                 path === "/" ||
                                 path === "" ||
                                 path.endsWith("/");

        if (response.status === 401 && !isPublicAuthPage) {
          if (result && result.loggedOut === true) {
            if (window.Auth && typeof window.Auth.clearSensitiveState === "function") {
              window.Auth.clearSensitiveState();
            } else {
              sessionStorage.removeItem("ATM_SESSION_TOKEN");
              sessionStorage.removeItem("PENDING_VERIFY_EMAIL");
            }
            sessionStorage.setItem(
              "AUTH_LOGOUT_REASON",
              result.error || "Maximum incorrect PIN attempts reached. For your security, you have been logged out."
            );
          } else if (!(result && result.pinError === true)) {
            if (window.Auth && typeof window.Auth.clearSensitiveState === "function") {
              window.Auth.clearSensitiveState();
            } else {
              sessionStorage.removeItem("ATM_SESSION_TOKEN");
              sessionStorage.removeItem("PENDING_VERIFY_EMAIL");
            }
            window.location.href = "login.html?expired=true";
          }
        }
        const error = new Error(result.error || `HTTP Error ${response.status}`);
        error.status = response.status;
        error.details = result;
        throw error;
      }

      return result;
    } catch (err) {
      if (err.name === "AbortError") {
        throw new Error("Request timed out while waiting for the VaultX Java Server.");
      }
      if (!err.status) {
        console.error("Network or connection failure to Java backend:", err);
        throw new Error("Unable to reach ATM Java Server. Please ensure the backend is running on port 8080 (http://localhost:8080).");
      }
      throw err;
    } finally {
      if (timeoutId) clearTimeout(timeoutId);
    }
  },

  // Authentication API calls
  auth: {
    /**
     * Modern Web Login (Email + Password) or ATM Terminal Login (Account Number + PIN)
     */
    async login(credentials) {
      // Support legacy login(accountNumber, pin) parameter signature
      let payload = {};
      if (typeof credentials === "string") {
        payload = { accountNumber: arguments[0], pin: arguments[1] };
      } else {
        payload = credentials;
      }

      const result = await API.request("/auth/login", {
        method: "POST",
        body: payload
      });
      if (result && result.data && result.data.sessionId) {
        sessionStorage.setItem("ATM_SESSION_TOKEN", result.data.sessionId);
      }
      return result;
    },

    async signup(fullName, email, phoneOrPassword, passwordOrConfirm, confirmPasswordOpt) {
      let phone = null;
      let password = null;
      let confirmPassword = null;
      if (confirmPasswordOpt !== undefined) {
        phone = phoneOrPassword;
        password = passwordOrConfirm;
        confirmPassword = confirmPasswordOpt;
      } else {
        password = phoneOrPassword;
        confirmPassword = passwordOrConfirm;
      }
      return API.request("/auth/signup", {
        method: "POST",
        body: { fullName, email, phone, password, confirmPassword }
      });
    },

    async verifyEmail(email, otp, pin) {
      const result = await API.request("/auth/verify-email", {
        method: "POST",
        body: { email, otp, pin }
      });
      if (result && result.data && result.data.sessionId) {
        sessionStorage.setItem("ATM_SESSION_TOKEN", result.data.sessionId);
      }
      return result;
    },

    async resendOtp(email, purpose = "REGISTRATION") {
      return API.request("/auth/resend-otp", {
        method: "POST",
        body: { email, purpose }
      });
    },

    async forgotPassword(email) {
      return API.request("/auth/forgot-password", {
        method: "POST",
        body: { email }
      });
    },

    async verifyResetOtp(email, otp) {
      return API.request("/auth/verify-reset-otp", {
        method: "POST",
        body: { email, otp }
      });
    },

    async resetPassword(email, otp, newPassword, confirmPassword) {
      return API.request("/auth/reset-password", {
        method: "POST",
        body: { email, otp, newPassword, confirmPassword }
      });
    },

    async setPin(pin) {
      return API.request("/auth/set-pin", {
        method: "POST",
        body: { pin }
      });
    },

    async logout() {
      try {
        await API.request("/auth/logout", {
          method: "POST"
        });
      } finally {
        sessionStorage.removeItem("ATM_SESSION_TOKEN");
        sessionStorage.removeItem("PENDING_VERIFY_EMAIL");
      }
    },

    async checkSession() {
      return API.request("/auth/session", {
        method: "GET"
      });
    }
  },

  // User Profile & Security API calls
  user: {
    async getProfile() {
      return API.request("/user/profile", {
        method: "GET"
      });
    },

    async updateProfile(fullName, phone, address) {
      return API.request("/user/profile", {
        method: "PUT",
        body: { fullName, phone, address }
      });
    },

    async changePassword(currentPassword, newPassword, confirmPassword) {
      return API.request("/user/change-password", {
        method: "POST",
        body: { currentPassword, newPassword, confirmPassword }
      });
    },

    async changePin(currentPin, newPin, confirmPin) {
      return API.request("/user/change-pin", {
        method: "POST",
        body: { currentPin, newPin, confirmPin }
      });
    },

    async getSecurity() {
      return API.request("/user/security", {
        method: "GET"
      });
    },

    async logoutAll() {
      try {
        return await API.request("/user/logout-all", {
          method: "POST"
        });
      } finally {
        sessionStorage.removeItem("ATM_SESSION_TOKEN");
        sessionStorage.removeItem("PENDING_VERIFY_EMAIL");
      }
    },

    async requestEmailChange(newEmail) {
      return API.request("/user/request-email-change", {
        method: "POST",
        body: { newEmail }
      });
    },

    async verifyEmailChange(newEmail, otp) {
      return API.request("/user/verify-email-change", {
        method: "POST",
        body: { newEmail, otp }
      });
    },

    async updateSmsPreferences(preferences) {
      return API.request("/user/sms-preferences", {
        method: "PUT",
        body: preferences
      });
    },

    async requestPhoneUpdate(phone) {
      return API.request("/user/request-phone-update", {
        method: "POST",
        body: { phone }
      });
    },

    async verifyPhoneUpdate(phone, otp) {
      return API.request("/user/verify-phone-update", {
        method: "POST",
        body: { phone, otp }
      });
    },

    async getSmsNotifications() {
      return API.request("/user/sms-notifications", {
        method: "GET"
      });
    }
  },

  // Account Security Center API calls
  security: {
    async getOverview() {
      return API.request("/security/overview", { method: "GET" });
    },
    async getLoginActivity(limit = 20, offset = 0) {
      return API.request(`/security/login-activity?limit=${limit}&offset=${offset}`, { method: "GET" });
    },
    async getFailedAttempts() {
      return API.request("/security/failed-attempts", { method: "GET" });
    },
    async getPinAttempts() {
      return API.request("/security/pin-attempts", { method: "GET" });
    },
    async getSessions() {
      return API.request("/security/sessions", { method: "GET" });
    },
    async getEvents(limit = 20) {
      return API.request(`/security/events?limit=${limit}`, { method: "GET" });
    },
    async revokeSession(publicId) {
      return API.request("/security/revoke-session", {
        method: "POST",
        body: { publicId }
      });
    },
    async logoutOthers() {
      return API.request("/security/logout-others", { method: "POST" });
    },
    async logoutAll() {
      try {
        return await API.request("/security/logout-all", { method: "POST" });
      } finally {
        sessionStorage.removeItem("ATM_SESSION_TOKEN");
        sessionStorage.removeItem("PENDING_VERIFY_EMAIL");
      }
    }
  },

  // Account Operations API calls
  account: {
    async getBalance() {
      return API.request("/account/balance", {
        method: "GET"
      });
    },

    async deposit(amount, pin, idempotencyKey) {
      return API.request("/account/deposit", {
        method: "POST",
        body: { amount, pin, idempotencyKey }
      });
    },

    async withdraw(amount, pin, idempotencyKey) {
      return API.request("/account/withdraw", {
        method: "POST",
        body: { amount, pin, idempotencyKey }
      });
    }
  },

  // Transactions API calls
  transactions: {
    async list(type = "ALL") {
      const query = type && type !== "ALL" ? `?type=${encodeURIComponent(type)}` : "";
      return API.request(`/transactions${query}`, {
        method: "GET"
      });
    },

    async getSummary() {
      return API.request("/transactions/summary", {
        method: "GET"
      });
    },

    async downloadCsv(type = "ALL") {
      const token = sessionStorage.getItem("ATM_SESSION_TOKEN");
      const headers = {};
      if (token) {
        headers["Authorization"] = `Bearer ${token}`;
      }
      const query = type && type !== "ALL" ? `?type=${encodeURIComponent(type)}` : "";
      const controller = typeof AbortController !== "undefined" ? new AbortController() : null;
      const timeoutId = controller ? setTimeout(() => controller.abort(), 15000) : null;

      try {
        const response = await fetch(`${API.getBaseUrl()}/transactions/export${query}`, {
          method: "GET",
          headers,
          credentials: "include",
          signal: controller ? controller.signal : undefined
        });

        if (response.status === 401) {
          if (window.Auth && typeof window.Auth.clearSensitiveState === "function") {
            window.Auth.clearSensitiveState();
          }
          window.location.href = "login.html?expired=true";
          throw new Error("Session expired. Please login again.");
        }

        if (!response.ok) {
          let errMsg = "Failed to export CSV from server.";
          try {
            const errJson = await response.json();
            if (errJson && errJson.error) errMsg = errJson.error;
          } catch {}
          throw new Error(errMsg);
        }

        const csvText = await response.text();
        const disposition = response.headers.get("content-disposition") || "";
        const match = disposition.match(/filename="?([^"]+)"?/i);
        const filename = match && match[1]
          ? match[1].trim()
          : `vaultx_transactions_${new Date().toISOString().slice(0, 10)}.csv`;

        return { csvText, filename };
      } catch (err) {
        if (err.name === "AbortError") {
          throw new Error("CSV export timed out. Please try again.");
        }
        throw err;
      } finally {
        if (timeoutId) clearTimeout(timeoutId);
      }
    }
  },

  // Money Transfers API calls
  transfers: {
    async validateRecipient(recipientAccountNumber) {
      return API.request("/transfers/validate-recipient", {
        method: "POST",
        body: { recipientAccountNumber }
      });
    },

    async requestOtp({ amount, recipientAccountNumber }) {
      return API.request("/transfers/request-otp", {
        method: "POST",
        body: { amount, recipientAccountNumber }
      });
    },

    async executeTransfer({ recipientAccountNumber, amount, pin, note, idempotencyKey, otp }) {
      return API.request("/transfers", {
        method: "POST",
        body: { recipientAccountNumber, amount, pin, note, idempotencyKey, otp }
      });
    },

    async getHistory() {
      return API.request("/transfers/history", {
        method: "GET"
      });
    },

    async getByReference(referenceNumber) {
      return API.request(`/transfers/${encodeURIComponent(referenceNumber)}`, {
        method: "GET"
      });
    }
  },

  // Digital ATM Receipts API calls
  receipts: {
    async getByReference(referenceNumber) {
      return API.request(`/receipts/${encodeURIComponent(referenceNumber)}`, {
        method: "GET"
      });
    },

    async getRecent() {
      return API.request("/receipts", {
        method: "GET"
      });
    }
  },

  // Currency Exchange Rates and User Preference API
  currency: {
    async getRates() {
      return API.request("/currency/rates", {
        method: "GET"
      });
    },

    async getPreference() {
      return API.request("/currency/preference", {
        method: "GET"
      });
    },

    async setPreference(currencyCode) {
      return API.request("/currency/preference", {
        method: "POST",
        body: { currency: currencyCode }
      });
    }
  }
};

// Global authentication & session helpers accessible across pages
window.Auth = window.Auth || {
  getCurrentUser() {
    const token = sessionStorage.getItem("ATM_SESSION_TOKEN");
    return token ? { token } : null;
  },
  clearSensitiveState() {
    sessionStorage.removeItem("ATM_SESSION_TOKEN");
    sessionStorage.removeItem("PENDING_VERIFY_EMAIL");
    sessionStorage.removeItem("REGISTERED_EMAIL");
  },
  handlePinLockoutRedirect(message, delayMs = 1800) {
    this.clearSensitiveState();
    sessionStorage.setItem(
      "AUTH_LOGOUT_REASON",
      message || "Maximum incorrect PIN attempts reached. For your security, you have been logged out."
    );
    setTimeout(() => {
      window.location.href = "login.html?reason=pin_lockout";
    }, delayMs);
  }
};

window.handleLogout = window.handleLogout || async function() {
  try {
    if (typeof API !== "undefined" && API.auth && API.auth.logout) {
      await API.auth.logout();
    }
  } catch (e) {
    console.warn("Logout request failed:", e);
  }
  sessionStorage.clear();
  window.location.href = "login.html";
};

// Check if page was loaded via file:// protocol and show helpful prompt
document.addEventListener("DOMContentLoaded", () => {
  if (window.location.protocol === "file:") {
    const banner = document.createElement("div");
    banner.style.cssText = `
      background: var(--bg-secondary);
      color: var(--text-primary);
      padding: 10px 20px;
      text-align: center;
      font-size: 0.88rem;
      font-weight: 500;
      position: sticky;
      top: 0;
      z-index: 10000;
      border-bottom: 1px solid var(--border-color);
      display: flex;
      align-items: center;
      justify-content: center;
      gap: 12px;
    `;
    banner.innerHTML = `
      <span>⚠️ <strong>Local file protocol detected:</strong> For full banking functionality, please access <strong><a href="http://localhost:8080" style="color: var(--accent); text-decoration: underline;">http://localhost:8080</a></strong></span>
      <a href="http://localhost:8080" style="background: var(--accent); color: var(--button-text); padding: 4px 12px; border-radius: 4px; text-decoration: none; font-weight: 600; font-size: 0.8rem;">Open Portal</a>
    `;
    document.body.prepend(banner);
  }
});
