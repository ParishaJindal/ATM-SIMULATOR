/**
 * ATM Simulation System - Personalized Dashboard Controller (dashboard.js)
 * Course: Programming in Java (25CSE0202)
 * Renders real-time data from Core Java backend and MySQL/SQLite database.
 */

document.addEventListener("DOMContentLoaded", async () => {
  const holderNameEl = document.getElementById("holder-name");
  const userAvatarEl = document.getElementById("user-avatar");
  const accountNumberEl = document.getElementById("account-number-display");
  const accountStatusEl = document.getElementById("account-status-text");
  const verifiedBadgeEl = document.getElementById("user-verified-badge");
  const balanceDisplayEl = document.getElementById("balance-display");
  const toggleBalanceBtn = document.getElementById("toggle-balance-btn");
  const balanceEyeIcon = document.getElementById("balance-eye-icon");
  const totalDepositsEl = document.getElementById("stat-total-deposits");
  const totalWithdrawalsEl = document.getElementById("stat-total-withdrawals");
  const txCountEl = document.getElementById("stat-tx-count");
  const recentTxListEl = document.getElementById("recent-transactions-list");
  const logoutBtn = document.getElementById("logout-btn");

  let actualBalance = "0.00";
  let isBalanceHidden = false;
  let cachedRecentTx = [];
  let cachedSummary = null;

  async function handleLogout() {
    try {
      if (typeof API !== "undefined" && API.auth && API.auth.logout) {
        await API.auth.logout();
      }
    } catch (e) {
      console.warn("Logout request failed:", e);
    }
    sessionStorage.clear();
    window.location.href = "login.html";
  }

  // Logout button event
  if (logoutBtn) {
    logoutBtn.addEventListener("click", (e) => {
      e.preventDefault();
      handleLogout();
    });
  }

  // Load account & profile data from Java backend
  try {
    // 1. Fetch user profile from /api/user/profile (or fallback to session)
    let profileData = null;
    try {
      const profileRes = await API.user.getProfile();
      if (profileRes && profileRes.data) {
        profileData = profileRes.data;
      }
    } catch (e) {
      // Fallback to session check
      const sessionRes = await API.auth.checkSession();
      if (sessionRes && sessionRes.data) {
        profileData = sessionRes.data;
      }
    }

    if (profileData) {
      const fullName = profileData.fullName || profileData.holderName || "Valued Customer";
      const parts = fullName.trim().split(/\s+/);
      const firstName = parts[0] || fullName;

      // Greeting: "Welcome back, [First Name]!"
      if (holderNameEl) holderNameEl.textContent = firstName;

      // Initials Avatar: e.g. Alice Johnson -> AJ
      if (userAvatarEl) {
        let initials = "VX";
        if (parts.length >= 2) {
          initials = (parts[0][0] + parts[parts.length - 1][0]).toUpperCase();
        } else if (parts[0].length >= 2) {
          initials = parts[0].substring(0, 2).toUpperCase();
        }
        userAvatarEl.textContent = initials;
      }

      // Masked Account Number
      const rawAcc = profileData.accountNumber || "";
      let masked = profileData.maskedAccountNumber || profileData.maskedAccount;
      if (!masked && rawAcc.length >= 4) {
        masked = "•••• •••• " + rawAcc.substring(rawAcc.length - 4);
      }
      if (accountNumberEl) accountNumberEl.textContent = masked || "•••• •••• ****";

      // Status
      if (accountStatusEl) {
        accountStatusEl.textContent = profileData.accountStatus || "Active";
      }

      // Verification Badge
      if (verifiedBadgeEl) {
        if (profileData.emailVerified === false) {
          verifiedBadgeEl.style.display = "none";
        } else {
          verifiedBadgeEl.style.display = "inline-flex";
        }
      }
    }

    // 2. Retrieve authoritative balance from Java backend
    const balanceRes = await API.account.getBalance();
    if (balanceRes && balanceRes.data) {
      actualBalance = parseFloat(balanceRes.data.balance || 0).toFixed(2);
      updateBalanceDisplay();
    }

    // 3. Retrieve transaction metrics computed via Stream API
    const summaryRes = await API.transactions.getSummary();
    if (summaryRes && summaryRes.data) {
      updateSummaryDisplay(summaryRes.data);
    }

    // 4. Retrieve recent transactions for the live feed
    try {
      const txRes = await API.transactions.list("ALL");
      if (txRes && txRes.data && Array.isArray(txRes.data)) {
        renderRecentTransactions(txRes.data.slice(0, 4));
      } else {
        renderEmptyRecentTransactions();
      }
    } catch (txErr) {
      renderEmptyRecentTransactions();
    }

  } catch (err) {
    console.error("Dashboard initialization error:", err);
    Validation.showToast(err.message || "Failed to load dashboard details.", "error");
  }

  // Toggle Masked Balance
  if (toggleBalanceBtn) {
    toggleBalanceBtn.addEventListener("click", () => {
      isBalanceHidden = !isBalanceHidden;
      updateBalanceDisplay();
    });
  }

  function updateBalanceDisplay() {
    if (!balanceDisplayEl) return;
    const currCode = typeof Currency !== "undefined" ? Currency.getPreferredCurrency() : "INR";
    const currInfo = typeof Currency !== "undefined" ? Currency.getCurrencyInfo(currCode) : { symbol: "₹" };

    const symbolSpan = document.querySelector(".balance-amount .currency-symbol");
    if (symbolSpan) {
      symbolSpan.textContent = currInfo.symbol;
    }

    if (isBalanceHidden) {
      balanceDisplayEl.textContent = "••••••";
      if (balanceEyeIcon) {
        balanceEyeIcon.innerHTML = `<path d="M17.94 17.94A10.07 10.07 0 0 1 12 20c-7 0-11-8-11-8a18.45 18.45 0 0 1 5.06-5.94M9.9 4.24A9.12 9.12 0 0 1 12 4c7 0 11 8 11 8a18.5 18.5 0 0 1-2.16 3.19m-6.72-1.07a3 3 0 1 1-4.24-4.24"></path><line x1="1" y1="1" x2="23" y2="23"></line>`;
      }
    } else {
      const convertedVal = typeof Currency !== "undefined" ? Currency.convert(actualBalance, currCode) : Number(actualBalance);
      if (currCode === "INR") {
        balanceDisplayEl.textContent = Number(convertedVal).toLocaleString("en-IN", {
          minimumFractionDigits: 2,
          maximumFractionDigits: 2
        });
      } else {
        balanceDisplayEl.textContent = Number(convertedVal).toLocaleString("en-US", {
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

  function updateSummaryDisplay(summary) {
    if (!summary) return;
    cachedSummary = summary;
    if (totalDepositsEl) {
      totalDepositsEl.textContent = Validation.formatCurrency(summary.totalDeposits || 0);
    }
    if (totalWithdrawalsEl) {
      totalWithdrawalsEl.textContent = Validation.formatCurrency(summary.totalWithdrawals || 0);
    }
    if (txCountEl) {
      txCountEl.textContent = summary.totalTransactions || 0;
    }
  }

  function renderRecentTransactions(transactions) {
    if (!recentTxListEl) return;
    cachedRecentTx = transactions || [];
    if (!transactions || transactions.length === 0) {
      renderEmptyRecentTransactions();
      return;
    }

    recentTxListEl.innerHTML = transactions.map(tx => {
      const type = (tx.type || tx.transactionType || "").toUpperCase();
      const isDeposit = (type === "DEPOSIT");
      const isTransferReceived = (type === "TRANSFER_RECEIVED");
      const isTransferSent = (type === "TRANSFER_SENT" || type === "TRANSFER");

      let typeLabel = "ATM Withdrawal";
      let iconClass = "withdrawal";
      let iconSvg = `<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><line x1="12" y1="5" x2="12" y2="19"></line><polyline points="19 12 12 19 5 12"></polyline></svg>`;
      let sign = "-";

      if (isDeposit) {
        typeLabel = "Cash Deposit";
        iconClass = "deposit";
        iconSvg = `<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><line x1="12" y1="19" x2="12" y2="5"></line><polyline points="5 12 12 5 19 12"></polyline></svg>`;
        sign = "+";
      } else if (isTransferReceived) {
        typeLabel = "Transfer Received";
        iconClass = "deposit";
        iconSvg = `<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><polyline points="7 23 3 19 7 15"></polyline><path d="M21 13v2a4 4 0 0 1-4 4H3"></path></svg>`;
        sign = "+";
      } else if (isTransferSent) {
        typeLabel = "Transfer Sent";
        iconClass = "withdrawal";
        iconSvg = `<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><polyline points="17 1 21 5 17 9"></polyline><path d="M3 11V9a4 4 0 0 1 4-4h14"></path></svg>`;
        sign = "-";
      }

      const formattedAmount = `${sign}${Validation.formatCurrency(tx.amount || 0)}`;
      const dateStr = tx.timestamp || tx.createdAt || "Just now";

      return `
        <div class="recent-tx-item">
          <div class="recent-tx-left">
            <div class="recent-tx-icon ${iconClass}">
              ${iconSvg}
            </div>
            <div class="recent-tx-details">
              <div class="tx-type">${typeLabel}</div>
              <div class="tx-date">${dateStr}</div>
            </div>
          </div>
          <div class="recent-tx-amount ${iconClass}">
            ${formattedAmount}
          </div>
        </div>
      `;
    }).join("");
  }

  function renderEmptyRecentTransactions() {
    if (!recentTxListEl) return;
    recentTxListEl.innerHTML = `
      <div style="text-align: center; padding: 24px 0; color: var(--text-secondary); font-size: 0.88rem;">
        No recent transactions found on this account yet.
      </div>
    `;
  }

  // Reactive listener for currency selector changes
  window.addEventListener("vaultx:currency-changed", () => {
    updateBalanceDisplay();
    if (cachedSummary) {
      updateSummaryDisplay(cachedSummary);
    }
    if (cachedRecentTx && cachedRecentTx.length > 0) {
      renderRecentTransactions(cachedRecentTx);
    }
  });
});
