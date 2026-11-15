/**
 * VaultX — Digital ATM Receipt Controller
 * Handles receipt parameter extraction, secure authenticated API lookup,
 * dynamic field binding, and native browser printing / PDF generation.
 */

document.addEventListener("DOMContentLoaded", async () => {
  const loadingEl = document.getElementById("receipt-loading");
  const errorEl = document.getElementById("receipt-error");
  const contentEl = document.getElementById("receipt-content");

  const errorTitle = document.getElementById("error-title");
  const errorMessage = document.getElementById("error-message");

  let currentReceiptAmount = 0;

  // Extract reference number from URL: e.g. receipt.html?reference=VX-20261105-000123
  const urlParams = new URLSearchParams(window.location.search);
  const referenceParam = urlParams.get("reference") || urlParams.get("ref");

  if (!referenceParam || referenceParam.trim() === "") {
    showError(
      "Missing Reference Number",
      "No transaction reference was provided in the URL. Please select a transaction from your transaction history or perform a new deposit, withdrawal, or transfer."
    );
    return;
  }

  const cleanRef = referenceParam.trim();

  try {
    // Check local session authentication
    const user = (typeof Auth !== "undefined" && Auth.getCurrentUser)
      ? Auth.getCurrentUser()
      : (sessionStorage.getItem("ATM_SESSION_TOKEN") ? { token: sessionStorage.getItem("ATM_SESSION_TOKEN") } : null);
    if (!user) {
      window.location.href = `login.html?redirect=receipt.html?reference=${encodeURIComponent(cleanRef)}`;
      return;
    }

    // Call secure REST endpoint: GET /api/receipts/{referenceNumber}
    const response = await API.receipts.getByReference(cleanRef);

    if (response && response.success && response.receipt) {
      renderReceipt(response.receipt);
    } else {
      showError(
        "Receipt Not Found",
        response.message || `No committed transaction was found matching reference number: ${cleanRef}`
      );
    }

  } catch (err) {
    console.error("Failed to load receipt:", err);
    if (err.status === 401) {
      window.location.href = `login.html?redirect=receipt.html?reference=${encodeURIComponent(cleanRef)}`;
    } else if (err.status === 403) {
      showError(
        "Access Denied (403)",
        "You are not authorized to view this transaction receipt. Receipts can only be accessed by the authenticated account holder or transfer participant."
      );
    } else if (err.status === 404) {
      showError(
        "Receipt Not Found (404)",
        err.message || `No recorded transaction exists with reference: ${cleanRef}`
      );
    } else {
      showError(
        "Error Loading Receipt",
        err.message || "An unexpected error occurred while communicating with the VaultX secure ledger."
      );
    }
  }

  function renderReceipt(receipt) {
    if (loadingEl) loadingEl.style.display = "none";
    if (errorEl) errorEl.style.display = "none";
    if (contentEl) contentEl.style.display = "grid";

    // Set page title with reference number
    document.title = `VaultX Receipt — ${receipt.referenceNumber}`;

    // Basic Header & Metadata
    setText("receipt-ref-number", receipt.referenceNumber || cleanRef);
    setText("receipt-date", receipt.transactionDate || "--");
    setText("receipt-time", receipt.transactionTime || "--");
    setText("receipt-type", formatTransactionType(receipt.transactionType));
    setText("receipt-status", receipt.status || "SUCCESSFUL");
    setText("receipt-status-text", "Completed");

    setText("receipt-holder", receipt.accountHolder || "Valued Customer");
    setText("receipt-account", receipt.maskedAccountNumber || "•••• ----");

    // Amounts
    const symbol = receipt.currencySymbol || "₹";
    const formattedAmount = receipt.formattedAmount || (receipt.amount ? Validation.formatCurrency(receipt.amount) : "0.00");
    const formattedBalance = receipt.formattedBalanceAfter || (receipt.balanceAfter ? Validation.formatCurrency(receipt.balanceAfter) : "0.00");

    setText("receipt-amount", `${symbol}${formattedAmount}`);
    setText("receipt-balance", `${symbol}${formattedBalance}`);

    updateConvertedEquivalent(receipt.amount);

    // Barcode Caption
    setText("receipt-barcode-caption", receipt.referenceNumber || cleanRef);

    // Disclaimers
    if (receipt.footerMessage) setText("receipt-footer-msg", receipt.footerMessage);
    if (receipt.simulationNotice) setText("receipt-notice-msg", receipt.simulationNotice);

    // Transfer Specific Section
    const transferBlock = document.getElementById("transfer-details-block");
    if (receipt.transactionType === "TRANSFER" || receipt.senderMaskedAccount || receipt.recipientMaskedAccount) {
      if (transferBlock) {
        transferBlock.style.display = "flex";
        setText("receipt-sender-acc", receipt.senderMaskedAccount || "•••• ----");
        setText("receipt-sender-name", receipt.senderMaskedName || "--");
        setText("receipt-recipient-acc", receipt.recipientMaskedAccount || "•••• ----");
        setText("receipt-recipient-name", receipt.recipientMaskedName || "--");

        const noteRow = document.getElementById("receipt-note-row");
        if (receipt.transferNote && receipt.transferNote.trim() !== "") {
          setText("receipt-note", `"${receipt.transferNote.trim()}"`);
          if (noteRow) noteRow.style.display = "flex";
        } else {
          if (noteRow) noteRow.style.display = "none";
        }
      }
    } else {
      if (transferBlock) transferBlock.style.display = "none";
    }

    // Attach Action Button Handlers
    initActionButtons(receipt);
  }

  function initActionButtons(receipt) {
    // Print Receipt Button
    const printBtn = document.getElementById("btn-print-receipt");
    if (printBtn) {
      printBtn.onclick = () => {
        window.print();
      };
    }

    // Save as PDF Button
    const savePdfBtn = document.getElementById("btn-save-pdf");
    if (savePdfBtn) {
      savePdfBtn.onclick = () => {
        showToast("To save as PDF, select 'Save as PDF' in the destination dropdown of your print dialog.", "info");
        setTimeout(() => {
          window.print();
        }, 600);
      };
    }

    // Copy Reference Button
    const copyRefBtn = document.getElementById("btn-copy-ref");
    if (copyRefBtn) {
      copyRefBtn.onclick = async () => {
        try {
          const refToCopy = receipt.referenceNumber || cleanRef;
          await navigator.clipboard.writeText(refToCopy);
          showToast(`Reference ${refToCopy} copied to clipboard!`, "success");
        } catch (err) {
          showToast("Failed to copy reference automatically.", "error");
        }
      };
    }
  }

  function formatTransactionType(type) {
    if (!type) return "Transaction";
    if (type === "TRANSFER_SENT") return "Transfer (Sent)";
    if (type === "TRANSFER_RECEIVED") return "Transfer (Received)";
    if (type === "TRANSFER") return "Money Transfer";
    if (type === "DEPOSIT") return "Cash Deposit";
    if (type === "WITHDRAWAL") return "Cash Withdrawal";
    return type.charAt(0) + type.slice(1).toLowerCase();
  }

  function setText(id, value) {
    const el = document.getElementById(id);
    if (el) {
      el.textContent = value;
    }
  }

  function showError(title, message) {
    if (loadingEl) loadingEl.style.display = "none";
    if (contentEl) contentEl.style.display = "none";
    if (errorEl) {
      errorEl.style.display = "block";
      if (errorTitle) errorTitle.textContent = title;
      if (errorMessage) errorMessage.textContent = message;
    }
  }

  function showToast(message, type = "info") {
    let container = document.getElementById("toast-container");
    if (!container) {
      container = document.createElement("div");
      container.id = "toast-container";
      container.className = "toast-container no-print";
      document.body.appendChild(container);
    }

    const toast = document.createElement("div");
    toast.className = `toast toast-${type}`;
    toast.style.cssText = `
      background: var(--bg-card);
      color: var(--text-primary);
      border: 1px solid var(--border-color);
      border-left: 4px solid ${type === "success" ? "#10B981" : type === "error" ? "#EF4444" : "var(--accent)"};
      padding: 12px 18px;
      border-radius: 8px;
      box-shadow: 0 8px 24px rgba(0, 0, 0, 0.2);
      margin-bottom: 10px;
      font-size: 0.88rem;
      font-weight: 500;
      animation: fadeIn 0.3s ease;
      display: flex;
      align-items: center;
      gap: 10px;
    `;
    toast.textContent = message;
    container.appendChild(toast);

    setTimeout(() => {
      toast.style.opacity = "0";
      toast.style.transition = "opacity 0.4s ease";
      setTimeout(() => toast.remove(), 400);
    }, 3500);
  }

  function updateConvertedEquivalent(amountInInr) {
    if (amountInInr !== undefined && amountInInr !== null) {
      currentReceiptAmount = parseFloat(amountInInr);
    }
    const convRow = document.getElementById("receipt-converted-row");
    const convAmount = document.getElementById("receipt-converted-amount");
    if (!convRow || !convAmount) return;

    const currCode = typeof Currency !== "undefined" ? Currency.getPreferredCurrency() : "INR";
    if (currCode !== "INR" && typeof Currency !== "undefined" && currentReceiptAmount > 0) {
      const convertedFormatted = Currency.format(currentReceiptAmount, currCode);
      const rateText = Currency.getRateText(currCode);
      convAmount.textContent = `≈ ${convertedFormatted} (${rateText})`;
      convRow.style.display = "flex";
    } else {
      convRow.style.display = "none";
    }
  }

  // Reactive listener for currency selector changes
  window.addEventListener("vaultx:currency-changed", () => {
    updateConvertedEquivalent();
  });
});

