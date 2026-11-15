/**
 * ATM Simulation System - User Profile Controller (profile.js)
 * Course: Programming in Java (25CSE0202)
 * Manages user profile details, real-time edits, email OTP verification, and account introspection.
 */

document.addEventListener("DOMContentLoaded", async () => {
  // Hero elements
  const avatarEl = document.getElementById("profile-avatar-circle");
  const heroFullNameEl = document.getElementById("hero-full-name");
  const heroVerifiedBadgeEl = document.getElementById("hero-verified-badge");
  const heroMemberSinceEl = document.getElementById("hero-member-since");
  const heroAccountMaskedEl = document.getElementById("hero-account-masked");

  // Form elements
  const profileForm = document.getElementById("profile-edit-form");
  const fullNameInput = document.getElementById("profile-fullname");
  const emailDisplayInput = document.getElementById("profile-email-display");
  const phoneInput = document.getElementById("profile-phone");
  const addressInput = document.getElementById("profile-address");
  const saveBtn = document.getElementById("save-profile-btn");

  // Read-only bank account elements
  const accNumberText = document.getElementById("account-number-text");
  const unmaskAccBtn = document.getElementById("unmask-account-btn");
  const accEyeIcon = document.getElementById("account-eye-icon");
  const accTypeVal = document.getElementById("account-type-val");
  const accStatusBadge = document.getElementById("account-status-badge");
  const accBalanceVal = document.getElementById("account-balance-val");
  const emailVerifText = document.getElementById("email-verification-text");
  const accCreatedDate = document.getElementById("account-created-date");

  // Modal elements
  const emailModal = document.getElementById("email-change-modal");
  const openEmailModalBtn = document.getElementById("open-email-modal-btn");
  const closeModalBtn = document.getElementById("close-modal-btn");
  const cancelStep1Btn = document.getElementById("cancel-email-step1-btn");
  const emailStep1 = document.getElementById("email-step-1");
  const emailStep2 = document.getElementById("email-step-2");
  const newEmailInput = document.getElementById("new-email-input");
  const sendEmailOtpBtn = document.getElementById("send-email-otp-btn");
  const pendingEmailDisplay = document.getElementById("pending-new-email-display");
  const emailOtpInput = document.getElementById("email-otp-input");
  const backToStep1Btn = document.getElementById("back-to-step1-btn");
  const verifyNewEmailBtn = document.getElementById("verify-new-email-btn");

  const logoutBtn = document.getElementById("logout-btn");

  let rawAccountNumber = "";
  let maskedAccountNumber = "";
  let isAccountUnmasked = false;
  let currentEmail = "";
  let cachedBalance = 0;

  function updateBalanceDisplay() {
    if (!accBalanceVal) return;
    const currCode = typeof Currency !== "undefined" ? Currency.getPreferredCurrency() : "INR";
    const currInfo = typeof Currency !== "undefined" ? Currency.getCurrencyInfo(currCode) : { symbol: "₹" };

    const symbolEl = document.getElementById("account-balance-symbol");
    if (symbolEl) {
      symbolEl.textContent = currInfo.symbol;
    }

    const converted = typeof Currency !== "undefined" ? Currency.convert(cachedBalance, currCode) : Number(cachedBalance);
    accBalanceVal.textContent = Number(converted).toLocaleString(currCode === "INR" ? "en-IN" : "en-US", {
      minimumFractionDigits: 2,
      maximumFractionDigits: 2
    });
  }

  // Logout handler
  if (logoutBtn) {
    logoutBtn.addEventListener("click", (e) => {
      e.preventDefault();
      handleLogout();
    });
  }

  // Load Profile from Core Java API
  await loadUserProfile();

  async function loadUserProfile() {
    try {
      const res = await API.user.getProfile();
      if (!res || !res.data) {
        throw new Error("Unable to retrieve profile from server.");
      }

      const p = res.data;
      const fullName = p.fullName || "Valued Customer";
      currentEmail = p.email || "";
      rawAccountNumber = p.accountNumber || "";

      // Masked calculation
      if (p.maskedAccountNumber) {
        maskedAccountNumber = p.maskedAccountNumber;
      } else if (rawAccountNumber.length >= 4) {
        maskedAccountNumber = "•••• •••• " + rawAccountNumber.substring(rawAccountNumber.length - 4);
      } else {
        maskedAccountNumber = "•••• •••• ****";
      }

      // Populate hero
      if (heroFullNameEl) heroFullNameEl.textContent = fullName;
      if (heroMemberSinceEl) heroMemberSinceEl.textContent = p.createdAt || "Active";
      if (heroAccountMaskedEl) heroAccountMaskedEl.textContent = maskedAccountNumber;

      // Populate Avatar
      if (avatarEl) {
        const parts = fullName.trim().split(/\s+/);
        let initials = "VX";
        if (parts.length >= 2) {
          initials = (parts[0][0] + parts[parts.length - 1][0]).toUpperCase();
        } else if (parts[0].length >= 2) {
          initials = parts[0].substring(0, 2).toUpperCase();
        }
        avatarEl.textContent = initials;
      }

      // Form fields
      if (fullNameInput) fullNameInput.value = fullName;
      if (emailDisplayInput) emailDisplayInput.value = currentEmail;
      if (phoneInput) phoneInput.value = p.phone || "";
      if (addressInput) addressInput.value = p.address || "";

      // Bank account details card
      updateAccountNumberDisplay();
      if (accTypeVal) accTypeVal.textContent = p.accountType || "VaultX Standard Savings";
      if (accStatusBadge) {
        accStatusBadge.textContent = p.accountStatus || "ACTIVE";
        accStatusBadge.className = (p.accountStatus === "ACTIVE") ? "badge-pill badge-deposit" : "badge-pill badge-withdrawal";
      }
      cachedBalance = p.balance || 0;
      updateBalanceDisplay();
      if (emailVerifText) {
        emailVerifText.textContent = p.emailVerified ? "Verified" : "Pending Verification";
        emailVerifText.style.color = p.emailVerified ? "var(--success)" : "var(--accent)";
      }
      if (heroVerifiedBadgeEl) {
        heroVerifiedBadgeEl.style.display = p.emailVerified ? "inline-flex" : "none";
      }
      if (accCreatedDate) {
        accCreatedDate.textContent = p.createdAt || "-";
      }

      // Populate SMS & Phone Elements
      if (registeredPhoneDisplay) {
        registeredPhoneDisplay.textContent = p.maskedPhone || (p.phone ? Validation.maskMobile(p.phone) : "Not Configured");
      }
      if (phoneVerifiedBadge) {
        if (p.phoneVerified) {
          phoneVerifiedBadge.textContent = "Verified";
          phoneVerifiedBadge.className = "badge-pill badge-verified";
        } else {
          phoneVerifiedBadge.textContent = p.phone ? "Unverified" : "Not Linked";
          phoneVerifiedBadge.className = "badge-pill badge-unverified";
        }
      }

      if (prefSmsMaster) prefSmsMaster.checked = p.smsAlertsEnabled !== false;
      if (prefSmsDeposit) prefSmsDeposit.checked = p.smsDepositAlerts !== false;
      if (prefSmsWithdrawal) prefSmsWithdrawal.checked = p.smsWithdrawalAlerts !== false;
      if (prefSmsTransfer) prefSmsTransfer.checked = p.smsTransferAlerts !== false;
      if (prefSmsTransferOtp) prefSmsTransferOtp.checked = p.smsTransferOtpRequired === true;
      updateGranularTogglesState();

      // Load SMS notification activity log
      loadSmsNotifications();

    } catch (err) {
      console.error("Profile load failure:", err);
      Validation.showToast(err.message || "Failed to load profile details.", "error");
    }
  }

  // Account unmask toggle
  if (unmaskAccBtn) {
    unmaskAccBtn.addEventListener("click", () => {
      isAccountUnmasked = !isAccountUnmasked;
      updateAccountNumberDisplay();
    });
  }

  function updateAccountNumberDisplay() {
    if (!accNumberText) return;
    if (isAccountUnmasked && rawAccountNumber) {
      accNumberText.textContent = rawAccountNumber;
      if (accEyeIcon) {
        accEyeIcon.innerHTML = `<path d="M17.94 17.94A10.07 10.07 0 0 1 12 20c-7 0-11-8-11-8a18.45 18.45 0 0 1 5.06-5.94M9.9 4.24A9.12 9.12 0 0 1 12 4c7 0 11 8 11 8a18.5 18.5 0 0 1-2.16 3.19m-6.72-1.07a3 3 0 1 1-4.24-4.24"></path><line x1="1" y1="1" x2="23" y2="23"></line>`;
      }
    } else {
      accNumberText.textContent = maskedAccountNumber;
      if (accEyeIcon) {
        accEyeIcon.innerHTML = `<path d="M1 12s4-8 11-8 11 8 11 8-4 8-11 8-11-8-11-8z"></path><circle cx="12" cy="12" r="3"></circle>`;
      }
    }
  }

  // Save Profile Form Changes
  if (profileForm) {
    profileForm.addEventListener("submit", async (e) => {
      e.preventDefault();

      const newFullName = fullNameInput.value.trim();
      const newPhone = phoneInput.value.trim();
      const newAddress = addressInput.value.trim();

      if (!newFullName || newFullName.length < 2) {
        Validation.showToast("Full legal name must contain at least 2 characters.", "error");
        return;
      }

      saveBtn.disabled = true;
      const originalText = saveBtn.innerHTML;
      saveBtn.innerHTML = `<span>Saving...</span>`;

      try {
        const res = await API.user.updateProfile(newFullName, newPhone, newAddress);
        Validation.showToast("Profile details updated successfully!", "success");

        // Immediately refresh profile UI
        if (heroFullNameEl) heroFullNameEl.textContent = newFullName;
        const parts = newFullName.split(/\s+/);
        if (avatarEl) {
          avatarEl.textContent = (parts.length >= 2 ? parts[0][0] + parts[parts.length - 1][0] : parts[0].substring(0, 2)).toUpperCase();
        }

      } catch (err) {
        Validation.showToast(err.message || "Failed to save profile changes.", "error");
      } finally {
        saveBtn.disabled = false;
        saveBtn.innerHTML = originalText;
      }
    });
  }

  // Modal Email Change Logic
  if (openEmailModalBtn) {
    openEmailModalBtn.addEventListener("click", () => {
      resetEmailModal();
      emailModal.classList.add("active");
    });
  }

  if (closeModalBtn) {
    closeModalBtn.addEventListener("click", () => {
      emailModal.classList.remove("active");
    });
  }

  if (cancelStep1Btn) {
    cancelStep1Btn.addEventListener("click", () => {
      emailModal.classList.remove("active");
    });
  }

  function resetEmailModal() {
    newEmailInput.value = "";
  }

  // Update Email directly without OTP
  if (sendEmailOtpBtn) {
    sendEmailOtpBtn.addEventListener("click", async () => {
      const newEmail = newEmailInput.value.trim();
      if (!newEmail || !Validation.isValidEmail(newEmail)) {
        Validation.showToast("Please enter a valid email address.", "error");
        return;
      }
      if (newEmail.toLowerCase() === currentEmail.toLowerCase()) {
        Validation.showToast("The new email cannot be the same as your current email.", "error");
        return;
      }

      sendEmailOtpBtn.disabled = true;
      sendEmailOtpBtn.textContent = "Updating...";

      try {
        await API.user.requestEmailChange(newEmail);
        Validation.showToast("Email address updated successfully!", "success");
        currentEmail = newEmail;
        emailDisplayInput.value = newEmail;
        emailModal.classList.remove("active");
        resetEmailModal();
        await loadUserProfile();
      } catch (err) {
        Validation.showToast(err.message || "Failed to update email address.", "error");
      } finally {
        sendEmailOtpBtn.disabled = false;
        sendEmailOtpBtn.textContent = "Update Email";
      }
    });
  }

  // =========================================================================
  // MOBILE BANKING & SMS ALERT HANDLERS
  // =========================================================================

  const registeredPhoneDisplay = document.getElementById("registered-phone-display");
  const phoneVerifiedBadge = document.getElementById("phone-verified-badge");
  const openPhoneModalBtn = document.getElementById("open-phone-modal-btn");
  const phoneModal = document.getElementById("phone-modal");
  const closePhoneModalBtn = document.getElementById("close-phone-modal-btn");
  const cancelPhoneStep1Btn = document.getElementById("cancel-phone-step1-btn");
  const sendPhoneOtpBtn = document.getElementById("send-phone-otp-btn");
  const phoneStep1 = document.getElementById("phone-step-1");
  const phoneStep2 = document.getElementById("phone-step-2");
  const newPhoneInput = document.getElementById("new-phone-input");
  const phoneOtpInput = document.getElementById("phone-otp-input");
  const phoneOtpTargetDisplay = document.getElementById("phone-otp-target-display");
  const phoneTimerText = document.getElementById("phone-timer-text");
  const phoneResendBtn = document.getElementById("phone-resend-btn");
  const backToPhoneStep1Btn = document.getElementById("back-to-phone-step1-btn");
  const confirmPhoneOtpBtn = document.getElementById("confirm-phone-otp-btn");

  const smsPrefForm = document.getElementById("sms-preferences-form");
  const prefSmsMaster = document.getElementById("pref-sms-master");
  const prefSmsDeposit = document.getElementById("pref-sms-deposit");
  const prefSmsWithdrawal = document.getElementById("pref-sms-withdrawal");
  const prefSmsTransfer = document.getElementById("pref-sms-transfer");
  const prefSmsTransferOtp = document.getElementById("pref-sms-transfer-otp");
  const saveSmsPrefBtn = document.getElementById("save-sms-pref-btn");
  const granularTogglesContainer = document.getElementById("granular-toggles-container");
  const refreshSmsLogBtn = document.getElementById("refresh-sms-log-btn");
  const smsLogTbody = document.getElementById("sms-log-tbody");

  let pendingPhone = "";
  let phoneCountdownInterval = null;
  let resendCooldownInterval = null;

  function updateGranularTogglesState() {
    if (!prefSmsMaster || !granularTogglesContainer) return;
    const isMasterOn = prefSmsMaster.checked;
    granularTogglesContainer.style.opacity = isMasterOn ? "1" : "0.45";
    granularTogglesContainer.style.pointerEvents = isMasterOn ? "auto" : "none";
  }

  if (prefSmsMaster) {
    prefSmsMaster.addEventListener("change", updateGranularTogglesState);
  }

  // Save SMS Preferences
  if (smsPrefForm) {
    smsPrefForm.addEventListener("submit", async (e) => {
      e.preventDefault();
      if (!saveSmsPrefBtn) return;
      saveSmsPrefBtn.disabled = true;
      const origText = saveSmsPrefBtn.innerHTML;
      saveSmsPrefBtn.innerHTML = `<span>Saving...</span>`;

      try {
        const payload = {
          smsAlertsEnabled: prefSmsMaster ? prefSmsMaster.checked : true,
          smsDepositAlerts: prefSmsDeposit ? prefSmsDeposit.checked : true,
          smsWithdrawalAlerts: prefSmsWithdrawal ? prefSmsWithdrawal.checked : true,
          smsTransferAlerts: prefSmsTransfer ? prefSmsTransfer.checked : true,
          smsTransferOtpRequired: prefSmsTransferOtp ? prefSmsTransferOtp.checked : false
        };

        await API.user.updateSmsPreferences(payload);
        Validation.showToast("SMS notification preferences saved successfully!", "success");
      } catch (err) {
        Validation.showToast(err.message || "Failed to save SMS preferences.", "error");
      } finally {
        saveSmsPrefBtn.disabled = false;
        saveSmsPrefBtn.innerHTML = origText;
      }
    });
  }

  // Load SMS Notification Logs
  async function loadSmsNotifications() {
    if (!smsLogTbody) return;
    try {
      const res = await API.user.getSmsNotifications();
      const logs = (res && res.data) ? res.data : [];

      if (!logs || logs.length === 0) {
        smsLogTbody.innerHTML = `
          <tr>
            <td colspan="5" style="text-align: center; color: var(--text-secondary); padding: 24px;">
              No SMS alerts sent yet. Transaction alerts will be automatically recorded here.
            </td>
          </tr>
        `;
        return;
      }

      smsLogTbody.innerHTML = logs.map(item => {
        let statusBadge = `<span class="badge-pill" style="background: rgba(67, 160, 71, 0.15); color: #43A047;">${item.status || "SENT"}</span>`;
        if (item.status === "MOCK_DELIVERED") {
          statusBadge = `<span class="badge-pill" style="background: rgba(193, 139, 99, 0.15); color: var(--accent);" title="Delivered via Simulator">MOCK</span>`;
        } else if (item.status === "FAILED") {
          statusBadge = `<span class="badge-pill" style="background: rgba(244, 81, 30, 0.15); color: #F4511E;">FAILED</span>`;
        } else if (item.status === "PENDING") {
          statusBadge = `<span class="badge-pill" style="background: rgba(251, 140, 0, 0.15); color: #FB8C00;">QUEUED</span>`;
        }

        const dateStr = item.createdAt ? item.createdAt.replace("T", " ").substring(0, 19) : "-";
        const maskedDest = item.phoneNumber ? Validation.maskMobile(item.phoneNumber) : "-";
        const typeStr = item.notificationType || "ALERT";

        return `
          <tr>
            <td style="white-space: nowrap; font-size: 0.8rem; color: var(--text-secondary);">${dateStr}</td>
            <td><strong style="font-size: 0.82rem; color: var(--text-primary);">${typeStr}</strong></td>
            <td style="font-family: monospace; font-size: 0.84rem;">${maskedDest}</td>
            <td>${statusBadge}</td>
            <td style="max-width: 320px; font-size: 0.82rem; color: var(--text-secondary); word-break: break-word;">${item.message || "-"}</td>
          </tr>
        `;
      }).join("");

    } catch (err) {
      console.warn("Could not load SMS notifications:", err);
      smsLogTbody.innerHTML = `
        <tr>
          <td colspan="5" style="text-align: center; color: var(--text-secondary); padding: 18px;">
            Unable to load SMS activity log.
          </td>
        </tr>
      `;
    }
  }

  if (refreshSmsLogBtn) {
    refreshSmsLogBtn.addEventListener("click", () => {
      loadSmsNotifications();
      Validation.showToast("SMS activity log refreshed.", "info", 2000);
    });
  }

  // Mobile Verification Modal
  if (openPhoneModalBtn) {
    openPhoneModalBtn.addEventListener("click", () => {
      resetPhoneModal();
      if (phoneModal) phoneModal.classList.add("active");
    });
  }

  function closePhoneModal() {
    if (phoneModal) phoneModal.classList.remove("active");
    clearInterval(phoneCountdownInterval);
    clearInterval(resendCooldownInterval);
  }

  if (closePhoneModalBtn) closePhoneModalBtn.addEventListener("click", closePhoneModal);
  if (cancelPhoneStep1Btn) cancelPhoneStep1Btn.addEventListener("click", closePhoneModal);

  function resetPhoneModal() {
    if (phoneStep1) phoneStep1.style.display = "block";
    if (phoneStep2) phoneStep2.style.display = "none";
    if (newPhoneInput) newPhoneInput.value = "";
    if (phoneOtpInput) phoneOtpInput.value = "";
    pendingPhone = "";
    clearInterval(phoneCountdownInterval);
    clearInterval(resendCooldownInterval);
  }

  if (backToPhoneStep1Btn) {
    backToPhoneStep1Btn.addEventListener("click", () => {
      if (phoneStep2) phoneStep2.style.display = "none";
      if (phoneStep1) phoneStep1.style.display = "block";
      clearInterval(phoneCountdownInterval);
      clearInterval(resendCooldownInterval);
    });
  }

  // Request Phone Verification Code
  if (sendPhoneOtpBtn) {
    sendPhoneOtpBtn.addEventListener("click", async () => {
      const raw = newPhoneInput ? newPhoneInput.value.trim() : "";
      if (!raw || !Validation.isValidIndianMobile(raw)) {
        Validation.showToast("Please enter a valid 10-digit Indian mobile number (e.g. 9876543210 or +91 9876543210).", "error");
        return;
      }

      pendingPhone = Validation.normalizeIndianMobile(raw);
      sendPhoneOtpBtn.disabled = true;
      sendPhoneOtpBtn.textContent = "Dispatching Code...";

      try {
        const res = await API.user.requestPhoneUpdate(pendingPhone);
        Validation.showToast(res.message || "Verification code dispatched via SMS!", "success");

        if (phoneOtpTargetDisplay) {
          phoneOtpTargetDisplay.textContent = res.data && res.data.maskedPhone ? res.data.maskedPhone : Validation.maskMobile(pendingPhone);
        }

        if (phoneStep1) phoneStep1.style.display = "none";
        if (phoneStep2) phoneStep2.style.display = "block";
        if (phoneOtpInput) {
          phoneOtpInput.value = "";
          phoneOtpInput.focus();
        }

        startOtpTimers(res.data ? res.data.expiresInSeconds : 300, res.data ? res.data.cooldownSeconds : 60);

      } catch (err) {
        Validation.showToast(err.message || "Failed to dispatch verification code.", "error");
      } finally {
        sendPhoneOtpBtn.disabled = false;
        sendPhoneOtpBtn.textContent = "Send Verification Code";
      }
    });
  }

  // Resend Phone OTP
  if (phoneResendBtn) {
    phoneResendBtn.addEventListener("click", async () => {
      if (!pendingPhone) return;
      phoneResendBtn.disabled = true;
      phoneResendBtn.textContent = "Sending...";

      try {
        const res = await API.user.requestPhoneUpdate(pendingPhone);
        Validation.showToast("A fresh verification code has been dispatched.", "success");
        startOtpTimers(res.data ? res.data.expiresInSeconds : 300, res.data ? res.data.cooldownSeconds : 60);
      } catch (err) {
        Validation.showToast(err.message || "Failed to resend code.", "error");
        phoneResendBtn.disabled = false;
        phoneResendBtn.textContent = "Resend Code";
      }
    });
  }

  function startOtpTimers(expirySeconds = 300, cooldownSeconds = 60) {
    clearInterval(phoneCountdownInterval);
    clearInterval(resendCooldownInterval);

    // 1. Expiry Countdown
    let remain = expirySeconds;
    const updateExpiryDisplay = () => {
      const m = Math.floor(remain / 60);
      const s = remain % 60;
      if (phoneTimerText) {
        phoneTimerText.innerHTML = `Expires in: <strong>${String(m).padStart(2, '0')}:${String(s).padStart(2, '0')}</strong>`;
      }
      if (remain <= 0) {
        clearInterval(phoneCountdownInterval);
        if (phoneTimerText) {
          phoneTimerText.innerHTML = `<span style="color: var(--danger);">Code expired. Please request a new code.</span>`;
        }
      }
      remain--;
    };
    updateExpiryDisplay();
    phoneCountdownInterval = setInterval(updateExpiryDisplay, 1000);

    // 2. Resend Cooldown
    let cd = cooldownSeconds;
    if (phoneResendBtn) {
      phoneResendBtn.disabled = true;
      const updateCdDisplay = () => {
        if (cd <= 0) {
          clearInterval(resendCooldownInterval);
          phoneResendBtn.disabled = false;
          phoneResendBtn.textContent = "Resend Code";
        } else {
          phoneResendBtn.textContent = `Resend in ${cd}s`;
          cd--;
        }
      };
      updateCdDisplay();
      resendCooldownInterval = setInterval(updateCdDisplay, 1000);
    }
  }

  // Confirm Phone OTP
  if (confirmPhoneOtpBtn) {
    confirmPhoneOtpBtn.addEventListener("click", async () => {
      const otp = phoneOtpInput ? phoneOtpInput.value.trim() : "";
      if (!otp || !/^\d{6}$/.test(otp)) {
        Validation.showToast("Please enter the 6-digit verification code.", "error");
        return;
      }

      confirmPhoneOtpBtn.disabled = true;
      confirmPhoneOtpBtn.textContent = "Verifying...";

      try {
        const res = await API.user.verifyPhoneUpdate(pendingPhone, otp);
        Validation.showToast(res.message || "Mobile number verified and updated successfully!", "success");
        closePhoneModal();
        await loadUserProfile();
      } catch (err) {
        Validation.showToast(err.message || "Failed to verify code.", "error");
      } finally {
        confirmPhoneOtpBtn.disabled = false;
        confirmPhoneOtpBtn.textContent = "Verify & Update";
      }
    });
  }

  // Reactive listener for currency selector changes
  window.addEventListener("vaultx:currency-changed", () => {
    updateBalanceDisplay();
  });
});

