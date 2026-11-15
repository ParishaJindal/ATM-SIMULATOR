/**
 * ATM Simulation System - Account Balance Page Logic (balance.js)
 * Course: Programming in Java (25CSE0202)
 */

document.addEventListener("DOMContentLoaded", async () => {
  const balanceAmountEl = document.getElementById("balance-amount");
  const holderNameEl = document.getElementById("balance-holder-name");
  const maskedAccountEl = document.getElementById("balance-account-number");
  const accountTypeEl = document.getElementById("balance-account-type");
  const accountStatusEl = document.getElementById("balance-status");
  const timestampEl = document.getElementById("balance-timestamp");
  const refreshBtn = document.getElementById("refresh-balance-btn");
  const printBtn = document.getElementById("print-balance-btn");
  const toggleBalanceBtn = document.getElementById("toggle-balance-btn");
  const balanceEyeIcon = document.getElementById("balance-eye-icon");
  const logoutBtn = document.getElementById("logout-btn");

  let actualBalance = "0.00";
  let isBalanceHidden = false;

  if (logoutBtn) {
    logoutBtn.addEventListener("click", (e) => {
      e.preventDefault();
      handleLogout();
    });
  }

  async function fetchBalance() {
    try {
      if (refreshBtn) refreshBtn.disabled = true;

      const response = await API.account.getBalance();
      const data = response.data;

      if (data) {
        actualBalance = parseFloat(data.balance || 0).toFixed(2);
        updateBalanceDisplay();

        if (holderNameEl) holderNameEl.textContent = data.holderName;
        if (maskedAccountEl) maskedAccountEl.textContent = data.maskedAccount;
        if (accountTypeEl) accountTypeEl.textContent = data.accountType || "VaultX Standard Savings";
        if (accountStatusEl) {
          accountStatusEl.textContent = data.accountStatus;
          accountStatusEl.className = `badge-pill ${data.accountStatus === "ACTIVE" ? "badge-deposit" : "badge-withdrawal"}`;
        }
        if (timestampEl) {
          timestampEl.textContent = new Date().toLocaleString();
        }
        Validation.showToast("Account balance refreshed from server.", "success");
      }
    } catch (err) {
      console.error("Failed to fetch balance:", err);
      Validation.showToast(err.message || "Error retrieving balance.", "error");
    } finally {
      if (refreshBtn) refreshBtn.disabled = false;
    }
  }

  if (toggleBalanceBtn) {
    toggleBalanceBtn.addEventListener("click", () => {
      isBalanceHidden = !isBalanceHidden;
      updateBalanceDisplay();
    });
  }

  function updateBalanceDisplay() {
    if (!balanceAmountEl) return;
    const currCode = typeof Currency !== "undefined" ? Currency.getPreferredCurrency() : "INR";
    const currInfo = typeof Currency !== "undefined" ? Currency.getCurrencyInfo(currCode) : { symbol: "₹" };

    const symbolEl = document.getElementById("balance-currency-symbol");
    if (symbolEl) {
      symbolEl.textContent = currInfo.symbol;
    }

    if (isBalanceHidden) {
      balanceAmountEl.textContent = "••••••";
      if (balanceEyeIcon) {
        balanceEyeIcon.innerHTML = `<path d="M17.94 17.94A10.07 10.07 0 0 1 12 20c-7 0-11-8-11-8a18.45 18.45 0 0 1 5.06-5.94M9.9 4.24A9.12 9.12 0 0 1 12 4c7 0 11 8 11 8a18.5 18.5 0 0 1-2.16 3.19m-6.72-1.07a3 3 0 1 1-4.24-4.24"></path><line x1="1" y1="1" x2="23" y2="23"></line>`;
      }
    } else {
      const convertedVal = typeof Currency !== "undefined" ? Currency.convert(actualBalance, currCode) : Number(actualBalance);
      if (currCode === "INR") {
        balanceAmountEl.textContent = Number(convertedVal).toLocaleString("en-IN", {
          minimumFractionDigits: 2,
          maximumFractionDigits: 2
        });
      } else {
        balanceAmountEl.textContent = Number(convertedVal).toLocaleString("en-US", {
          minimumFractionDigits: 2,
          maximumFractionDigits: 2
        });
      }
      if (balanceEyeIcon) {
        balanceEyeIcon.innerHTML = `<path d="M1 12s4-8 11-8 11 8 11 8-4 8-11 8-11-8-11-8z"></path><circle cx="12" cy="12" r="3"></circle>`;
      }
    }

    // Update optional conversion notice banner
    const noteEl = document.getElementById("balance-conversion-note");
    if (noteEl) {
      if (currCode !== "INR" && !isBalanceHidden) {
        const baseFormatted = typeof Currency !== "undefined" ? Currency.formatBase(actualBalance) : `₹${actualBalance}`;
        const rateText = typeof Currency !== "undefined" ? Currency.getRateText(currCode) : "";
        noteEl.innerHTML = `<span><strong>Approximate Display:</strong> Converted from base ledger balance <strong>${baseFormatted}</strong> (${rateText})</span>`;
        noteEl.style.display = "flex";
      } else {
        noteEl.style.display = "none";
      }
    }
  }

  // Reactive listener for currency selector changes
  window.addEventListener("vaultx:currency-changed", () => {
    updateBalanceDisplay();
  });

  if (refreshBtn) {
    refreshBtn.addEventListener("click", fetchBalance);
  }

  if (printBtn) {
    printBtn.addEventListener("click", () => {
      window.print();
    });
  }

  // Initial load
  await fetchBalance();
});

