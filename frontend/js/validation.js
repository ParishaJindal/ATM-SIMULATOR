/**
 * ATM Simulation System - Client-side Validation & UI Helper Library
 * Course: Programming in Java (25CSE0202)
 */

const Validation = {
  /**
   * Validates account number (12 digits, digits only).
   */
  isValidAccountNumber(accNum) {
    if (!accNum) return false;
    const clean = accNum.toString().trim();
    return /^\d{12}$/.test(clean);
  },

  /**
   * Validates 4-digit PIN.
   */
  isValidPin(pin) {
    if (!pin) return false;
    const clean = pin.toString().trim();
    return /^\d{4}$/.test(clean);
  },

  /**
   * Validates positive monetary amount.
   */
  isValidAmount(amt) {
    if (amt === null || amt === undefined) return false;
    const num = parseFloat(amt);
    if (isNaN(num) || !isFinite(num)) return false;
    if (num <= 0 || num > 50000) return false;
    // Check up to 2 decimal places
    return /^\d+(\.\d{1,2})?$/.test(amt.toString().trim());
  },

  /**
   * Formats decimal numbers to standard currency string (defaults to INR ₹X,XX,XXX.XX).
   * Integrates seamlessly with Currency manager for live display conversions.
   */
  formatCurrency(value, currencyCode) {
    if (typeof Currency !== "undefined" && Currency.format) {
      return Currency.format(value, currencyCode);
    }
    const num = parseFloat(value);
    if (isNaN(num)) return "₹0.00";
    return new Intl.NumberFormat("en-IN", {
      style: "currency",
      currency: "INR",
      minimumFractionDigits: 2,
      maximumFractionDigits: 2
    }).format(num);
  },

  /**
   * Masks account number showing only last 4 digits (•••• •••• XXXX).
   */
  maskAccountNumber(accNum) {
    if (!accNum || accNum.length < 4) return "••••";
    const str = accNum.toString().trim();
    const last4 = str.slice(-4);
    return `•••• •••• ${last4}`;
  },

  /**
   * Validates standard Indian 10-digit mobile number (+91 optional, starts with 6, 7, 8, 9).
   */
  isValidIndianMobile(phone) {
    if (!phone) return false;
    const digits = phone.toString().replace(/\D/g, "");
    if (digits.length === 10) {
      return /^[6-9]\d{9}$/.test(digits);
    }
    if (digits.length === 11 && digits.startsWith("0")) {
      return /^[6-9]\d{9}$/.test(digits.substring(1));
    }
    if (digits.length === 12 && digits.startsWith("91")) {
      return /^[6-9]\d{9}$/.test(digits.substring(2));
    }
    return false;
  },

  /**
   * Normalizes Indian mobile number to E.164 +91XXXXXXXXXX.
   */
  normalizeIndianMobile(phone) {
    if (!phone) return "";
    const digits = phone.toString().replace(/\D/g, "");
    if (digits.length === 10) return `+91${digits}`;
    if (digits.length === 11 && digits.startsWith("0")) return `+91${digits.substring(1)}`;
    if (digits.length === 12 && digits.startsWith("91")) return `+91${digits.substring(2)}`;
    return phone.toString().trim();
  },

  /**
   * Masks mobile number showing +91 ******4321.
   */
  maskMobile(phone) {
    if (!phone) return "";
    const clean = phone.toString().trim();
    if (clean.length < 4) return clean;
    const last4 = clean.slice(-4);
    return `+91 ******${last4}`;
  },

  /**
   * Displays non-blocking, accessible toast notifications.
   */
  showToast(message, type = "success", duration = 4000) {
    let container = document.getElementById("toast-container");
    if (!container) {
      container = document.createElement("div");
      container.id = "toast-container";
      document.body.appendChild(container);
    }

    const toast = document.createElement("div");
    toast.className = `toast toast-${type}`;

    let iconSvg = "";
    if (type === "success") {
      iconSvg = `<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" style="color: var(--success); flex-shrink: 0;" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M22 11.08V12a10 10 0 1 1-5.93-9.14"></path><polyline points="22 4 12 14.01 9 11.01"></polyline></svg>`;
    } else if (type === "error") {
      iconSvg = `<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" style="color: var(--danger); flex-shrink: 0;" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><circle cx="12" cy="12" r="10"></circle><line x1="15" y1="9" x2="9" y2="15"></line><line x1="9" y1="9" x2="15" y2="15"></line></svg>`;
    } else {
      iconSvg = `<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" style="color: var(--accent); flex-shrink: 0;" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><circle cx="12" cy="12" r="10"></circle><line x1="12" y1="8" x2="12" y2="12"></line><line x1="12" y1="16" x2="12.01" y2="16"></line></svg>`;
    }

    toast.innerHTML = `${iconSvg}<span>${message}</span>`;
    container.appendChild(toast);

    setTimeout(() => {
      toast.style.opacity = "0";
      toast.style.transform = "translateY(20px)";
      toast.style.transition = "all 0.3s ease";
      setTimeout(() => toast.remove(), 300);
    }, duration);
  }
};

