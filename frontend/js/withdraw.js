/**
 * ATM Simulation System - Withdrawal Controller (withdraw.js)
 * Course: Programming in Java (25CSE0202)
 * All monetary calculations and balance validations executed strictly by Java backend.
 */

document.addEventListener("DOMContentLoaded", async () => {
  const withdrawForm = document.getElementById("withdraw-form");
  const amountInput = document.getElementById("withdraw-amount");
  const quickAmountBtns = document.querySelectorAll(".quick-amount-btn");
  const currentBalanceEl = document.getElementById("current-balance-preview");
  const submitBtn = document.getElementById("withdraw-submit-btn");
  const receiptModal = document.getElementById("receipt-modal");
  const receiptTxIdEl = document.getElementById("receipt-tx-id");
  const receiptAmountEl = document.getElementById("receipt-amount");
  const receiptNewBalanceEl = document.getElementById("receipt-new-balance");
  const receiptTimestampEl = document.getElementById("receipt-timestamp");
  const closeReceiptBtn = document.getElementById("close-receipt-btn");
  const logoutBtn = document.getElementById("logout-btn");

  let serverBalance = 0;

  if (logoutBtn) {
    logoutBtn.addEventListener("click", (e) => {
      e.preventDefault();
      handleLogout();
    });
  }

  // Fetch current verified balance from Core Java backend
  async function loadBalance() {
    try {
      const res = await API.account.getBalance();
      if (res.data) {
        serverBalance = parseFloat(res.data.balance);
        if (currentBalanceEl) {
          currentBalanceEl.textContent = Validation.formatCurrency(serverBalance);
        }
      }
    } catch (err) {
      console.error("Failed to load initial balance:", err);
    }
  }

  await loadBalance();

  // Quick Amount Buttons click handler
  quickAmountBtns.forEach(btn => {
    btn.addEventListener("click", () => {
      const val = btn.getAttribute("data-amount");
      if (amountInput) {
        amountInput.value = val;
        amountInput.focus();
      }
    });
  });

  // Handle Form Submission
  if (withdrawForm) {
    withdrawForm.addEventListener("submit", async (e) => {
      e.preventDefault();

      const rawAmount = amountInput.value.trim();

      // Client-side format validation
      if (!Validation.isValidAmount(rawAmount)) {
        Validation.showToast("Please enter a valid positive withdrawal amount.", "error");
        amountInput.focus();
        return;
      }

      const numAmount = parseFloat(rawAmount);

      // Client-side advisory check
      if (numAmount > serverBalance) {
        Validation.showToast(`Insufficient funds! Your balance is ${Validation.formatCurrency(serverBalance)}.`, "error");
        return;
      }

      VaultxPinModal.open({
        title: "Confirm Cash Withdrawal",
        subtitle: "Enter your 4-digit ATM PIN to authorize cash dispensing.",
        summaryLabel: "Withdrawal Amount",
        summaryValue: Validation.formatCurrency(numAmount),
        confirmLabel: "Confirm Withdrawal",
        onConfirm: async ({ pin, idempotencyKey }) => {
          submitBtn.disabled = true;
          submitBtn.textContent = "Dispensing Cash & Verifying Funds...";

          try {
            // Delegate entire PIN-verified atomic withdrawal to Core Java backend
            const response = await API.account.withdraw(rawAmount, pin, idempotencyKey);
            const data = response.data;

            // Populate receipt modal with backend-verified data
            const refNumber = data.referenceNumber || `VX-20261105-${String(data.transactionId).padStart(6, '0')}`;
            if (receiptTxIdEl) receiptTxIdEl.textContent = refNumber;
            if (receiptAmountEl) receiptAmountEl.textContent = Validation.formatCurrency(data.amount);
            if (receiptNewBalanceEl) receiptNewBalanceEl.textContent = Validation.formatCurrency(data.newBalance);
            if (receiptTimestampEl) receiptTimestampEl.textContent = data.timestamp;

            const viewOfficialBtn = document.getElementById("view-official-receipt-btn");
            if (viewOfficialBtn) {
              viewOfficialBtn.href = `receipt.html?reference=${encodeURIComponent(refNumber)}`;
            }

            // Update local balance tracker
            serverBalance = parseFloat(data.newBalance);
            if (currentBalanceEl) {
              currentBalanceEl.textContent = Validation.formatCurrency(serverBalance);
            }

            // Show Receipt Modal
            if (receiptModal) {
              receiptModal.classList.add("active");
            }

            Validation.showToast(response.message || "Withdrawal completed successfully!", "success");

            // Clear input
            amountInput.value = "";
          } catch (err) {
            console.error("Withdrawal transaction error:", err);
            if (!(err.details && (err.details.pinError || err.details.loggedOut))) {
              Validation.showToast(err.message || "Withdrawal failed.", "error");
            }
            throw err;
          } finally {
            submitBtn.disabled = false;
            submitBtn.textContent = "Dispense Cash";
          }
        }
      });
    });
  }

  if (closeReceiptBtn && receiptModal) {
    closeReceiptBtn.addEventListener("click", () => {
      receiptModal.classList.remove("active");
    });
  }

  // Reactive listener for currency selector changes
  window.addEventListener("vaultx:currency-changed", () => {
    if (currentBalanceEl) {
      currentBalanceEl.textContent = Validation.formatCurrency(serverBalance);
    }
  });
});

