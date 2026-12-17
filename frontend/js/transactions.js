/**
 * ATM Simulation System - Transactions Controller (transactions.js)
 * Course: Programming in Java (25CSE0202)
 */

document.addEventListener("DOMContentLoaded", async () => {
  const tableBody = document.getElementById("transactions-tbody");
  const emptyStateEl = document.getElementById("empty-state");
  const filterBtns = document.querySelectorAll(".filter-btn");
  const searchInput = document.getElementById("transaction-search");
  const exportCsvBtn = document.getElementById("export-csv-btn");
  const totalCountEl = document.getElementById("summary-total-count");
  const totalDepositsEl = document.getElementById("summary-total-deposits");
  const totalWithdrawalsEl = document.getElementById("summary-total-withdrawals");
  const netFlowEl = document.getElementById("summary-net-flow");
  const logoutBtn = document.getElementById("logout-btn");

  let allTransactions = [];
  let currentFilter = "ALL";

  if (logoutBtn) {
    logoutBtn.addEventListener("click", (e) => {
      e.preventDefault();
      handleLogout();
    });
  }

  // Load transactions and summary
  async function loadData() {
    try {
      // 1. Fetch transactions list
      const txRes = await API.transactions.list(currentFilter);
      allTransactions = txRes.data || [];
      renderTable(allTransactions);

      // 2. Fetch summary computed by Java Stream API
      const summaryRes = await API.transactions.getSummary();
      if (summaryRes.data) {
        const s = summaryRes.data;
        if (totalCountEl) totalCountEl.textContent = s.totalTransactions || 0;
        if (totalDepositsEl) totalDepositsEl.textContent = Validation.formatCurrency(s.totalDeposits || 0);
        if (totalWithdrawalsEl) totalWithdrawalsEl.textContent = Validation.formatCurrency(s.totalWithdrawals || 0);
        if (netFlowEl) {
          netFlowEl.textContent = Validation.formatCurrency(s.netFlow || 0);
          netFlowEl.style.color = (s.netFlow >= 0) ? "var(--success)" : "var(--danger)";
        }
      }
    } catch (err) {
      console.error("Error loading transactions:", err);
      Validation.showToast(err.message || "Failed to load transaction history.", "error");
    }
  }

  function renderTable(list) {
    if (!tableBody) return;
    tableBody.innerHTML = "";

    if (!list || list.length === 0) {
      if (emptyStateEl) emptyStateEl.style.display = "block";
      return;
    }

    if (emptyStateEl) emptyStateEl.style.display = "none";

    list.forEach(tx => {
      const tr = document.createElement("tr");

      const type = (tx.type || "").toUpperCase();
      const isDeposit = type === "DEPOSIT";
      const isTransferReceived = type === "TRANSFER_RECEIVED";
      const isTransferSent = type === "TRANSFER_SENT" || type === "TRANSFER";

      let typeBadgeClass = "badge-withdrawal";
      let amountClass = "amount-negative";
      let sign = "-";
      let displayType = "Withdrawal";

      if (isDeposit) {
        typeBadgeClass = "badge-deposit";
        amountClass = "amount-positive";
        sign = "+";
        displayType = "Deposit";
      } else if (isTransferReceived) {
        typeBadgeClass = "badge-deposit";
        amountClass = "amount-positive";
        sign = "+";
        displayType = "Transfer (In)";
      } else if (isTransferSent) {
        typeBadgeClass = "badge-withdrawal";
        amountClass = "amount-negative";
        sign = "-";
        displayType = "Transfer (Out)";
      }

      const ref = tx.referenceNumber || `VX-20261105-${String(tx.transactionId).padStart(6, '0')}`;

      tr.innerHTML = `
        <td class="tx-id">#TXN-${tx.transactionId}</td>
        <td class="tx-date">${tx.timestamp}</td>
        <td><span class="badge-pill ${typeBadgeClass}">${displayType}</span></td>
        <td class="${amountClass}">${sign}${Validation.formatCurrency(tx.amount)}</td>
        <td style="font-weight: 600;">${Validation.formatCurrency(tx.balanceAfter)}</td>
        <td><span class="badge-pill badge-success">${tx.status}</span></td>
        <td>
          <a href="receipt.html?reference=${encodeURIComponent(ref)}" class="btn-receipt-link" title="View Official ATM Digital Receipt">
            <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z"></path><polyline points="14 2 14 8 20 8"></polyline><line x1="16" y1="13" x2="8" y2="13"></line><line x1="16" y1="17" x2="8" y2="17"></line></svg>
            <span>Receipt</span>
          </a>
        </td>
      `;
      tableBody.appendChild(tr);
    });
  }

  // Filter Buttons
  filterBtns.forEach(btn => {
    btn.addEventListener("click", async () => {
      filterBtns.forEach(b => b.classList.remove("active"));
      btn.classList.add("active");
      currentFilter = btn.getAttribute("data-filter");
      await loadData();
    });
  });

  // Client-side search / filter
  if (searchInput) {
    searchInput.addEventListener("input", (e) => {
      const q = e.target.value.toLowerCase().trim();
      if (!q) {
        renderTable(allTransactions);
        return;
      }
      const filtered = allTransactions.filter(tx => {
        return (
          String(tx.transactionId).includes(q) ||
          tx.type.toLowerCase().includes(q) ||
          tx.timestamp.toLowerCase().includes(q) ||
          String(tx.amount).includes(q)
        );
      });
      renderTable(filtered);
    });
  }

  // Export CSV Handler
  if (exportCsvBtn) {
    exportCsvBtn.addEventListener("click", async () => {
      if (!allTransactions || allTransactions.length === 0) {
        Validation.showToast("No transactions available to export.", "info");
        return;
      }

      try {
        exportCsvBtn.disabled = true;
        exportCsvBtn.textContent = "Exporting CSV...";

        const result = await API.transactions.downloadCsv(currentFilter);
        const csvContent = typeof result === "string" ? result : (result && result.csvText ? result.csvText : "");
        const filename = (result && result.filename) || `vaultx_transactions_${new Date().toISOString().slice(0, 10)}.csv`;

        const nonEmptyLines = csvContent.split(/\r?\n/).filter(l => l.trim().length > 0);
        if (nonEmptyLines.length <= 1) {
          Validation.showToast("No transactions matched for CSV export.", "info");
          return;
        }

        // Prepend UTF-8 BOM so Excel / Numbers render INR (₹) cleanly
        const blob = new Blob(["\uFEFF" + csvContent], { type: "text/csv;charset=utf-8;" });
        const url = URL.createObjectURL(blob);
        const link = document.createElement("a");
        link.href = url;
        link.download = filename;
        link.style.display = "none";
        document.body.appendChild(link);
        link.click();
        document.body.removeChild(link);
        setTimeout(() => URL.revokeObjectURL(url), 1000);

        Validation.showToast("Transaction history exported to CSV!", "success");

      } catch (err) {
        console.error("CSV Export failure:", err);
        Validation.showToast(err.message || "CSV Export failed.", "error");
      } finally {
        exportCsvBtn.disabled = false;
        exportCsvBtn.textContent = "Export CSV";
      }
    });
  }

  // Initial load
  await loadData();

  // Reactive listener for currency selector changes
  window.addEventListener("vaultx:currency-changed", () => {
    loadData();
  });
});

