/**
 * VaultX ATM Simulation System - Authentication Module (auth.js)
 * Course: Programming in Java (25CSE0202)
 * Supports Online Banking (Email + PBKDF2 Password) & ATM Terminal Mode (Account + PIN).
 */

document.addEventListener("DOMContentLoaded", () => {
  const tabWeb = document.getElementById("tab-web");
  const tabAtm = document.getElementById("tab-atm");
  const webForm = document.getElementById("web-login-form");
  const atmForm = document.getElementById("atm-login-form");

  const lockoutWarning = document.getElementById("lockout-warning");
  const successBanner = document.getElementById("auth-success-banner");

  const webEmailInput = document.getElementById("web-email");
  const webPwdInput = document.getElementById("web-password");
  const toggleWebPwdBtn = document.getElementById("toggle-web-pwd-btn");
  const webLoginBtn = document.getElementById("web-login-btn");

  const accountInput = document.getElementById("account-number");
  const pinInput = document.getElementById("pin");
  const togglePinBtn = document.getElementById("toggle-pin-visibility-btn");
  const toggleKeypadBtn = document.getElementById("toggle-keypad-btn");
  const keypadContainer = document.getElementById("keypad-container");
  const atmLoginBtn = document.getElementById("login-submit-btn");

  // 1. Check URL Parameters for Alerts
  const urlParams = new URLSearchParams(window.location.search);
  const storedLogoutReason = sessionStorage.getItem("AUTH_LOGOUT_REASON");
  if (urlParams.get("reason") === "pin_lockout") {
    sessionStorage.removeItem("ATM_SESSION_TOKEN");
    sessionStorage.removeItem("AUTH_LOGOUT_REASON");
    showAlert(
      storedLogoutReason ||
      "Security Notice: Automatic logout occurred due to three consecutive incorrect ATM PIN attempts. Please sign in again."
    );
  } else if (urlParams.get("expired") === "true") {
    sessionStorage.removeItem("ATM_SESSION_TOKEN");
    if (storedLogoutReason) {
      sessionStorage.removeItem("AUTH_LOGOUT_REASON");
      showAlert(storedLogoutReason);
    } else {
      showAlert("Your session has expired. Please sign in again.");
    }
  } else if (storedLogoutReason) {
    sessionStorage.removeItem("ATM_SESSION_TOKEN");
    sessionStorage.removeItem("AUTH_LOGOUT_REASON");
    showAlert(storedLogoutReason);
  } else if (urlParams.get("reset") === "success") {
    showSuccess("Password reset successfully! You can now log in with your new password.");
  } else if (urlParams.get("registered") === "true") {
    showSuccess("Account created successfully! Please sign in with your email and password.");
    const regEmail = sessionStorage.getItem("REGISTERED_EMAIL");
    if (regEmail && webEmailInput) {
      webEmailInput.value = regEmail;
      sessionStorage.removeItem("REGISTERED_EMAIL");
      if (webPwdInput) {
        webPwdInput.focus();
      }
    }
  }

  // 2. Tab Switcher
  if (tabWeb && tabAtm) {
    tabWeb.addEventListener("click", () => {
      tabWeb.classList.add("active");
      tabWeb.setAttribute("aria-selected", "true");
      tabAtm.classList.remove("active");
      tabAtm.setAttribute("aria-selected", "false");

      webForm.style.display = "block";
      atmForm.style.display = "none";
      hideAlert();
      webEmailInput.focus();
    });

    tabAtm.addEventListener("click", () => {
      tabAtm.classList.add("active");
      tabAtm.setAttribute("aria-selected", "true");
      tabWeb.classList.remove("active");
      tabWeb.setAttribute("aria-selected", "false");

      atmForm.style.display = "block";
      webForm.style.display = "none";
      hideAlert();
      accountInput.focus();
    });
  }

  // 3. Password Visibility Toggles
  if (toggleWebPwdBtn && webPwdInput) {
    toggleWebPwdBtn.addEventListener("click", () => {
      const isPwd = webPwdInput.type === "password";
      webPwdInput.type = isPwd ? "text" : "password";
      toggleWebPwdBtn.innerHTML = isPwd
        ? `<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M17.94 17.94A10.07 10.07 0 0 1 12 20c-7 0-11-8-11-8a18.45 18.45 0 0 1 5.06-5.94M9.9 4.24A9.12 9.12 0 0 1 12 4c7 0 11 8 11 8a18.5 18.5 0 0 1-2.16 3.19m-6.72-1.07a3 3 0 1 1-4.24-4.24"></path><line x1="1" y1="1" x2="23" y2="23"></line></svg>`
        : `<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M1 12s4-8 11-8 11 8 11 8-4 8-11 8-11-8-11-8z"></path><circle cx="12" cy="12" r="3"></circle></svg>`;
    });
  }

  if (togglePinBtn && pinInput) {
    togglePinBtn.addEventListener("click", () => {
      const isPwd = pinInput.type === "password";
      pinInput.type = isPwd ? "text" : "password";
      togglePinBtn.innerHTML = isPwd
        ? `<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M17.94 17.94A10.07 10.07 0 0 1 12 20c-7 0-11-8-11-8a18.45 18.45 0 0 1 5.06-5.94M9.9 4.24A9.12 9.12 0 0 1 12 4c7 0 11 8 11 8a18.5 18.5 0 0 1-2.16 3.19m-6.72-1.07a3 3 0 1 1-4.24-4.24"></path><line x1="1" y1="1" x2="23" y2="23"></line></svg>`
        : `<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M1 12s4-8 11-8 11 8 11 8-4 8-11 8-11-8-11-8z"></path><circle cx="12" cy="12" r="3"></circle></svg>`;
    });
  }

  // 4. On-Screen ATM Keypad
  if (toggleKeypadBtn && keypadContainer) {
    toggleKeypadBtn.addEventListener("click", () => {
      const isHidden = keypadContainer.style.display === "none";
      keypadContainer.style.display = isHidden ? "block" : "none";
      toggleKeypadBtn.textContent = isHidden ? "Hide Keypad" : "Show Keypad";
    });

    const keypadBtns = keypadContainer.querySelectorAll(".keypad-btn");
    keypadBtns.forEach(btn => {
      btn.addEventListener("click", () => {
        const key = btn.getAttribute("data-key");
        const action = btn.getAttribute("data-action");

        if (action === "clear") {
          pinInput.value = "";
        } else if (action === "backspace") {
          pinInput.value = pinInput.value.slice(0, -1);
        } else if (key) {
          if (pinInput.value.length < 4) {
            pinInput.value += key;
          }
        }
      });
    });
  }

  // 5. Form Submission: Online Banking (Email + Password)
  if (webForm) {
    webForm.addEventListener("submit", async (e) => {
      e.preventDefault();
      hideAlert();

      const email = webEmailInput.value.trim();
      const password = webPwdInput.value;

      if (!email) {
        showAlert("Please enter your email address.");
        return;
      }
      if (!password) {
        showAlert("Please enter your password.");
        return;
      }

      setBtnLoading(webLoginBtn, true, "Signing In...");

      try {
        await API.auth.login({ email, password });
        showSuccess("Login successful! Welcome to VaultX.");
        setTimeout(() => {
          window.location.href = "dashboard.html";
        }, 1200);
      } catch (err) {
        showAlert(err.message || "Invalid email or password.");
      } finally {
        setBtnLoading(webLoginBtn, false, "Sign In to VaultX");
      }
    });
  }

  // 6. Form Submission: ATM Terminal (Account + PIN)
  if (atmForm) {
    atmForm.addEventListener("submit", async (e) => {
      e.preventDefault();
      hideAlert();

      const accountNumber = accountInput.value.trim();
      const pin = pinInput.value.trim();

      if (!accountNumber || accountNumber.length !== 12) {
        showAlert("Please enter a valid 12-digit account number.");
        return;
      }
      if (!pin || pin.length !== 4) {
        showAlert("Please enter your 4-digit security PIN.");
        return;
      }

      setBtnLoading(atmLoginBtn, true, "Authenticating Terminal...");

      try {
        await API.auth.login({ accountNumber, pin });
        showSuccess("Login successful! Welcome to VaultX.");
        setTimeout(() => {
          window.location.href = "dashboard.html";
        }, 1200);
      } catch (err) {
        let msg = err.message || "Authentication failed.";
        if (err.details && err.details.remainingAttempts !== undefined) {
          msg += ` (${err.details.remainingAttempts} attempt(s) remaining)`;
        }
        showAlert(msg);
      } finally {
        setBtnLoading(atmLoginBtn, false, "Authenticate at ATM Terminal");
      }
    });
  }

  function showAlert(msg) {
    if (!lockoutWarning) return;
    if (successBanner) successBanner.style.display = "none";
    lockoutWarning.textContent = msg;
    lockoutWarning.style.display = "block";
  }

  function showSuccess(msg) {
    if (!successBanner) return;
    if (lockoutWarning) lockoutWarning.style.display = "none";
    successBanner.textContent = msg;
    successBanner.style.display = "block";
  }

  function hideAlert() {
    if (lockoutWarning) lockoutWarning.style.display = "none";
    if (successBanner) successBanner.style.display = "none";
  }

  function setBtnLoading(btn, isLoading, text) {
    if (!btn) return;
    btn.disabled = isLoading;
    btn.innerHTML = isLoading
      ? `<span>${text}</span><div class="spinner" style="width:16px;height:16px;border:2px solid rgba(255,255,255,0.3);border-top-color:#fff;border-radius:50%;animation:spin 0.6s linear infinite;display:inline-block;margin-left:8px;"></div>`
      : `<span>${text}</span><svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><polyline points="9 18 15 12 9 6"></polyline></svg>`;
  }
});
