/**
 * VaultX ATM Simulation System - Signup Module (signup.js)
 * Course: Programming in Java (25CSE0202)
 */

document.addEventListener("DOMContentLoaded", () => {
  const form = document.getElementById("signup-form");
  const alertBanner = document.getElementById("alert-banner");
  const submitBtn = document.getElementById("submit-btn");

  const pwdInput = document.getElementById("password");
  const confirmPwdInput = document.getElementById("confirm-password");
  const togglePwdBtn = document.getElementById("toggle-pwd-btn");
  const toggleConfirmPwdBtn = document.getElementById("toggle-confirm-pwd-btn");

  const strText = document.getElementById("strength-text");
  const strSeg1 = document.getElementById("str-seg-1");
  const strSeg2 = document.getElementById("str-seg-2");
  const strSeg3 = document.getElementById("str-seg-3");
  const strSeg4 = document.getElementById("str-seg-4");

  const chkLen = document.getElementById("chk-len");
  const chkUpper = document.getElementById("chk-upper");
  const chkLower = document.getElementById("chk-lower");
  const chkNum = document.getElementById("chk-num");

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
  setupPasswordToggle(togglePwdBtn, pwdInput);
  setupPasswordToggle(toggleConfirmPwdBtn, confirmPwdInput);

  // 2. Real-time Password Strength Meter
  pwdInput.addEventListener("input", () => {
    const val = pwdInput.value;
    const hasLen = val.length >= 8;
    const hasUpper = /[A-Z]/.test(val);
    const hasLower = /[a-z]/.test(val);
    const hasNumOrSpec = /[\d\W]/.test(val);

    chkLen.classList.toggle("met", hasLen);
    chkUpper.classList.toggle("met", hasUpper);
    chkLower.classList.toggle("met", hasLower);
    chkNum.classList.toggle("met", hasNumOrSpec);

    let score = 0;
    if (hasLen) score++;
    if (hasUpper) score++;
    if (hasLower) score++;
    if (hasNumOrSpec) score++;

    // Reset segments
    [strSeg1, strSeg2, strSeg3, strSeg4].forEach(seg => {
      seg.className = "strength-segment";
    });

    if (val.length === 0) {
      strText.textContent = "Empty";
      strText.style.color = "var(--text-secondary)";
      return;
    }

    if (score === 1) {
      strText.textContent = "Weak";
      strText.style.color = "#E53935";
      strSeg1.classList.add("active-weak");
    } else if (score === 2) {
      strText.textContent = "Fair";
      strText.style.color = "#FB8C00";
      strSeg1.classList.add("active-fair");
      strSeg2.classList.add("active-fair");
    } else if (score === 3) {
      strText.textContent = "Good";
      strText.style.color = "#43A047";
      strSeg1.classList.add("active-good");
      strSeg2.classList.add("active-good");
      strSeg3.classList.add("active-good");
    } else if (score === 4) {
      strText.textContent = "Strong (Optimal)";
      strText.style.color = "var(--accent)";
      strSeg1.classList.add("active-strong");
      strSeg2.classList.add("active-strong");
      strSeg3.classList.add("active-strong");
      strSeg4.classList.add("active-strong");
    }
  });

  // 3. Form Submission
  form.addEventListener("submit", async (e) => {
    e.preventDefault();
    hideAlert();

    const fullName = document.getElementById("fullname").value.trim();
    const email = document.getElementById("email").value.trim();
    const phoneInput = document.getElementById("phone");
    const phone = phoneInput ? phoneInput.value.trim() : "";
    const password = pwdInput.value;
    const confirmPassword = confirmPwdInput.value;

    if (!fullName) {
      showAlert("Please enter your full name.");
      return;
    }
    if (!email || !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) {
      showAlert("Please enter a valid email address.");
      return;
    }
    if (phone && typeof Validation !== "undefined" && !Validation.isValidIndianMobile(phone)) {
      showAlert("Please enter a valid 10-digit Indian mobile number (e.g. 9876543210 or +91 9876543210).");
      return;
    }
    if (!password || password.length < 8) {
      showAlert("Password must be at least 8 characters long.");
      return;
    }
    if (password !== confirmPassword) {
      showAlert("Passwords do not match. Please re-enter.");
      return;
    }

    setLoading(true);

    try {
      const response = await API.auth.signup(fullName, email, phone, password, confirmPassword);
      sessionStorage.setItem("REGISTERED_EMAIL", email);
      sessionStorage.removeItem("PENDING_VERIFY_EMAIL");
      sessionStorage.removeItem("PENDING_USER_NAME");

      // Redirect directly to login page
      window.location.href = "login.html?registered=true";
    } catch (err) {
      showAlert(err.message || "Signup failed. Please try again.");
    } finally {
      setLoading(false);
    }
  });

  function showAlert(msg) {
    if (!alertBanner) return;
    alertBanner.textContent = msg;
    alertBanner.style.display = "block";
    alertBanner.scrollIntoView({ behavior: "smooth", block: "center" });
  }

  function hideAlert() {
    if (!alertBanner) return;
    alertBanner.textContent = "";
    alertBanner.style.display = "none";
  }

  function setLoading(isLoading) {
    if (!submitBtn) return;
    submitBtn.disabled = isLoading;
    submitBtn.innerHTML = isLoading
      ? `<span>Creating Account...</span><div class="spinner" style="width:16px;height:16px;border:2px solid rgba(255,255,255,0.3);border-top-color:#fff;border-radius:50%;animation:spin 0.6s linear infinite;display:inline-block;margin-left:8px;"></div>`
      : `<span>Create Account</span><svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><polyline points="9 18 15 12 9 6"></polyline></svg>`;
  }
});

