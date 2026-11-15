/**
 * VaultX ATM Simulation System - Password Recovery Module (password-reset.js)
 * Course: Programming in Java (25CSE0202)
 */

document.addEventListener("DOMContentLoaded", () => {
  const step1Form = document.getElementById("step-1-form");
  const step2Form = document.getElementById("step-2-form");
  const step3Form = document.getElementById("step-3-form");

  const alertBanner = document.getElementById("alert-banner");
  const successBanner = document.getElementById("success-banner");

  const stageTitle = document.getElementById("stage-title");
  const stageSubtitle = document.getElementById("stage-subtitle");
  const dot1 = document.getElementById("dot-1");
  const dot2 = document.getElementById("dot-2");
  const dot3 = document.getElementById("dot-3");

  const resetEmailInput = document.getElementById("reset-email");
  const sentToEmailText = document.getElementById("sent-to-email");
  const resetResendBtn = document.getElementById("reset-resend-btn");
  const resetCooldownText = document.getElementById("reset-cooldown-text");

  const newPwdInput = document.getElementById("new-password");
  const confirmNewPwdInput = document.getElementById("confirm-new-password");
  const toggleNewPwdBtn = document.getElementById("toggle-newpwd-btn");
  const toggleConfirmNewPwdBtn = document.getElementById("toggle-confirm-newpwd-btn");

  const rstrText = document.getElementById("rstrength-text");
  const rstrSeg1 = document.getElementById("rstr-seg-1");
  const rstrSeg2 = document.getElementById("rstr-seg-2");
  const rstrSeg3 = document.getElementById("rstr-seg-3");
  const rstrSeg4 = document.getElementById("rstr-seg-4");

  const digitInputs = [
    document.getElementById("rotp-1"),
    document.getElementById("rotp-2"),
    document.getElementById("rotp-3"),
    document.getElementById("rotp-4"),
    document.getElementById("rotp-5"),
    document.getElementById("rotp-6")
  ];

  let currentEmail = "";
  let validatedOtp = "";

  // 1. Password Visibility Toggles
  function setupPasswordToggle(btn, input) {
    if (!btn || !input) return;
    btn.addEventListener("click", () => {
      const isPwd = input.type === "password";
      input.type = isPwd ? "text" : "password";
      btn.innerHTML = isPwd
        ? `<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M17.94 17.94A10.07 10.07 0 0 1 12 20c-7 0-11-8-11-8a18.45 18.45 0 0 1 5.06-5.94M9.9 4.24A9.12 9.12 0 0 1 12 4c7 0 11 8 11 8a18.5 18.5 0 0 1-2.16 3.19m-6.72-1.07a3 3 0 1 1-4.24-4.24"></path><line x1="1" y1="1" x2="23" y2="23"></line></svg>`
        : `<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M1 12s4-8 11-8 11 8 11 8-4 8-11 8-11-8-11-8z"></path><circle cx="12" cy="12" r="3"></circle></svg>`;
    });
  }
  setupPasswordToggle(toggleNewPwdBtn, newPwdInput);
  setupPasswordToggle(toggleConfirmNewPwdBtn, confirmNewPwdInput);

  // 2. Password Strength Meter for Step 3
  newPwdInput.addEventListener("input", () => {
    const val = newPwdInput.value;
    const hasLen = val.length >= 8;
    const hasUpper = /[A-Z]/.test(val);
    const hasLower = /[a-z]/.test(val);
    const hasNumOrSpec = /[\d\W]/.test(val);

    let score = 0;
    if (hasLen) score++;
    if (hasUpper) score++;
    if (hasLower) score++;
    if (hasNumOrSpec) score++;

    [rstrSeg1, rstrSeg2, rstrSeg3, rstrSeg4].forEach(seg => {
      seg.className = "strength-segment";
    });

    if (val.length === 0) {
      rstrText.textContent = "Empty";
      rstrText.style.color = "var(--text-secondary)";
      return;
    }

    if (score === 1) {
      rstrText.textContent = "Weak";
      rstrText.style.color = "#E53935";
      rstrSeg1.classList.add("active-weak");
    } else if (score === 2) {
      rstrText.textContent = "Fair";
      rstrText.style.color = "#FB8C00";
      rstrSeg1.classList.add("active-fair");
      rstrSeg2.classList.add("active-fair");
    } else if (score === 3) {
      rstrText.textContent = "Good";
      rstrText.style.color = "#43A047";
      rstrSeg1.classList.add("active-good");
      rstrSeg2.classList.add("active-good");
      rstrSeg3.classList.add("active-good");
    } else if (score === 4) {
      rstrText.textContent = "Strong";
      rstrText.style.color = "var(--accent)";
      rstrSeg1.classList.add("active-strong");
      rstrSeg2.classList.add("active-strong");
      rstrSeg3.classList.add("active-strong");
      rstrSeg4.classList.add("active-strong");
    }
  });

  // 3. OTP Auto-Advance for Step 2
  digitInputs.forEach((input, index) => {
    input.addEventListener("input", () => {
      const val = input.value.replace(/\D/g, "");
      input.value = val ? val[0] : "";
      input.classList.toggle("filled", Boolean(input.value));
      if (input.value && index < digitInputs.length - 1) {
        digitInputs[index + 1].focus();
      }
    });

    input.addEventListener("keydown", (e) => {
      if (e.key === "Backspace" && !input.value && index > 0) {
        digitInputs[index - 1].focus();
        digitInputs[index - 1].value = "";
        digitInputs[index - 1].classList.remove("filled");
      }
    });

    input.addEventListener("paste", (e) => {
      e.preventDefault();
      const pasteData = (e.clipboardData || window.clipboardData).getData("text").trim();
      const digits = pasteData.replace(/\D/g, "").slice(0, 6);
      if (digits.length > 0) {
        digits.split("").forEach((d, i) => {
          if (digitInputs[i]) {
            digitInputs[i].value = d;
            digitInputs[i].classList.add("filled");
          }
        });
        const nextFocus = Math.min(digits.length, digitInputs.length - 1);
        digitInputs[nextFocus].focus();
      }
    });
  });

  function getEnteredOtp() {
    return digitInputs.map(inp => inp.value).join("");
  }

  // 4. STEP 1: Request Password Reset OTP
  step1Form.addEventListener("submit", async (e) => {
    e.preventDefault();
    hideAlert();

    const email = resetEmailInput.value.trim();
    if (!email) {
      showAlert("Please enter your email address.");
      return;
    }

    currentEmail = email;
    const btn = document.getElementById("send-otp-btn");
    btn.disabled = true;
    btn.innerHTML = `<span>Sending...</span>`;

    try {
      await API.auth.forgotPassword(email);

      // Transition to Step 2
      step1Form.style.display = "none";
      step2Form.style.display = "block";

      stageTitle.textContent = "Verify Recovery Code";
      stageSubtitle.textContent = "Enter the 6-digit code dispatched to your email";
      sentToEmailText.textContent = maskEmail(email);

      dot1.classList.remove("active");
      dot2.classList.add("active");

      digitInputs[0].focus();
      startResendCooldown(60);
    } catch (err) {
      showAlert(err.message || "Failed to process recovery request.");
    } finally {
      btn.disabled = false;
      btn.innerHTML = `<span>Send Recovery Code</span><svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><polyline points="9 18 15 12 9 6"></polyline></svg>`;
    }
  });

  // 5. STEP 2: Verify Recovery Code
  step2Form.addEventListener("submit", async (e) => {
    e.preventDefault();
    hideAlert();

    const otp = getEnteredOtp();
    if (otp.length !== 6) {
      showAlert("Please enter the complete 6-digit recovery code.");
      return;
    }

    const btn = document.getElementById("verify-reset-otp-btn");
    btn.disabled = true;
    btn.innerHTML = `<span>Verifying...</span>`;

    try {
      await API.auth.verifyResetOtp(currentEmail, otp);
      validatedOtp = otp;

      // Transition to Step 3
      step2Form.style.display = "none";
      step3Form.style.display = "block";

      stageTitle.textContent = "Set New Password";
      stageSubtitle.textContent = "Create a secure, strong password for your VaultX account";

      dot2.classList.remove("active");
      dot3.classList.add("active");

      newPwdInput.focus();
    } catch (err) {
      showAlert(err.message || "Invalid or expired recovery code.");
      digitInputs.forEach(i => { i.value = ""; i.classList.remove("filled"); });
      digitInputs[0].focus();
    } finally {
      btn.disabled = false;
      btn.innerHTML = `<span>Verify Code</span><svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><polyline points="9 18 15 12 9 6"></polyline></svg>`;
    }
  });

  // Resend OTP in Step 2
  resetResendBtn.addEventListener("click", async () => {
    hideAlert();
    try {
      resetResendBtn.disabled = true;
      await API.auth.resendOtp(currentEmail, "PASSWORD_RESET");
      showSuccess("A fresh recovery code has been sent!");
      startResendCooldown(60);
    } catch (err) {
      showAlert(err.message || "Failed to resend code.");
    }
  });

  function startResendCooldown(seconds) {
    let s = seconds;
    resetResendBtn.disabled = true;
    resetCooldownText.style.display = "inline";

    const iv = setInterval(() => {
      s--;
      if (s <= 0) {
        clearInterval(iv);
        resetResendBtn.disabled = false;
        resetCooldownText.style.display = "none";
      } else {
        resetCooldownText.textContent = `(wait ${s}s)`;
      }
    }, 1000);
  }

  // 6. STEP 3: Save New Password
  step3Form.addEventListener("submit", async (e) => {
    e.preventDefault();
    hideAlert();

    const newPwd = newPwdInput.value;
    const confirmPwd = confirmNewPwdInput.value;

    if (!newPwd || newPwd.length < 8) {
      showAlert("Password must be at least 8 characters long.");
      return;
    }
    if (newPwd !== confirmPwd) {
      showAlert("Passwords do not match.");
      return;
    }

    const btn = document.getElementById("save-new-pwd-btn");
    btn.disabled = true;
    btn.innerHTML = `<span>Updating Password...</span>`;

    try {
      await API.auth.resetPassword(currentEmail, validatedOtp, newPwd, confirmPwd);
      showSuccess("Password reset successfully! Redirecting to login...");

      setTimeout(() => {
        window.location.href = "login.html?reset=success";
      }, 1600);
    } catch (err) {
      showAlert(err.message || "Failed to reset password.");
      btn.disabled = false;
      btn.innerHTML = `<span>Set New Password & Log In</span><svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><polyline points="9 18 15 12 9 6"></polyline></svg>`;
    }
  });

  function showAlert(msg) {
    if (!alertBanner) return;
    if (successBanner) successBanner.style.display = "none";
    alertBanner.textContent = msg;
    alertBanner.style.display = "block";
  }

  function showSuccess(msg) {
    if (!successBanner) return;
    if (alertBanner) alertBanner.style.display = "none";
    successBanner.textContent = msg;
    successBanner.style.display = "block";
  }

  function hideAlert() {
    if (alertBanner) alertBanner.style.display = "none";
    if (successBanner) successBanner.style.display = "none";
  }

  function maskEmail(mail) {
    if (!mail.includes("@")) return mail;
    const [user, domain] = mail.split("@");
    if (user.length <= 2) return user[0] + "***@" + domain;
    return user[0] + "***" + user[user.length - 1] + "@" + domain;
  }
});

