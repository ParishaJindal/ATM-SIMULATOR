/**
 * VaultX - Money Transfer Client Controller (transfer.js)
 * Course: Programming in Java (25CSE0202)
 * Orchestrates multi-step transfer flow, client validation, live recipient verification,
 * ATM PIN authorization, idempotency key generation, and receipt rendering.
 */

document.addEventListener("DOMContentLoaded", async () => {
  // Stepper Elements
  const progressBar = document.getElementById("stepper-progress-bar");
  const stepNode1 = document.getElementById("step-node-1");
  const stepNode2 = document.getElementById("step-node-2");
  const stepNode3 = document.getElementById("step-node-3");

  const step1Panel = document.getElementById("step-1-panel");
  const step2Panel = document.getElementById("step-2-panel");
  const step3Panel = document.getElementById("step-3-panel");

  // Step 1 Elements
  const senderAccountDisplay = document.getElementById("sender-account-display");
  const senderNameDisplay = document.getElementById("sender-name-display");
  const senderBalanceDisplay = document.getElementById("sender-balance-display");
  const recipientInput = document.getElementById("recipient-account-input");
  const recipientSpinner = document.getElementById("recipient-spinner");
  const recipientFeedback = document.getElementById("recipient-feedback");
  const amountInput = document.getElementById("transfer-amount-input");
  const noteInput = document.getElementById("transfer-note-input");
  const chipButtons = document.querySelectorAll(".chip-btn");
  const transferForm = document.getElementById("transfer-details-form");
  const continueBtn = document.getElementById("btn-continue-to-step2");

  // Step 2 Elements
  const reviewAmountDisplay = document.getElementById("review-amount-display");
  const reviewSenderDisplay = document.getElementById("review-sender-display");
  const reviewRecipientDisplay = document.getElementById("review-recipient-display");
  const reviewRecipientAccDisplay = document.getElementById("review-recipient-acc-display");
  const reviewTotalDebitDisplay = document.getElementById("review-total-debit-display");
  const reviewNoteDisplay = document.getElementById("review-note-display");
  const authForm = document.getElementById("authorization-form");
  const pinInput = document.getElementById("transfer-pin-input");
  const togglePinBtn = document.getElementById("toggle-pin-visibility-btn");
  const pinEyeIcon = document.getElementById("pin-eye-icon");
  const toggleKeypadBtn = document.getElementById("toggle-keypad-btn");
  const keypadContainer = document.getElementById("transfer-keypad");
  const backToStep1Btn = document.getElementById("btn-back-to-step1");
  const confirmBtn = document.getElementById("btn-confirm-transfer");

  // Mobile OTP Elements
  const transferOtpGroup = document.getElementById("transfer-otp-group");
  const btnRequestTransferOtp = document.getElementById("btn-request-transfer-otp");
  const transferOtpHint = document.getElementById("transfer-otp-hint");
  const transferOtpInput = document.getElementById("transfer-otp-input");
  const transferOtpTimerDisplay = document.getElementById("transfer-otp-timer-display");
  const transferOtpStatus = document.getElementById("transfer-otp-status");
  let isTransferOtpRequired = false;
  let transferOtpTimerInterval = null;
  let transferOtpCooldownInterval = null;

  // Step 3 Elements
  const receiptAmountVal = document.getElementById("receipt-amount-val");
  const receiptRefCode = document.getElementById("receipt-ref-code");
  const receiptTimestamp = document.getElementById("receipt-timestamp");
  const receiptSenderAcc = document.getElementById("receipt-sender-acc");
  const receiptSenderName = document.getElementById("receipt-sender-name");
  const receiptRecipientAcc = document.getElementById("receipt-recipient-acc");
  const receiptRecipientName = document.getElementById("receipt-recipient-name");
  const receiptNote = document.getElementById("receipt-note");
  const receiptNewBalance = document.getElementById("receipt-new-balance");
  const copyRefBtn = document.getElementById("copy-ref-btn");
  const printReceiptBtn = document.getElementById("print-receipt-btn");
  const newTransferBtn = document.getElementById("new-transfer-btn");
  const logoutBtn = document.getElementById("logout-btn");

  // State Variables
  let currentBalance = 0.00;
  let senderAccountNumber = "";
  let senderFullName = "";
  let validatedRecipient = null;
  let idempotencyKey = generateUUID();
  let debounceTimer = null;

  // Logout Handler
  if (logoutBtn) {
    logoutBtn.addEventListener("click", async (e) => {
      e.preventDefault();
      try {
        await API.auth.logout();
      } catch (ignored) {}
      sessionStorage.clear();
      window.location.href = "login.html";
    });
  }

  // Helper: Generate UUID v4
  function generateUUID() {
    if (typeof crypto !== "undefined" && crypto.randomUUID) {
      return crypto.randomUUID();
    }
    return "xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx".replace(/[xy]/g, (c) => {
      const r = (Math.random() * 16) | 0;
      const v = c === "x" ? r : (r & 0x3) | 0x8;
      return v.toString(16);
    });
  }

  // 1. Initialize Account & Sender Details
  try {
    let profile = null;
    try {
      const profileRes = await API.user.getProfile();
      if (profileRes && profileRes.data) {
        profile = profileRes.data;
      }
    } catch (e) {
      const sessionRes = await API.auth.checkSession();
      if (sessionRes && sessionRes.data) {
        profile = sessionRes.data;
      }
    }

    if (profile) {
      senderAccountNumber = profile.accountNumber || "";
      senderFullName = profile.fullName || profile.holderName || "Valued Customer";

      const maskedSender = profile.maskedAccountNumber || profile.maskedAccount ||
        (senderAccountNumber.length >= 4 ? "•••• •••• " + senderAccountNumber.slice(-4) : "•••• •••• ••••");

      if (senderAccountDisplay) senderAccountDisplay.textContent = maskedSender;
      if (senderNameDisplay) senderNameDisplay.textContent = senderFullName;

      // Check if user enabled high-security transfer OTP
      isTransferOtpRequired = profile.smsTransferOtpRequired === true;
      if (isTransferOtpRequired && transferOtpGroup) {
        transferOtpGroup.style.display = "block";
        if (profile.maskedPhone && transferOtpHint) {
          transferOtpHint.textContent = `High-security transfer protection is active. A 6-digit SMS code will be sent to ${profile.maskedPhone}.`;
        }
      }
    }

    // Authoritative balance from Java backend
    const balanceRes = await API.account.getBalance();
    if (balanceRes && balanceRes.data) {
      currentBalance = parseFloat(balanceRes.data.balance || 0);
      if (senderBalanceDisplay) {
        senderBalanceDisplay.textContent = Validation.formatCurrency(currentBalance);
      }
    }
  } catch (err) {
    console.error("Initialization error:", err);
    Validation.showToast(err.message || "Failed to load account information.", "error");
  }

  // 2. Recipient Account Real-time Validation (Debounced)
  if (recipientInput) {
    recipientInput.addEventListener("input", () => {
      // Allow only numbers
      recipientInput.value = recipientInput.value.replace(/\D/g, "");
      const val = recipientInput.value.trim();

      clearTimeout(debounceTimer);
      validatedRecipient = null;

      if (val.length === 0) {
        hideRecipientFeedback();
        return;
      }

      if (val.length < 12) {
        showRecipientFeedback("checking", `Entering account number (${val.length}/12 digits)...`);
        return;
      }

      // Check self-transfer immediately on client
      if (val === senderAccountNumber) {
        showRecipientFeedback("invalid", "✕ Cannot transfer money to your own account.");
        return;
      }

      // 12 digits reached -> Trigger server validation
      showRecipientFeedback("checking", "Verifying recipient account in VaultX registry...");
      if (recipientSpinner) recipientSpinner.style.display = "block";

      debounceTimer = setTimeout(async () => {
        try {
          const res = await API.transfers.validateRecipient(val);
          if (res && res.data && res.data.valid) {
            validatedRecipient = res.data;
            showRecipientFeedback(
              "valid",
              `✓ Verified Recipient: <strong>${escapeHtml(res.data.recipientNameMasked)}</strong> (${escapeHtml(res.data.recipientAccountMasked)})`
            );
          } else {
            showRecipientFeedback("invalid", "✕ Recipient account could not be verified.");
          }
        } catch (err) {
          showRecipientFeedback("invalid", `✕ ${err.message || "Recipient not found."}`);
        } finally {
          if (recipientSpinner) recipientSpinner.style.display = "none";
        }
      }, 350);
    });
  }

  function showRecipientFeedback(type, html) {
    if (!recipientFeedback) return;
    recipientFeedback.className = `recipient-feedback ${type}`;
    recipientFeedback.innerHTML = html;
    recipientFeedback.style.display = "flex";
  }

  function hideRecipientFeedback() {
    if (!recipientFeedback) return;
    recipientFeedback.style.display = "none";
    recipientFeedback.innerHTML = "";
  }

  function escapeHtml(str) {
    if (!str) return "";
    return str.replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;").replace(/"/g, "&quot;");
  }

  // 3. Quick Amount Chips
  chipButtons.forEach((btn) => {
    btn.addEventListener("click", () => {
      chipButtons.forEach((b) => b.classList.remove("active"));
      btn.classList.add("active");
      const amt = btn.getAttribute("data-amt");
      if (amountInput) {
        amountInput.value = parseFloat(amt).toFixed(2);
      }
    });
  });

  if (amountInput) {
    amountInput.addEventListener("input", () => {
      chipButtons.forEach((b) => b.classList.remove("active"));
    });
  }

  // 4. Step 1 -> Step 2: Details Form Submission
  if (transferForm) {
    transferForm.addEventListener("submit", async (e) => {
      e.preventDefault();

      const recipientAcc = recipientInput ? recipientInput.value.trim() : "";
      const rawAmt = amountInput ? amountInput.value.trim() : "";
      const note = noteInput ? noteInput.value.trim() : "";

      if (!recipientAcc || recipientAcc.length !== 12) {
        Validation.showToast("Please enter a valid 12-digit recipient account number.", "error");
        recipientInput.focus();
        return;
      }

      if (recipientAcc === senderAccountNumber) {
        Validation.showToast("Cannot transfer funds to your own account.", "error");
        recipientInput.focus();
        return;
      }

      const amtNum = parseFloat(rawAmt);
      if (isNaN(amtNum) || amtNum <= 0) {
        Validation.showToast("Please enter a valid transfer amount greater than ₹0.00.", "error");
        amountInput.focus();
        return;
      }

      if (amtNum > 50000) {
        Validation.showToast("Transfer amount exceeds maximum simulation limit of ₹50,000.00.", "error");
        amountInput.focus();
        return;
      }

      if (amtNum > currentBalance) {
        Validation.showToast(
          `Insufficient available balance. You have ${Validation.formatCurrency(currentBalance)} available.`,
          "error"
        );
        amountInput.focus();
        return;
      }

      // If recipient was not yet verified via debouncer, perform sync verification
      if (!validatedRecipient || validatedRecipient.recipientAccountNumber !== recipientAcc) {
        try {
          if (continueBtn) {
            continueBtn.disabled = true;
            continueBtn.innerHTML = `<span>Verifying...</span>`;
          }
          const res = await API.transfers.validateRecipient(recipientAcc);
          if (res && res.data && res.data.valid) {
            validatedRecipient = res.data;
          } else {
            throw new Error("Invalid recipient account.");
          }
        } catch (err) {
          Validation.showToast(err.message || "Recipient account not found.", "error");
          if (continueBtn) {
            continueBtn.disabled = false;
            continueBtn.innerHTML = `<span>Continue to Review</span><svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><line x1="5" y1="12" x2="19" y2="12"></line><polyline points="12 5 19 12 12 19"></polyline></svg>`;
          }
          return;
        } finally {
          if (continueBtn) {
            continueBtn.disabled = false;
            continueBtn.innerHTML = `<span>Continue to Review</span><svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><line x1="5" y1="12" x2="19" y2="12"></line><polyline points="12 5 19 12 12 19"></polyline></svg>`;
          }
        }
      }

      // Populate Step 2 Review Card
      if (reviewAmountDisplay) reviewAmountDisplay.textContent = Validation.formatCurrency(amtNum);
      if (reviewSenderDisplay) {
        reviewSenderDisplay.textContent = `${senderFullName} (${Validation.maskAccountNumber(senderAccountNumber)})`;
      }
      if (reviewRecipientDisplay) reviewRecipientDisplay.textContent = validatedRecipient.recipientNameMasked;
      if (reviewRecipientAccDisplay) reviewRecipientAccDisplay.textContent = validatedRecipient.recipientAccountMasked;
      if (reviewTotalDebitDisplay) reviewTotalDebitDisplay.textContent = Validation.formatCurrency(amtNum);
      if (reviewNoteDisplay) {
        reviewNoteDisplay.textContent = note.length > 0 ? note : "None";
      }

      // Transition to Step 2
      setStep(2);
      if (pinInput) {
        pinInput.value = "";
        pinInput.focus();
      }
      if (isTransferOtpRequired && transferOtpInput) {
        transferOtpInput.value = "";
      }
    });
  }

  // 5. Back to Step 1 Button
  if (backToStep1Btn) {
    backToStep1Btn.addEventListener("click", () => {
      setStep(1);
    });
  }

  // 6. PIN Visibility Toggle
  let isPinVisible = false;
  if (togglePinBtn && pinInput && pinEyeIcon) {
    togglePinBtn.addEventListener("click", () => {
      isPinVisible = !isPinVisible;
      pinInput.type = isPinVisible ? "text" : "password";
      pinEyeIcon.innerHTML = isPinVisible
        ? `<path d="M17.94 17.94A10.07 10.07 0 0 1 12 20c-7 0-11-8-11-8a18.45 18.45 0 0 1 5.06-5.94M9.9 4.24A9.12 9.12 0 0 1 12 4c7 0 11 8 11 8a18.5 18.5 0 0 1-2.16 3.19m-6.72-1.07a3 3 0 1 1-4.24-4.24"></path><line x1="1" y1="1" x2="23" y2="23"></line>`
        : `<path d="M1 12s4-8 11-8 11 8 11 8-4 8-11 8-11-8-11-8z"></path><circle cx="12" cy="12" r="3"></circle>`;
    });
  }

  // 7. On-Screen Numeric Keypad Toggle & Clicks
  if (toggleKeypadBtn && keypadContainer) {
    toggleKeypadBtn.addEventListener("click", () => {
      const isVisible = keypadContainer.style.display === "grid";
      keypadContainer.style.display = isVisible ? "none" : "grid";
      toggleKeypadBtn.textContent = isVisible ? "Show Numeric Keypad" : "Hide Numeric Keypad";
    });

    keypadContainer.querySelectorAll(".keypad-btn").forEach((btn) => {
      btn.addEventListener("click", () => {
        if (!pinInput) return;
        const key = btn.getAttribute("data-key");
        const action = btn.getAttribute("data-action");

        if (key !== null) {
          if (pinInput.value.length < 4) {
            pinInput.value += key;
          }
        } else if (action === "clear") {
          pinInput.value = "";
        } else if (action === "backspace") {
          pinInput.value = pinInput.value.slice(0, -1);
        }
        pinInput.focus();
      });
    });
  }

  // Request Transfer OTP
  if (btnRequestTransferOtp) {
    btnRequestTransferOtp.addEventListener("click", async () => {
      const recipientAcc = recipientInput ? recipientInput.value.trim() : "";
      const amtVal = amountInput ? parseFloat(amountInput.value.trim()) : 0;
      btnRequestTransferOtp.disabled = true;
      btnRequestTransferOtp.textContent = "Sending...";

      try {
        const res = await API.transfers.requestOtp({ amount: amtVal, recipientAccountNumber: recipientAcc });
        Validation.showToast(res.message || "Transfer verification code sent via SMS!", "success");
        if (transferOtpStatus) transferOtpStatus.textContent = "Code Sent";
        if (transferOtpInput) transferOtpInput.focus();
        startTransferOtpTimers(res.data ? res.data.expiresInSeconds : 300, res.data ? res.data.cooldownSeconds : 60);
      } catch (err) {
        Validation.showToast(err.message || "Failed to dispatch transfer OTP.", "error");
        btnRequestTransferOtp.disabled = false;
        btnRequestTransferOtp.textContent = "Send OTP";
      }
    });
  }

  function startTransferOtpTimers(expirySeconds = 300, cooldownSeconds = 60) {
    clearInterval(transferOtpTimerInterval);
    clearInterval(transferOtpCooldownInterval);

    if (transferOtpTimerDisplay) {
      transferOtpTimerDisplay.style.display = "inline";
    }

    let remain = expirySeconds;
    const updateExpiry = () => {
      const m = Math.floor(remain / 60);
      const s = remain % 60;
      if (transferOtpTimerDisplay) {
        transferOtpTimerDisplay.innerHTML = `Expires in: <strong>${String(m).padStart(2, '0')}:${String(s).padStart(2, '0')}</strong>`;
      }
      if (remain <= 0) {
        clearInterval(transferOtpTimerInterval);
        if (transferOtpTimerDisplay) {
          transferOtpTimerDisplay.innerHTML = `<span style="color: var(--danger);">Code expired.</span>`;
        }
      }
      remain--;
    };
    updateExpiry();
    transferOtpTimerInterval = setInterval(updateExpiry, 1000);

    let cd = cooldownSeconds;
    if (btnRequestTransferOtp) {
      btnRequestTransferOtp.disabled = true;
      const updateCd = () => {
        if (cd <= 0) {
          clearInterval(transferOtpCooldownInterval);
          btnRequestTransferOtp.disabled = false;
          btnRequestTransferOtp.textContent = "Resend OTP";
        } else {
          btnRequestTransferOtp.textContent = `Resend in ${cd}s`;
          cd--;
        }
      };
      updateCd();
      transferOtpCooldownInterval = setInterval(updateCd, 1000);
    }
  }

  // 8. Step 2 -> Step 3: PIN Authorization & Execution
  if (authForm) {
    authForm.addEventListener("submit", async (e) => {
      e.preventDefault();

      const pin = pinInput ? pinInput.value.trim() : "";
      if (!pin || pin.length !== 4 || !/^\d{4}$/.test(pin)) {
        Validation.showToast("Please enter your complete 4-digit ATM PIN.", "error");
        if (pinInput) pinInput.focus();
        return;
      }

      if (isTransferOtpRequired) {
        const otp = transferOtpInput ? transferOtpInput.value.trim() : "";
        if (!otp || !/^\d{6}$/.test(otp)) {
          Validation.showToast("Please enter the 6-digit SMS verification code to authorize this transfer.", "error");
          if (transferOtpInput) transferOtpInput.focus();
          return;
        }
      }

      const recipientAcc = recipientInput.value.trim();
      const amount = parseFloat(amountInput.value.trim());
      const note = noteInput ? noteInput.value.trim() : "";

      // Disable button and show spinner
      if (confirmBtn) {
        confirmBtn.disabled = true;
        confirmBtn.innerHTML = `
          <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" class="spin"><circle cx="12" cy="12" r="10"></circle><path d="M12 6v6l4 2"></path></svg>
          <span>Settling Transfer...</span>
        `;
      }

      try {
        const payload = {
          recipientAccountNumber: recipientAcc,
          amount,
          pin,
          note,
          idempotencyKey
        };
        if (isTransferOtpRequired && transferOtpInput) {
          payload.otp = transferOtpInput.value.trim();
        }

        const res = await API.transfers.executeTransfer(payload);

        if (res && res.data) {
          const receipt = res.data;

          // Populate Step 3 Receipt Card
          if (receiptAmountVal) {
            receiptAmountVal.textContent = `-${Validation.formatCurrency(receipt.amount || amount)}`;
          }
          if (receiptRefCode) {
            receiptRefCode.textContent = receipt.referenceNumber || "TXF-2026-000000";
          }
          if (receiptTimestamp) {
            receiptTimestamp.textContent = receipt.timestamp || new Date().toLocaleString();
          }
          if (receiptSenderAcc) {
            receiptSenderAcc.textContent = receipt.senderAccountNumber || Validation.maskAccountNumber(senderAccountNumber);
          }
          if (receiptSenderName) {
            receiptSenderName.textContent = receipt.senderName || senderFullName;
          }
          if (receiptRecipientAcc) {
            receiptRecipientAcc.textContent = receipt.recipientAccountNumber || (validatedRecipient ? validatedRecipient.recipientAccountMasked : "•••• •••• ••••");
          }
          if (receiptRecipientName) {
            receiptRecipientName.textContent = receipt.recipientName || (validatedRecipient ? validatedRecipient.recipientNameMasked : "Recipient");
          }
          if (receiptNote) {
            receiptNote.textContent = receipt.note && receipt.note.length > 0 ? receipt.note : "None";
          }
          if (receiptNewBalance) {
            receiptNewBalance.textContent = Validation.formatCurrency(receipt.updatedBalance || (currentBalance - amount));
          }

          const digitalReceiptBtn = document.getElementById("btn-view-digital-receipt");
          if (digitalReceiptBtn && receipt.referenceNumber) {
            digitalReceiptBtn.href = `receipt.html?reference=${encodeURIComponent(receipt.referenceNumber)}`;
          }

          // Update current cached balance
          currentBalance = parseFloat(receipt.updatedBalance || (currentBalance - amount));
          if (senderBalanceDisplay) {
            senderBalanceDisplay.textContent = Validation.formatCurrency(currentBalance);
          }

          // Transition to Step 3
          setStep(3);
          Validation.showToast("Transfer completed successfully!", "success");
        } else {
          throw new Error("No receipt received from server.");
        }

      } catch (err) {
        console.error("Transfer execution failure:", err);
        Validation.showToast(err.message || "Transfer failed. Please check your PIN and try again.", "error");

        if (confirmBtn) {
          confirmBtn.disabled = false;
          confirmBtn.innerHTML = `
            <span>Confirm & Transfer</span>
            <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><polyline points="20 6 9 17 4 12"></polyline></svg>
          `;
        }

        if (pinInput) {
          pinInput.value = "";
          pinInput.focus();
        }
      }
    });
  }

  // 9. Step 3 Actions: Copy Reference, Print, Make New Transfer
  if (copyRefBtn && receiptRefCode) {
    copyRefBtn.addEventListener("click", async () => {
      try {
        await navigator.clipboard.writeText(receiptRefCode.textContent.trim());
        Validation.showToast("Transaction reference copied to clipboard!", "success");
      } catch (e) {
        // Fallback copy
        const temp = document.createElement("input");
        temp.value = receiptRefCode.textContent.trim();
        document.body.appendChild(temp);
        temp.select();
        document.execCommand("copy");
        document.body.removeChild(temp);
        Validation.showToast("Transaction reference copied!", "success");
      }
    });
  }

  if (printReceiptBtn) {
    printReceiptBtn.addEventListener("click", () => {
      window.print();
    });
  }

  if (newTransferBtn) {
    newTransferBtn.addEventListener("click", () => {
      // Reset form and generate fresh idempotency key
      idempotencyKey = generateUUID();
      validatedRecipient = null;
      if (recipientInput) recipientInput.value = "";
      if (amountInput) amountInput.value = "";
      if (noteInput) noteInput.value = "";
      if (pinInput) pinInput.value = "";
      hideRecipientFeedback();
      chipButtons.forEach((b) => b.classList.remove("active"));

      if (confirmBtn) {
        confirmBtn.disabled = false;
        confirmBtn.innerHTML = `
          <span>Confirm & Transfer</span>
          <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><polyline points="20 6 9 17 4 12"></polyline></svg>
        `;
      }

      setStep(1);
    });
  }

  // Stepper Transition Manager
  function setStep(step) {
    // Reset stepper UI
    stepNode1.classList.remove("active", "completed");
    stepNode2.classList.remove("active", "completed");
    stepNode3.classList.remove("active", "completed");

    step1Panel.style.display = "none";
    step2Panel.style.display = "none";
    step3Panel.style.display = "none";

    if (step === 1) {
      stepNode1.classList.add("active");
      if (progressBar) progressBar.style.width = "0%";
      step1Panel.style.display = "block";
    } else if (step === 2) {
      stepNode1.classList.add("completed");
      stepNode2.classList.add("active");
      if (progressBar) progressBar.style.width = "50%";
      step2Panel.style.display = "block";
    } else if (step === 3) {
      stepNode1.classList.add("completed");
      stepNode2.classList.add("completed");
      stepNode3.classList.add("active");
      if (progressBar) progressBar.style.width = "100%";
      step3Panel.style.display = "block";
    }
    window.scrollTo({ top: 0, behavior: "smooth" });
  }

  // Reactive listener for currency selector changes
  window.addEventListener("vaultx:currency-changed", () => {
    if (senderBalanceDisplay) {
      senderBalanceDisplay.textContent = Validation.formatCurrency(currentBalance);
    }
  });
});

