/**
 * ATM Simulation System - Deposit Controller (deposit.js)
 * Course: Programming in Java (25CSE0202)
 * All financial calculations and persistence executed strictly by Java backend.
 */

document.addEventListener("DOMContentLoaded", async () => {
  const depositForm = document.getElementById("deposit-form");
  const amountInput = document.getElementById("deposit-amount");
  const quickAmountBtns = document.querySelectorAll(".quick-amount-btn");
  const currentBalanceEl = document.getElementById("current-balance-preview");
  const submitBtn = document.getElementById("deposit-submit-btn");
  const receiptModal = document.getElementById("receipt-modal");
  const receiptTxIdEl = document.getElementById("receipt-tx-id");
  const receiptAmountEl = document.getElementById("receipt-amount");
  const receiptNewBalanceEl = document.getElementById("receipt-new-balance");
  const receiptTimestampEl = document.getElementById("receipt-timestamp");
  const closeReceiptBtn = document.getElementById("close-receipt-btn");
  const logoutBtn = document.getElementById("logout-btn");

  if (logoutBtn) {
    logoutBtn.addEventListener("click", (e) => {
      e.preventDefault();
      handleLogout();
    });
  }

  let currentBalance = 0;

  // Load current balance from server on page load
  try {
    const res = await API.account.getBalance();
    if (res.data && currentBalanceEl) {
      currentBalance = parseFloat(res.data.balance || 0);
      currentBalanceEl.textContent = Validation.formatCurrency(currentBalance);
    }
  } catch (err) {
    console.error("Failed to load initial balance:", err);
  }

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
  if (depositForm) {
    depositForm.addEventListener("submit", async (e) => {
      e.preventDefault();

      const rawAmount = amountInput.value.trim();

      // Client-side format validation
      if (!Validation.isValidAmount(rawAmount)) {
        Validation.showToast("Please enter a valid positive deposit amount (Max ₹50,000.00).", "error");
        amountInput.focus();
        return;
      }

      const numAmount = parseFloat(rawAmount);

      VaultxPinModal.open({
        title: "Confirm Cash Deposit",
        subtitle: "Enter your 4-digit ATM PIN to authorize this deposit.",
        summaryLabel: "Deposit Amount",
        summaryValue: Validation.formatCurrency(numAmount),
        confirmLabel: "Confirm Deposit",
        onConfirm: async ({ pin, idempotencyKey }) => {
          submitBtn.disabled = true;
          submitBtn.textContent = "Processing Deposit with Java Server...";

          try {
            // Delegate entire PIN-verified financial deposit to Core Java backend
            const response = await API.account.deposit(rawAmount, pin, idempotencyKey);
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

            // Update current balance preview on page
            currentBalance = parseFloat(data.newBalance);
            if (currentBalanceEl) {
              currentBalanceEl.textContent = Validation.formatCurrency(currentBalance);
            }

            // Show Receipt Modal
            if (receiptModal) {
              receiptModal.classList.add("active");
            }

            Validation.showToast(response.message || "Deposit successful!", "success");

            // Clear input
            amountInput.value = "";
          } catch (err) {
            console.error("Deposit transaction error:", err);
            if (!(err.details && (err.details.pinError || err.details.loggedOut))) {
              Validation.showToast(err.message || "Failed to process deposit.", "error");
            }
            throw err;
          } finally {
            submitBtn.disabled = false;
            submitBtn.textContent = "Confirm Cash Deposit";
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
      currentBalanceEl.textContent = Validation.formatCurrency(currentBalance);
    }
  });
});

