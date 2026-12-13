/**
 * VaultX ATM Simulation System - Account Security Center Controller (security.js)
 * Course: Programming in Java (25CSE0202)
 * Manages Security Overview Metrics, Active Sessions, Login History,
 * Failed Attempts Rate Limiting, Credential Updates, and Audit Logging.
 */

document.addEventListener("DOMContentLoaded", async () => {
  // Check if session token exists
  const token = sessionStorage.getItem("ATM_SESSION_TOKEN");

  // State variables
  let activityOffset = 0;
  const activityLimit = 10;
  let targetRevokePublicId = null;

  // DOM Elements - Overview
  const metricAccountStatus = document.getElementById("metric-account-status");
  const metricAccountStatusSub = document.getElementById("metric-account-status-sub");
  const heroStatusPill = document.getElementById("hero-status-pill");
  const heroStatusText = document.getElementById("hero-status-text");
  const metricEmailStatus = document.getElementById("metric-email-status");
  const metricEmailAddress = document.getElementById("metric-email-address");
  const registeredEmailText = document.getElementById("registered-email-text");
  const registeredEmailBadge = document.getElementById("registered-email-badge");
  const metricLastLoginTime = document.getElementById("metric-last-login-time");
  const metricLastLoginDevice = document.getElementById("metric-last-login-device");
  const metricActiveSessions = document.getElementById("metric-active-sessions");
  const metricFailedAttempts = document.getElementById("metric-failed-attempts");
  const metricLastFailedSub = document.getElementById("metric-last-failed-sub");
  const consecutiveFailuresCount = document.getElementById("consecutive-failures-count");
  const lockoutStatusBadge = document.getElementById("lockout-status-badge");
  const lastFailedDetail = document.getElementById("last-failed-detail");

  // DOM Elements - Sessions
  const sessionsContainer = document.getElementById("sessions-container");
  const logoutOthersBtn = document.getElementById("logout-others-btn");
  const logoutAllBtn = document.getElementById("logout-all-btn");
  const logoutAllModal = document.getElementById("logout-all-modal");
  const cancelLogoutAllBtn = document.getElementById("cancel-logout-all-btn");
  const confirmLogoutAllBtn = document.getElementById("confirm-logout-all-btn");
  const revokeModal = document.getElementById("revoke-session-modal");
  const cancelRevokeBtn = document.getElementById("cancel-revoke-btn");
  const confirmRevokeBtn = document.getElementById("confirm-revoke-btn");

  // DOM Elements - Login Activity
  const loginActivityTbody = document.getElementById("login-activity-tbody");
  const refreshActivityBtn = document.getElementById("refresh-activity-btn");
  const activityPagination = document.getElementById("activity-pagination");
  const activityPageInfo = document.getElementById("activity-page-info");
  const prevActivityBtn = document.getElementById("prev-activity-btn");
  const nextActivityBtn = document.getElementById("next-activity-btn");

  // DOM Elements - Audit Log
  const eventsContainer = document.getElementById("security-events-container");
  const refreshEventsBtn = document.getElementById("refresh-events-btn");

  // DOM Elements - Password Form
  const passwordForm = document.getElementById("change-password-form");
  const currentPasswordInput = document.getElementById("current-password");
  const newPasswordInput = document.getElementById("new-password");
  const confirmPasswordInput = document.getElementById("confirm-password");
  const strengthBar = document.getElementById("password-strength-bar");
  const strengthLabel = document.getElementById("strength-label");
  const passwordAlert = document.getElementById("password-change-alert");

  // DOM Elements - PIN Form
  const pinForm = document.getElementById("change-pin-form");
  const currentPinInput = document.getElementById("current-pin");
  const newPinInput = document.getElementById("new-pin");
  const confirmPinInput = document.getElementById("confirm-pin");
  const cancelPinBtn = document.getElementById("cancel-pin-btn");
  const pinAlert = document.getElementById("pin-change-alert");
  const pinAttemptsIndicator = document.getElementById("pin-attempts-indicator");

  // Standard Header Logout
  const logoutBtn = document.getElementById("logout-btn");
  if (logoutBtn) {
    logoutBtn.addEventListener("click", (e) => {
      e.preventDefault();
      handleLogout();
    });
  }

  // Eye Toggles for All Password & PIN Inputs
  document.querySelectorAll(".sec-eye-toggle").forEach(btn => {
    btn.addEventListener("click", () => {
      const targetId = btn.getAttribute("data-target");
      const targetInput = document.getElementById(targetId);
      if (!targetInput) return;
      const isPassword = targetInput.type === "password";
      targetInput.type = isPassword ? "text" : "password";
      btn.innerHTML = isPassword
        ? `<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M17.94 17.94A10.07 10.07 0 0 1 12 20c-7 0-11-8-11-8a18.45 18.45 0 0 1 5.06-5.94M9.9 4.24A9.12 9.12 0 0 1 12 4c7 0 11 8 11 8a18.5 18.5 0 0 1-2.16 3.19m-6.72-1.07a3 3 0 1 1-4.24-4.24"></path><line x1="1" y1="1" x2="23" y2="23"></line></svg>`
        : `<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M1 12s4-8 11-8 11 8 11 8-4 8-11 8-11-8-11-8z"></path><circle cx="12" cy="12" r="3"></circle></svg>`;
    });
  });

  // Filter numeric input for ATM PIN fields
  [currentPinInput, newPinInput, confirmPinInput].forEach(inp => {
    if (inp) {
      inp.addEventListener("input", () => {
        inp.value = inp.value.replace(/\D/g, "");
        hidePinAlert();
      });
    }
  });

  // Password Strength Meter
  if (newPasswordInput && strengthBar && strengthLabel) {
    newPasswordInput.addEventListener("input", () => {
      const val = newPasswordInput.value;
      if (!val) {
        strengthBar.style.width = "0%";
        strengthLabel.textContent = "Strength: -";
        return;
      }
      let score = 0;
      if (val.length >= 8) score += 25;
      if (/[A-Z]/.test(val)) score += 25;
      if (/[0-9]/.test(val)) score += 25;
      if (/[!@#$%^&*()_+\-=\[\]{};':"\\|,.<>\/?]/.test(val)) score += 25;

      strengthBar.style.width = `${score}%`;
      if (score <= 25) {
        strengthBar.style.backgroundColor = "var(--danger)";
        strengthLabel.textContent = "Strength: Weak";
      } else if (score <= 50) {
        strengthBar.style.backgroundColor = "#E5A93B";
        strengthLabel.textContent = "Strength: Fair";
      } else if (score <= 75) {
        strengthBar.style.backgroundColor = "#84CC16";
        strengthLabel.textContent = "Strength: Good";
      } else {
        strengthBar.style.backgroundColor = "var(--success)";
        strengthLabel.textContent = "Strength: Strong";
      }
    });
  }

  // Initial Load of all sections
  await loadSecurityOverview();
  await loadActiveSessions();
  await loadLoginActivity();
  await loadSecurityEvents();
  await syncSecurityPinAttemptStatus();

  async function syncSecurityPinAttemptStatus() {
    try {
      const res = await API.security.getPinAttempts();
      if (res && res.data) {
        const failed = Number(res.data.failedAttempts || 0);
        const remaining = Number(res.data.remainingAttempts ?? 3);
        const max = Number(res.data.maxAttempts || 3);
        updateSecurityPinIndicator(failed, remaining, max);
        if (failed > 0 && remaining > 0) {
          const remText = remaining === 1 ? "1 attempt remaining" : `${remaining} attempts remaining`;
          showPinAlert("danger", `Warning: Incorrect ATM PIN previously entered. ${remText} before automatic logout.`);
        }
      }
    } catch (e) {
      // Handled by API interceptor on 401
    }
  }

  function updateSecurityPinIndicator(failedAttempts, remainingAttempts, maxAttempts = 3) {
    if (!pinAttemptsIndicator) return;
    if (remainingAttempts <= 0) {
      pinAttemptsIndicator.textContent = "0 of " + maxAttempts + " attempts remaining (Logged Out)";
      pinAttemptsIndicator.style.color = "var(--danger)";
      return;
    }
    const text = remainingAttempts === 1
      ? `1 of ${maxAttempts} attempt remaining`
      : `${remainingAttempts} of ${maxAttempts} attempts remaining`;
    pinAttemptsIndicator.textContent = text;
    if (failedAttempts === 0) {
      pinAttemptsIndicator.style.color = "var(--text-secondary)";
    } else if (remainingAttempts === 1) {
      pinAttemptsIndicator.style.color = "var(--danger)";
    } else {
      pinAttemptsIndicator.style.color = "var(--accent)";
    }
  }

  // =========================================================================
  // 1. SECURITY OVERVIEW LOADER
  // =========================================================================
  async function loadSecurityOverview() {
    try {
      const res = await API.security.getOverview();
      if (res && res.data) {
        const d = res.data;

        // Card 1: Account Status
        const isLocked = d.locked || d.accountStatus === "LOCKED";
        if (metricAccountStatus) {
          metricAccountStatus.textContent = isLocked ? "Locked" : (d.accountStatus || "Active");
          metricAccountStatus.className = `status-badge ${isLocked ? "status-locked" : "status-active"}`;
        }
        if (metricAccountStatusSub) {
          metricAccountStatusSub.textContent = isLocked ? "Temporary lockout triggered" : "3-Strikes Protected";
        }
        if (heroStatusPill) {
          heroStatusPill.className = `badge-pill ${isLocked ? "badge-withdrawal" : "badge-deposit"}`;
        }
        if (heroStatusText) {
          heroStatusText.textContent = `Account: ${isLocked ? "Temporarily Locked" : "Active & Healthy"}`;
        }

        // Card 2: Email Verification
        if (metricEmailStatus) {
          metricEmailStatus.textContent = d.emailVerified ? "Verified" : "Not Verified";
          metricEmailStatus.className = `status-badge ${d.emailVerified ? "status-verified" : "status-unverified"}`;
        }
        if (metricEmailAddress) {
          metricEmailAddress.textContent = d.email || "Registered Email";
        }
        if (registeredEmailText) {
          registeredEmailText.textContent = d.email || "Registered Email";
        }
        if (registeredEmailBadge) {
          registeredEmailBadge.textContent = d.emailVerified ? "Verified" : "Action Needed";
          registeredEmailBadge.className = `badge-pill ${d.emailVerified ? "badge-deposit" : "badge-withdrawal"}`;
        }

        // Card 3: Last Successful Login
        if (metricLastLoginTime) {
          metricLastLoginTime.textContent = d.lastLoginTime || "Current Session";
        }
        if (metricLastLoginDevice) {
          metricLastLoginDevice.textContent = d.lastLoginDevice || "This Browser";
        }

        // Card 4: Active Sessions Count
        if (metricActiveSessions) {
          metricActiveSessions.textContent = d.activeSessionCount || 1;
        }

        // Card 5: Failed Login Attempts in 30 Days
        if (metricFailedAttempts) {
          metricFailedAttempts.textContent = d.failedLoginAttempts30Days || 0;
        }
        if (metricLastFailedSub) {
          metricLastFailedSub.textContent = d.lastFailedAttemptTime ? `Last: ${d.lastFailedAttemptTime}` : "No recent failures";
        }

        // Section 4: Lockout details
        if (consecutiveFailuresCount) {
          consecutiveFailuresCount.textContent = `${d.recentFailedAttempts || 0} of 3`;
        }
        if (lockoutStatusBadge) {
          lockoutStatusBadge.textContent = isLocked ? "Locked" : "Normal";
          lockoutStatusBadge.className = `badge-pill ${isLocked ? "badge-withdrawal" : "badge-deposit"}`;
        }
        if (lastFailedDetail) {
          lastFailedDetail.textContent = d.lastFailedAttemptTime || "None recorded";
        }
      }
    } catch (err) {
      console.warn("Notice loading security overview:", err.message);
    }
  }

  // =========================================================================
  // 2. ACTIVE SESSIONS LOADER & MANAGEMENT
  // =========================================================================
  async function loadActiveSessions() {
    if (!sessionsContainer) return;
    try {
      const res = await API.security.getSessions();
      const sessions = (res && res.data && res.data.sessions) ? res.data.sessions : [];

      if (sessions.length === 0) {
        sessionsContainer.innerHTML = `
          <div class="sec-empty-cell" style="padding: 24px; text-align: center;">
            No active sessions found.
          </div>
        `;
        return;
      }

      sessionsContainer.innerHTML = sessions.map(s => {
        const isCurrent = s.currentSession;
        const iconSvg = getDeviceSvgIcon(s.deviceInfo);
        const createdDate = s.createdAt ? formatDateStr(s.createdAt) : "Recently";
        const lastActive = s.lastActivityAt ? formatDateStr(s.lastActivityAt) : "Active now";

        return `
          <div class="session-item ${isCurrent ? 'current-session' : ''}">
            <div class="session-left">
              <div class="session-device-icon">
                ${iconSvg}
              </div>
              <div class="session-info">
                <div class="session-device-title">
                  <span>${escapeHtml(s.deviceInfo || "Web Browser")}</span>
                  ${isCurrent ? '<span class="session-badge-current">This Device</span>' : ''}
                </div>
                <div class="session-meta-line">
                  <span>IP: ${escapeHtml(s.ipAddress || "127.0.0.1")}</span>
                  <span>&bull;</span>
                  <span>Created: ${createdDate}</span>
                  <span>&bull;</span>
                  <span>Last active: ${lastActive}</span>
                </div>
              </div>
            </div>
            <div class="session-actions">
              ${isCurrent ? `
                <span class="badge-pill badge-deposit" style="font-size: 0.8rem; padding: 4px 10px;">Active Now</span>
              ` : `
                <button type="button" class="btn btn-secondary btn-sm revoke-btn" data-public-id="${s.publicId}" data-device="${escapeHtml(s.deviceInfo || 'Device')}">
                  <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M18 6L6 18M6 6l12 12"></path></svg>
                  <span>Log Out</span>
                </button>
              `}
            </div>
          </div>
        `;
      }).join("");

      // Bind individual revoke buttons
      sessionsContainer.querySelectorAll(".revoke-btn").forEach(btn => {
        btn.addEventListener("click", () => {
          targetRevokePublicId = btn.getAttribute("data-public-id");
          const dev = btn.getAttribute("data-device");
          const sub = document.getElementById("revoke-modal-device-sub");
          if (sub) sub.textContent = `Target device: ${dev}`;
          if (revokeModal) revokeModal.style.display = "flex";
        });
      });

    } catch (err) {
      console.warn("Notice loading sessions:", err.message);
      sessionsContainer.innerHTML = `
        <div class="sec-alert danger">
          Failed to load active sessions: ${escapeHtml(err.message)}
        </div>
      `;
    }
  }

  // =========================================================================
  // 3. RECENT LOGIN ACTIVITY LOADER
  // =========================================================================
  async function loadLoginActivity() {
    if (!loginActivityTbody) return;
    try {
      const res = await API.security.getLoginActivity(activityLimit, activityOffset);
      const activities = (res && res.data && res.data.activities) ? res.data.activities : [];

      if (activities.length === 0) {
        loginActivityTbody.innerHTML = `
          <tr>
            <td colspan="5" class="sec-empty-cell">
              No recent login activity recorded.
            </td>
          </tr>
        `;
        if (activityPagination) activityPagination.style.display = "none";
        return;
      }

      loginActivityTbody.innerHTML = activities.map(a => {
        const timeStr = a.eventTime ? formatDateStr(a.eventTime) : "Recent";
        const dev = a.browserInfo ? `${a.browserInfo} on ${a.deviceInfo || "Device"}` : (a.deviceInfo || "Web Browser");
        const ip = a.ipAddress || "127.0.0.1";
        const outcome = a.outcome || "SUCCESSFUL";

        let badgeClass = "status-active";
        let outcomeLabel = "Successful";
        if (outcome.includes("FAILED") || outcome.includes("INVALID")) {
          badgeClass = "status-locked";
          outcomeLabel = "Failed Attempt";
        } else if (outcome.includes("LOCKED") || outcome.includes("BLOCKED")) {
          badgeClass = "status-warn";
          outcomeLabel = "Temporarily Blocked";
        }

        return `
          <tr>
            <td style="font-weight: 500;">${timeStr}</td>
            <td>
              <div style="display: flex; align-items: center; gap: 8px;">
                <svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" style="opacity: 0.7;"><rect x="2" y="3" width="20" height="14" rx="2" ry="2"></rect><line x1="8" y1="21" x2="16" y2="21"></line><line x1="12" y1="17" x2="12" y2="21"></line></svg>
                <span>${escapeHtml(dev)}</span>
              </div>
            </td>
            <td><code style="font-size: 0.8rem; opacity: 0.85;">${escapeHtml(ip)}</code></td>
            <td>
              <span class="status-badge ${badgeClass}">${outcomeLabel}</span>
            </td>
            <td style="color: var(--text-secondary); font-size: 0.82rem;">
              ${escapeHtml(a.eventType || "LOGIN")}
            </td>
          </tr>
        `;
      }).join("");

      // Pagination visibility
      if (activityPagination) {
        activityPagination.style.display = "flex";
        if (activityPageInfo) {
          activityPageInfo.textContent = `Showing ${activityOffset + 1} - ${activityOffset + activities.length}`;
        }
        if (prevActivityBtn) prevActivityBtn.disabled = activityOffset === 0;
        if (nextActivityBtn) nextActivityBtn.disabled = activities.length < activityLimit;
      }

    } catch (err) {
      console.warn("Notice loading login activity:", err.message);
      loginActivityTbody.innerHTML = `
        <tr>
          <td colspan="5" class="sec-empty-cell" style="color: var(--danger);">
            Unable to load login history: ${escapeHtml(err.message)}
          </td>
        </tr>
      `;
    }
  }

  // Refresh & Pagination Events
  if (refreshActivityBtn) {
    refreshActivityBtn.addEventListener("click", () => {
      activityOffset = 0;
      loadLoginActivity();
    });
  }

  if (prevActivityBtn) {
    prevActivityBtn.addEventListener("click", () => {
      if (activityOffset >= activityLimit) {
        activityOffset -= activityLimit;
        loadLoginActivity();
      }
    });
  }

  if (nextActivityBtn) {
    nextActivityBtn.addEventListener("click", () => {
      activityOffset += activityLimit;
      loadLoginActivity();
    });
  }

  // =========================================================================
  // 4. SECURITY AUDIT LOG LOADER
  // =========================================================================
  async function loadSecurityEvents() {
    if (!eventsContainer) return;
    try {
      const res = await API.security.getEvents(15);
      const events = (res && res.data && res.data.events) ? res.data.events : [];

      if (events.length === 0) {
        eventsContainer.innerHTML = `
          <div class="sec-empty-cell" style="padding: 24px; text-align: center;">
            No security audit records logged yet.
          </div>
        `;
        return;
      }

      eventsContainer.innerHTML = events.map(ev => {
        const timeStr = ev.createdAt ? formatDateStr(ev.createdAt) : "Recently";
        const iconSvg = getEventSvgIcon(ev.eventType);

        return `
          <div class="event-item">
            <div class="event-left">
              <div class="event-icon-box">
                ${iconSvg}
              </div>
              <div>
                <div class="event-title">${formatEventType(ev.eventType)}</div>
                <div class="event-desc">${escapeHtml(ev.eventDescription || "")}</div>
              </div>
            </div>
            <div class="event-right">
              <span class="event-time">${timeStr}</span>
              <span class="event-device">${escapeHtml(ev.deviceInfo || "Security Center")}</span>
            </div>
          </div>
        `;
      }).join("");

    } catch (err) {
      console.warn("Notice loading security events:", err.message);
      eventsContainer.innerHTML = `
        <div class="sec-alert danger">
          Failed to load security audit events.
        </div>
      `;
    }
  }

  if (refreshEventsBtn) {
    refreshEventsBtn.addEventListener("click", () => {
      loadSecurityEvents();
    });
  }

  // =========================================================================
  // 5. SESSION REVOCATION & REMOTE LOGOUT ACTIONS
  // =========================================================================

  // Log Out Other Sessions
  if (logoutOthersBtn) {
    logoutOthersBtn.addEventListener("click", async () => {
      if (!confirm("Are you sure you want to log out from all other devices? Your current session will remain active.")) {
        return;
      }
      try {
        logoutOthersBtn.disabled = true;
        logoutOthersBtn.textContent = "Logging out...";
        await API.security.logoutOthers();
        Validation.showToast("Successfully logged out from all other devices.", "success");
        await loadSecurityOverview();
        await loadActiveSessions();
        await loadSecurityEvents();
      } catch (err) {
        Validation.showToast(`Failed to log out other devices: ${err.message}`, "error");
      } finally {
        logoutOthersBtn.disabled = false;
        logoutOthersBtn.innerHTML = `
          <svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M18 6L6 18M6 6l12 12"></path></svg>
          <span>Log Out Other Sessions</span>
        `;
      }
    });
  }

  // Single Session Revocation Modal
  if (cancelRevokeBtn && revokeModal) {
    cancelRevokeBtn.addEventListener("click", () => {
      revokeModal.style.display = "none";
      targetRevokePublicId = null;
    });
  }

  if (confirmRevokeBtn && revokeModal) {
    confirmRevokeBtn.addEventListener("click", async () => {
      if (!targetRevokePublicId) return;
      try {
        confirmRevokeBtn.disabled = true;
        confirmRevokeBtn.textContent = "Revoking...";
        const res = await API.security.revokeSession(targetRevokePublicId);
        revokeModal.style.display = "none";
        targetRevokePublicId = null;

        if (res && res.data && res.data.revokedCurrent) {
          Validation.showToast("Current session revoked. Redirecting...", "info");
          setTimeout(() => { window.location.href = "login.html"; }, 1000);
          return;
        }

        Validation.showToast("Session successfully revoked.", "success");
        await loadSecurityOverview();
        await loadActiveSessions();
        await loadSecurityEvents();
      } catch (err) {
        Validation.showToast(`Revocation failed: ${err.message}`, "error");
      } finally {
        confirmRevokeBtn.disabled = false;
        confirmRevokeBtn.textContent = "Revoke Session";
      }
    });
  }

  // Log Out From All Devices Modal
  if (logoutAllBtn && logoutAllModal) {
    logoutAllBtn.addEventListener("click", () => {
      logoutAllModal.style.display = "flex";
    });
  }

  if (cancelLogoutAllBtn && logoutAllModal) {
    cancelLogoutAllBtn.addEventListener("click", () => {
      logoutAllModal.style.display = "none";
    });
  }

  if (confirmLogoutAllBtn && logoutAllModal) {
    confirmLogoutAllBtn.addEventListener("click", async () => {
      try {
        confirmLogoutAllBtn.disabled = true;
        confirmLogoutAllBtn.textContent = "Terminating...";
        await API.security.logoutAll();
        logoutAllModal.style.display = "none";
        Validation.showToast("Logged out from all devices. Redirecting...", "info");
        setTimeout(() => {
          window.location.href = "login.html";
        }, 1200);
      } catch (err) {
        Validation.showToast(`Logout failed: ${err.message}`, "error");
        confirmLogoutAllBtn.disabled = false;
        confirmLogoutAllBtn.textContent = "Yes, Log Out All Devices";
      }
    });
  }

  // =========================================================================
  // 6. PASSWORD UPDATE FORM HANDLER
  // =========================================================================
  if (passwordForm) {
    passwordForm.addEventListener("submit", async (e) => {
      e.preventDefault();
      const currentPassword = currentPasswordInput.value;
      const newPassword = newPasswordInput.value;
      const confirmPassword = confirmPasswordInput.value;

      if (!currentPassword) {
        showPasswordAlert("danger", "Current password is required.");
        return;
      }
      if (newPassword.length < 8) {
        showPasswordAlert("danger", "New password must be at least 8 characters long.");
        return;
      }
      if (newPassword !== confirmPassword) {
        showPasswordAlert("danger", "New password and confirm password do not match.");
        return;
      }
      if (currentPassword === newPassword) {
        showPasswordAlert("danger", "New password cannot be the same as your current password.");
        return;
      }

      const submitBtn = document.getElementById("submit-password-btn");
      try {
        if (submitBtn) {
          submitBtn.disabled = true;
          submitBtn.textContent = "Updating Password...";
        }
        await API.user.changePassword(currentPassword, newPassword, confirmPassword);
        showPasswordAlert("success", "Password updated successfully! Other sessions have been invalidated.");
        Validation.showToast("Login password successfully changed.", "success");
        passwordForm.reset();
        if (strengthBar) strengthBar.style.width = "0%";
        if (strengthLabel) strengthLabel.textContent = "Strength: -";

        await loadSecurityOverview();
        await loadActiveSessions();
        await loadSecurityEvents();
      } catch (err) {
        showPasswordAlert("danger", err.message || "Failed to update password.");
      } finally {
        if (submitBtn) {
          submitBtn.disabled = false;
          submitBtn.textContent = "Update Login Password";
        }
      }
    });
  }

  function showPasswordAlert(type, message) {
    if (!passwordAlert) return;
    passwordAlert.className = `sec-alert ${type}`;
    passwordAlert.innerHTML = `<span>${message}</span>`;
    passwordAlert.style.display = "flex";
  }

  // =========================================================================
  // 7. ATM PIN UPDATE FORM HANDLER
  // =========================================================================
  if (pinForm) {
    pinForm.addEventListener("submit", async (e) => {
      e.preventDefault();
      const currentPin = currentPinInput.value;
      const newPin = newPinInput.value;
      const confirmPin = confirmPinInput.value;

      if (!/^\d{4}$/.test(currentPin)) {
        showPinAlert("danger", "Current PIN must be exactly 4 numeric digits.");
        return;
      }
      if (!/^\d{4}$/.test(newPin)) {
        showPinAlert("danger", "New PIN must be exactly 4 numeric digits.");
        return;
      }
      if (newPin !== confirmPin) {
        showPinAlert("danger", "New PIN and confirmation PIN do not match.");
        return;
      }
      if (currentPin === newPin) {
        showPinAlert("danger", "New PIN cannot be the same as your current PIN.");
        return;
      }

      // Weak PIN rejection check
      const weakPins = ["0000", "1111", "2222", "3333", "4444", "5555", "6666", "7777", "8888", "9999", "1234", "4321", "1212", "6969"];
      if (weakPins.includes(newPin)) {
        showPinAlert("danger", "PIN is too simple or common. Please choose a more secure 4-digit code.");
        return;
      }

      const submitPinBtn = document.getElementById("submit-pin-btn");
      try {
        if (submitPinBtn) {
          submitPinBtn.disabled = true;
          submitPinBtn.textContent = "Updating PIN...";
        }
        await API.user.changePin(currentPin, newPin, confirmPin);
        showPinAlert("success", "ATM PIN updated successfully!");
        updateSecurityPinIndicator(0, 3, 3);
        Validation.showToast("ATM PIN successfully updated.", "success");
        pinForm.reset();
        await loadSecurityOverview();
        await loadSecurityEvents();
      } catch (err) {
        const details = err.details || {};
        if (details.loggedOut === true) {
          const lockoutMsg = err.message || "Maximum incorrect PIN attempts reached. For your security, you have been logged out.";
          updateSecurityPinIndicator(3, 0, 3);
          showPinAlert("danger", lockoutMsg);
          Validation.showToast(lockoutMsg, "error", 5000);

          if (currentPinInput) { currentPinInput.value = ""; currentPinInput.disabled = true; }
          if (newPinInput) newPinInput.disabled = true;
          if (confirmPinInput) confirmPinInput.disabled = true;
          if (cancelPinBtn) cancelPinBtn.disabled = true;
          if (submitPinBtn) {
            submitPinBtn.disabled = true;
            submitPinBtn.textContent = "Session Terminated";
          }

          if (window.Auth && typeof window.Auth.handlePinLockoutRedirect === "function") {
            window.Auth.handlePinLockoutRedirect(lockoutMsg, 1800);
          } else {
            sessionStorage.removeItem("ATM_SESSION_TOKEN");
            sessionStorage.setItem("AUTH_LOGOUT_REASON", lockoutMsg);
            setTimeout(() => { window.location.href = "login.html?reason=pin_lockout"; }, 1800);
          }
          return;
        }

        if (details.pinError === true) {
          const failed = Number(details.failedAttempts || 0);
          const remaining = Number(details.remainingAttempts ?? 0);
          const max = Number(details.maxAttempts || 3);
          updateSecurityPinIndicator(failed, remaining, max);
          if (currentPinInput) {
            currentPinInput.value = "";
            currentPinInput.focus();
          }
          await loadSecurityOverview();
          await loadSecurityEvents();
        }
        showPinAlert("danger", err.message || "Failed to update ATM PIN.");
      } finally {
        if (submitPinBtn && !submitPinBtn.textContent.includes("Session Terminated")) {
          submitPinBtn.disabled = false;
          submitPinBtn.textContent = "Update PIN";
        }
      }
    });
  }

  if (cancelPinBtn) {
    cancelPinBtn.addEventListener("click", () => {
      if (pinForm) pinForm.reset();
      hidePinAlert();
      Validation.showToast("PIN modification cancelled.", "info");
    });
  }

  function showPinAlert(type, message) {
    if (!pinAlert) return;
    pinAlert.className = `sec-alert ${type}`;
    pinAlert.innerHTML = `<span>${message}</span>`;
    pinAlert.style.display = "flex";
  }

  function hidePinAlert() {
    if (!pinAlert) return;
    pinAlert.style.display = "none";
    pinAlert.innerHTML = "";
  }

  // =========================================================================
  // 8. HELPER UTILITIES
  // =========================================================================
  function getDeviceSvgIcon(deviceInfo) {
    const d = (deviceInfo || "").toLowerCase();
    if (d.includes("iphone") || d.includes("android") || d.includes("mobile")) {
      return `<svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><rect x="5" y="2" width="14" height="20" rx="2" ry="2"></rect><line x1="12" y1="18" x2="12.01" y2="18"></line></svg>`;
    }
    if (d.includes("ipad") || d.includes("tablet")) {
      return `<svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><rect x="4" y="2" width="16" height="20" rx="2" ry="2"></rect><line x1="12" y1="18" x2="12.01" y2="18"></line></svg>`;
    }
    return `<svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><rect x="2" y="3" width="20" height="14" rx="2" ry="2"></rect><line x1="8" y1="21" x2="16" y2="21"></line><line x1="12" y1="17" x2="12" y2="21"></line></svg>`;
  }

  function getEventSvgIcon(eventType) {
    const t = (eventType || "").toUpperCase();
    if (t.includes("PASSWORD")) {
      return `<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><rect x="3" y="11" width="18" height="11" rx="2" ry="2"></rect><path d="M7 11V7a5 5 0 0 1 10 0v4"></path></svg>`;
    }
    if (t.includes("PIN")) {
      return `<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><rect x="2" y="4" width="20" height="16" rx="2"></rect><circle cx="8" cy="10" r="1"></circle><circle cx="12" cy="10" r="1"></circle><circle cx="16" cy="10" r="1"></circle></svg>`;
    }
    if (t.includes("REVOKED") || t.includes("LOGOUT")) {
      return `<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M18 6L6 18M6 6l12 12"></path></svg>`;
    }
    return `<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10z"></path></svg>`;
  }

  function formatEventType(type) {
    if (!type) return "Security Event";
    if (type === "ATM_PIN_VERIFIED") return "ATM PIN Verified";
    if (type === "ATM_PIN_FAILED") return "ATM PIN Failed";
    if (type === "ATM_PIN_LOCKOUT") return "ATM PIN Lockout";
    return type
      .replace(/_/g, " ")
      .toLowerCase()
      .replace(/\b\w/g, c => c.toUpperCase());
  }

  function formatDateStr(dateStr) {
    try {
      const d = new Date(dateStr);
      if (isNaN(d.getTime())) return dateStr;
      return d.toLocaleDateString("en-US", {
        month: "short",
        day: "numeric",
        year: "numeric",
        hour: "numeric",
        minute: "2-digit"
      });
    } catch {
      return dateStr;
    }
  }

  function escapeHtml(str) {
    if (!str) return "";
    return str
      .replace(/&/g, "&amp;")
      .replace(/</g, "&lt;")
      .replace(/>/g, "&gt;")
      .replace(/"/g, "&quot;")
      .replace(/'/g, "&#039;");
  }

  async function handleLogout() {
    try {
      await API.auth.logout();
    } catch {
      // Ignored
    } finally {
      sessionStorage.removeItem("ATM_SESSION_TOKEN");
      window.location.href = "login.html";
    }
  }
});
