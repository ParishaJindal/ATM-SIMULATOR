/**
 * VaultX ATM Simulation System - Reusable Transaction ATM PIN Verification Modal
 * Enforces masked 4-digit PIN entry before executing protected banking transactions.
 * Security rules:
 *  - Never stores entered PIN in localStorage, sessionStorage, cookies, or logs.
 *  - Clears PIN input immediately after submission, rejection, or cancellation.
 *  - Prevents duplicate submissions via synchronous in-flight locking and per-transaction idempotency keys.
 *  - Synchronizes with backend 3-attempt PIN lockout and automatic logout.
 */

window.VaultxPinModal = (() => {
  const MODAL_ID = "vx-pin-verify-modal";
  let initialized = false;
  let activeOptions = null;
  let inFlight = false;
  let isLockedOut = false;

  function generateUUID() {
    if (window.crypto && typeof window.crypto.randomUUID === "function") {
      return window.crypto.randomUUID();
    }
    return "xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx".replace(/[xy]/g, (c) => {
      const r = (Math.random() * 16) | 0;
      const v = c === "x" ? r : (r & 0x3) | 0x8;
      return v.toString(16);
    });
  }

  function ensureDom() {
    if (initialized && document.getElementById(MODAL_ID)) {
      return;
    }

    const wrapper = document.createElement("div");
    wrapper.id = MODAL_ID;
    wrapper.className = "modal-overlay";
    wrapper.setAttribute("role", "dialog");
    wrapper.setAttribute("aria-modal", "true");
    wrapper.setAttribute("aria-labelledby", "vx-pin-modal-title");
    wrapper.innerHTML = `
      <div class="modal-content pin-modal-box">
        <div class="pin-modal-header">
          <div class="pin-modal-icon" aria-hidden="true">
            <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2">
              <rect x="3" y="11" width="18" height="11" rx="2" ry="2"></rect>
              <path d="M7 11V7a5 5 0 0 1 10 0v4"></path>
            </svg>
          </div>
          <div>
            <h3 id="vx-pin-modal-title" class="pin-modal-title">Authorize Transaction</h3>
            <p id="vx-pin-modal-subtitle" class="pin-modal-subtitle">Enter your 4-digit ATM PIN to continue.</p>
          </div>
        </div>

        <div class="pin-modal-summary">
          <span id="vx-pin-summary-label" class="pin-modal-summary-label">Operation</span>
          <span id="vx-pin-summary-value" class="pin-modal-summary-value">--</span>
        </div>

        <form id="vx-pin-modal-form" novalidate autocomplete="off">
          <div class="pin-modal-field">
            <label for="vx-pin-modal-input" class="pin-modal-label">4-Digit ATM PIN</label>
            <div class="pin-modal-input-wrap">
              <input
                type="password"
                id="vx-pin-modal-input"
                class="pin-modal-input"
                maxlength="4"
                inputmode="numeric"
                pattern="[0-9]*"
                autocomplete="off"
                placeholder="••••"
                aria-required="true"
              >
              <button
                type="button"
                id="vx-pin-modal-eye"
                class="pin-modal-eye"
                title="Show or hide PIN"
                aria-label="Toggle PIN visibility"
              >
                <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2">
                  <path d="M1 12s4-8 11-8 11 8 11 8-4 8-11 8-11-8-11-8z"></path>
                  <circle cx="12" cy="12" r="3"></circle>
                </svg>
              </button>
            </div>
            <div class="pin-modal-attempts">
              <span>Protected by 3-attempt security</span>
              <span id="vx-pin-attempts-text">Attempts remaining: <strong>3 of 3</strong></span>
            </div>
          </div>

          <div id="vx-pin-modal-alert" class="pin-modal-alert" role="alert"></div>

          <div class="pin-modal-actions">
            <button type="button" id="vx-pin-cancel-btn" class="btn-secondary">Cancel</button>
            <button type="submit" id="vx-pin-confirm-btn" class="btn-primary">Confirm</button>
          </div>
        </form>
      </div>
    `;

    document.body.appendChild(wrapper);
    initialized = true;
    bindEvents();
  }

  function getRefs() {
    return {
      overlay: document.getElementById(MODAL_ID),
      title: document.getElementById("vx-pin-modal-title"),
      subtitle: document.getElementById("vx-pin-modal-subtitle"),
      summaryLabel: document.getElementById("vx-pin-summary-label"),
      summaryValue: document.getElementById("vx-pin-summary-value"),
      form: document.getElementById("vx-pin-modal-form"),
      input: document.getElementById("vx-pin-modal-input"),
      eyeBtn: document.getElementById("vx-pin-modal-eye"),
      attemptsText: document.getElementById("vx-pin-attempts-text"),
      alertBox: document.getElementById("vx-pin-modal-alert"),
      cancelBtn: document.getElementById("vx-pin-cancel-btn"),
      confirmBtn: document.getElementById("vx-pin-confirm-btn")
    };
  }

  function resetEyeMask(refs) {
    if (!refs.input || !refs.eyeBtn) return;
    refs.input.type = "password";
    refs.eyeBtn.innerHTML = `
      <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2">
        <path d="M1 12s4-8 11-8 11 8 11 8-4 8-11 8-11-8-11-8z"></path>
        <circle cx="12" cy="12" r="3"></circle>
      </svg>
    `;
  }

  function clearAlert(refs) {
    if (!refs.alertBox) return;
    refs.alertBox.textContent = "";
    refs.alertBox.classList.remove("visible");
  }

  function showAlert(refs, message) {
    if (!refs.alertBox) return;
    refs.alertBox.textContent = message;
    refs.alertBox.classList.add("visible");
  }

  function updateAttemptsText(refs, remaining, max = 3) {
    if (!refs.attemptsText) return;
    const rem = Math.max(0, Number(remaining ?? max));
    refs.attemptsText.innerHTML = `Attempts remaining: <strong>${rem} of ${max}</strong>`;
  }

  async function syncPinAttempts(refs) {
    if (!window.API || !API.security || typeof API.security.getPinAttempts !== "function") return;
    try {
      const res = await API.security.getPinAttempts();
      if (res && res.data) {
        updateAttemptsText(refs, res.data.remainingAttempts ?? 3, res.data.maxAttempts ?? 3);
      }
    } catch {
      // Fail gracefully without exposing details
    }
  }

  function closeModal(cancelled = false) {
    const refs = getRefs();
    if (refs.input) {
      refs.input.value = "";
      refs.input.disabled = false;
    }
    resetEyeMask(refs);
    clearAlert(refs);
    inFlight = false;
    isLockedOut = false;

    if (refs.confirmBtn) {
      refs.confirmBtn.disabled = false;
      refs.confirmBtn.textContent = "Confirm";
    }
    if (refs.cancelBtn) {
      refs.cancelBtn.disabled = false;
    }
    if (refs.overlay) {
      refs.overlay.classList.remove("active");
    }

    const opts = activeOptions;
    activeOptions = null;
    if (cancelled && opts && typeof opts.onCancel === "function") {
      opts.onCancel();
    }
  }

  function bindEvents() {
    const refs = getRefs();

    if (refs.input) {
      refs.input.addEventListener("input", () => {
        refs.input.value = refs.input.value.replace(/\D/g, "").slice(0, 4);
        if (refs.input.value.length > 0 && refs.alertBox.classList.contains("visible")) {
          clearAlert(refs);
        }
      });
    }

    if (refs.eyeBtn && refs.input) {
      refs.eyeBtn.addEventListener("click", () => {
        if (isLockedOut) return;
        const isMasked = refs.input.type === "password";
        refs.input.type = isMasked ? "text" : "password";
        refs.eyeBtn.innerHTML = isMasked
          ? `<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M17.94 17.94A10.07 10.07 0 0 1 12 20c-7 0-11-8-11-8a18.45 18.45 0 0 1 5.06-5.94M9.9 4.24A9.12 9.12 0 0 1 12 4c7 0 11 8 11 8a18.5 18.5 0 0 1-2.16 3.19m-6.72-1.07a3 3 0 1 1-4.24-4.24"></path><line x1="1" y1="1" x2="23" y2="23"></line></svg>`
          : `<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M1 12s4-8 11-8 11 8 11 8-4 8-11 8-11-8-11-8z"></path><circle cx="12" cy="12" r="3"></circle></svg>`;
      });
    }

    if (refs.cancelBtn) {
      refs.cancelBtn.addEventListener("click", () => {
        if (inFlight || isLockedOut) return;
        closeModal(true);
      });
    }

    document.addEventListener("keydown", (e) => {
      if (e.key === "Escape" && refs.overlay && refs.overlay.classList.contains("active")) {
        if (!inFlight && !isLockedOut) {
          closeModal(true);
        }
      }
    });

    if (refs.form) {
      refs.form.addEventListener("submit", async (e) => {
        e.preventDefault();
        if (inFlight || isLockedOut || !activeOptions) return;

        const enteredPin = refs.input ? refs.input.value.trim() : "";
        if (!enteredPin) {
          showAlert(refs, "Please enter your 4-digit ATM PIN.");
          if (refs.input) refs.input.focus();
          return;
        }
        if (!/^\d{4}$/.test(enteredPin)) {
          showAlert(refs, "ATM PIN must be exactly 4 numeric digits.");
          if (refs.input) {
            refs.input.value = "";
            refs.input.focus();
          }
          return;
        }

        // Synchronous double-submit guard
        inFlight = true;
        clearAlert(refs);
        if (refs.input) {
          refs.input.value = "";
          refs.input.disabled = true;
        }
        resetEyeMask(refs);
        if (refs.confirmBtn) {
          refs.confirmBtn.disabled = true;
          refs.confirmBtn.textContent = "Verifying...";
        }
        if (refs.cancelBtn) {
          refs.cancelBtn.disabled = true;
        }

        const currentOpts = activeOptions;
        try {
          await currentOpts.onConfirm({
            pin: enteredPin,
            idempotencyKey: currentOpts.idempotencyKey
          });
          closeModal(false);
        } catch (err) {
          inFlight = false;
          const details = (err && err.details) || {};

          if (details.loggedOut === true) {
            isLockedOut = true;
            const lockoutMsg = (err && err.message) || "Maximum incorrect PIN attempts reached. For your security, you have been logged out.";
            updateAttemptsText(refs, 0, details.maxAttempts || 3);
            showAlert(refs, lockoutMsg);
            if (refs.confirmBtn) {
              refs.confirmBtn.disabled = true;
              refs.confirmBtn.textContent = "Session Terminated";
            }
            if (refs.cancelBtn) refs.cancelBtn.disabled = true;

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
            updateAttemptsText(refs, details.remainingAttempts ?? 0, details.maxAttempts || 3);
          }

          showAlert(refs, (err && err.message) || "PIN verification failed. Please try again.");
          if (refs.input) {
            refs.input.disabled = false;
            refs.input.value = "";
            refs.input.focus();
          }
          if (refs.confirmBtn) {
            refs.confirmBtn.disabled = false;
            refs.confirmBtn.textContent = currentOpts.confirmLabel || "Confirm";
          }
          if (refs.cancelBtn) {
            refs.cancelBtn.disabled = false;
          }

          if (typeof currentOpts.onError === "function") {
            currentOpts.onError(err);
          }
        }
      });
    }
  }

  function open(options = {}) {
    ensureDom();
    const refs = getRefs();

    inFlight = false;
    isLockedOut = false;
    activeOptions = {
      ...options,
      idempotencyKey: options.idempotencyKey || generateUUID()
    };

    if (refs.title) refs.title.textContent = options.title || "Authorize Transaction";
    if (refs.subtitle) refs.subtitle.textContent = options.subtitle || "Enter your 4-digit ATM PIN to complete this transaction.";
    if (refs.summaryLabel) refs.summaryLabel.textContent = options.summaryLabel || "Transaction";
    if (refs.summaryValue) refs.summaryValue.textContent = options.summaryValue || "--";
    if (refs.confirmBtn) {
      refs.confirmBtn.disabled = false;
      refs.confirmBtn.textContent = options.confirmLabel || "Confirm";
    }
    if (refs.cancelBtn) refs.cancelBtn.disabled = false;
    if (refs.input) {
      refs.input.disabled = false;
      refs.input.value = "";
    }
    resetEyeMask(refs);
    clearAlert(refs);
    updateAttemptsText(refs, 3, 3);
    syncPinAttempts(refs);

    if (refs.overlay) {
      refs.overlay.classList.add("active");
    }
    setTimeout(() => {
      if (refs.input) refs.input.focus();
    }, 60);
  }

  return {
    open,
    close: () => closeModal(true)
  };
})();
