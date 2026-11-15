/**
 * VaultX - ATM Simulation System
 * Advanced Transaction Analytics Dashboard (analytics.js)
 * Course: Programming in Java (25CSE0202)
 *
 * Coordinates REST API requests, Chart.js lifecycle management,
 * theme reactivity, date range filtering, and CSV export.
 */

(function () {
  'use strict';

  // Global Chart.js Instances
  let chartDepositsWithdrawals = null;
  let chartMonthlyActivity = null;
  let chartDistribution = null;
  let chartBalanceTrend = null;
  let chartFrequency = null;

  // Active filter state
  let currentRange = '30d';
  let customStartDate = null;
  let customEndDate = null;
  let cachedOverviewData = null;

  // DOM Elements
  const presetButtons = document.querySelectorAll('.preset-btn');
  const customRangeForm = document.getElementById('custom-range-form');
  const customStartInput = document.getElementById('custom-start-date');
  const customEndInput = document.getElementById('custom-end-date');
  const activePeriodBadge = document.getElementById('active-period-badge');
  const filterDateSpan = document.getElementById('filter-date-span');
  const loader = document.getElementById('analytics-loader');
  const exportCsvBtn = document.getElementById('export-csv-btn');
  const printReportBtn = document.getElementById('print-report-btn');
  const recentTbody = document.getElementById('recent-activity-tbody');

  // Currency Formatter (Dynamic Currency with base INR conversion)
  function formatINR(val) {
    if (typeof Currency !== "undefined" && Currency.format) {
      return Currency.format(val);
    }
    if (val === null || val === undefined) return '₹0.00';
    const num = parseFloat(val);
    if (isNaN(num)) return '₹0.00';
    return '₹' + num.toLocaleString('en-IN', {
      minimumFractionDigits: 2,
      maximumFractionDigits: 2
    });
  }

  // Get active theme colors for Chart.js
  function getThemeColors() {
    const isDark = document.documentElement.getAttribute('data-theme') !== 'light';

    if (isDark) {
      return {
        textPrimary: '#E5E7EB',
        textSecondary: '#8F9BA8',
        gridColor: 'rgba(255, 255, 255, 0.08)',
        tooltipBg: '#252B32',
        tooltipBorder: '#3A414A',
        copper: '#C18B63',
        copperHover: '#D4A17D',
        slate: '#6B7A90',
        slateHover: '#8192AA',
        green: '#287D5A',
        greenHover: '#349E73',
        blue: '#5A7EAC',
        blueHover: '#7298CA',
        cardBg: '#2B3139'
      };
    } else {
      return {
        textPrimary: '#1E2329',
        textSecondary: '#626B75',
        gridColor: 'rgba(0, 0, 0, 0.06)',
        tooltipBg: '#FFFFFF',
        tooltipBorder: '#E2E8F0',
        copper: '#A66F49',
        copperHover: '#BF8257',
        slate: '#5A6B80',
        slateHover: '#70839C',
        green: '#236B4D',
        greenHover: '#2C8560',
        blue: '#4B6E9C',
        blueHover: '#5F85B8',
        cardBg: '#FFFFFF'
      };
    }
  }

  // Show / Hide Loader
  function showLoader() {
    if (loader) loader.classList.add('active');
  }

  function hideLoader() {
    if (loader) loader.classList.remove('active');
  }

  // Initialize
  async function init() {
    // 1. Check Authentication
    try {
      const userStr = sessionStorage.getItem('ATM_USER');
      if (!userStr) {
        window.location.href = 'login.html';
        return;
      }
    } catch (e) {
      window.location.href = 'login.html';
      return;
    }

    // 2. Setup Filter Event Listeners
    setupFilterEvents();

    // 3. Setup Export & Print Handlers
    setupActionEvents();

    // 4. Setup Theme Change Listener
    setupThemeWatcher();

    // 5. Initial Data Load (Default 30 Days)
    await loadAnalyticsData();
  }

  // Setup Date Range Filter Buttons
  function setupFilterEvents() {
    presetButtons.forEach(btn => {
      btn.addEventListener('click', async () => {
        const range = btn.getAttribute('data-range');
        presetButtons.forEach(b => b.classList.remove('active'));
        btn.classList.add('active');

        if (range === 'custom') {
          customRangeForm.style.display = 'flex';
          // Pre-populate with reasonable defaults
          if (!customStartInput.value) {
            const today = new Date();
            const past = new Date();
            past.setDate(today.getDate() - 30);
            customStartInput.value = past.toISOString().split('T')[0];
            customEndInput.value = today.toISOString().split('T')[0];
          }
        } else {
          customRangeForm.style.display = 'none';
          currentRange = range;
          customStartDate = null;
          customEndDate = null;
          await loadAnalyticsData();
        }
      });
    });

    customRangeForm.addEventListener('submit', async (e) => {
      e.preventDefault();
      const start = customStartInput.value;
      const end = customEndInput.value;
      if (!start || !end) return;

      currentRange = 'custom';
      customStartDate = start;
      customEndDate = end;
      await loadAnalyticsData();
    });
  }

  // Setup Actions (CSV Export & Print)
  function setupActionEvents() {
    if (exportCsvBtn) {
      exportCsvBtn.addEventListener('click', async () => {
        try {
          showLoader();
          let url = '/api/analytics/export?range=' + encodeURIComponent(currentRange);
          if (currentRange === 'custom' && customStartDate && customEndDate) {
            url += '&startDate=' + encodeURIComponent(customStartDate) + '&endDate=' + encodeURIComponent(customEndDate);
          }

          const response = await fetch(url, { credentials: 'include' });
          if (!response.ok) {
            throw new Error('Failed to export CSV report');
          }
          const blob = await response.blob();
          const downloadUrl = window.URL.createObjectURL(blob);
          const a = document.createElement('a');
          a.style.display = 'none';
          a.href = downloadUrl;
          a.download = 'vaultx-analytics-report.csv';
          document.body.appendChild(a);
          a.click();
          window.URL.revokeObjectURL(downloadUrl);
          document.body.removeChild(a);
        } catch (err) {
          alert('Could not download analytics report: ' + err.message);
        } finally {
          hideLoader();
        }
      });
    }

    if (printReportBtn) {
      printReportBtn.addEventListener('click', () => {
        window.print();
      });
    }

    const logoutBtn = document.getElementById('logout-btn');
    if (logoutBtn) {
      logoutBtn.addEventListener('click', async () => {
        try {
          await fetch('/api/auth/logout', { method: 'POST', credentials: 'include' });
        } catch (e) {}
        sessionStorage.clear();
        window.location.href = 'login.html';
      });
    }
  }

  // Theme Watcher to Re-render Charts without page reload
  function setupThemeWatcher() {
    const observer = new MutationObserver((mutations) => {
      mutations.forEach((mutation) => {
        if (mutation.type === 'attributes' && mutation.attributeName === 'data-theme') {
          if (cachedOverviewData) {
            renderAllCharts(cachedOverviewData);
          }
        }
      });
    });
    observer.observe(document.documentElement, { attributes: true });
  }

  // Load Data from Core Java Backend
  async function loadAnalyticsData() {
    showLoader();
    try {
      let url = '/api/analytics/overview?range=' + encodeURIComponent(currentRange);
      if (currentRange === 'custom' && customStartDate && customEndDate) {
        url += '&startDate=' + encodeURIComponent(customStartDate) + '&endDate=' + encodeURIComponent(customEndDate);
      }

      const res = await fetch(url, { credentials: 'include' });
      if (res.status === 401) {
        sessionStorage.clear();
        window.location.href = 'login.html';
        return;
      }

      const json = await res.json();
      if (!json.success || !json.data) {
        throw new Error(json.message || 'Error loading analytics');
      }

      cachedOverviewData = json.data;
      updateUI(cachedOverviewData);

    } catch (err) {
      console.error('Analytics load failure:', err);
      if (filterDateSpan) {
        filterDateSpan.textContent = 'Error loading analytics: ' + err.message;
      }
    } finally {
      hideLoader();
    }
  }

  // Update All UI Sections
  function updateUI(data) {
    const summary = data.summary || {};

    // 1. Update Filter Status
    if (activePeriodBadge) {
      activePeriodBadge.textContent = summary.periodLabel || 'Custom Period';
    }
    if (filterDateSpan) {
      const s = summary.startDate || '';
      const e = summary.endDate || '';
      filterDateSpan.textContent = s && e ? `Date Range: ${s} to ${e}` : '';
    }

    // 2. Update 6 Summary Cards
    document.getElementById('total-deposits-val').textContent = formatINR(summary.totalDeposits);
    document.getElementById('total-deposits-sub').textContent = `${summary.depositCount || 0} deposits completed`;

    document.getElementById('total-withdrawals-val').textContent = formatINR(summary.totalWithdrawals);
    document.getElementById('total-withdrawals-sub').textContent = `${summary.withdrawalCount || 0} withdrawals completed`;

    document.getElementById('transfers-sent-val').textContent = formatINR(summary.transfersSent);
    document.getElementById('transfers-sent-sub').textContent = `${summary.transferSentCount || 0} transfers sent`;

    document.getElementById('transfers-received-val').textContent = formatINR(summary.transfersReceived);
    document.getElementById('transfers-received-sub').textContent = `${summary.transferReceivedCount || 0} transfers received`;

    document.getElementById('total-transactions-val').textContent = summary.totalTransactions || 0;
    document.getElementById('total-transactions-sub').textContent = 'Completed in period';

    document.getElementById('current-balance-val').textContent = formatINR(summary.currentBalance);
    document.getElementById('current-balance-sub').textContent = 'Actual real-time balance';

    // 3. Render 5 Charts
    renderAllCharts(data);

    // 4. Update Recent Activity Table
    renderRecentActivity(data.recentActivity || []);
  }

  // Render All Charts with Chart.js
  function renderAllCharts(data) {
    if (typeof Chart === 'undefined') {
      console.warn('Chart.js library is not loaded');
      return;
    }

    const theme = getThemeColors();

    renderChart1DepositsVsWithdrawals(data.monthly || [], theme);
    renderChart2MonthlyActivity(data.monthly || [], theme);
    renderChart3Distribution(data.distribution || [], theme);
    renderChart4BalanceTrend(data.balanceTrend || [], theme);
    renderChart5Frequency(data.frequency || [], theme);
  }

  // Chart 1: Deposits vs Withdrawals (Side-by-side Bar Chart)
  function renderChart1DepositsVsWithdrawals(monthlyData, theme) {
    const canvas = document.getElementById('chart-deposits-withdrawals');
    const emptyState = document.getElementById('empty-bar-chart');
    if (!canvas) return;

    if (chartDepositsWithdrawals) {
      chartDepositsWithdrawals.destroy();
      chartDepositsWithdrawals = null;
    }

    const hasData = monthlyData.some(m => (m.deposits > 0 || m.withdrawals > 0));
    if (!hasData) {
      canvas.style.display = 'none';
      if (emptyState) emptyState.classList.add('visible');
      return;
    } else {
      canvas.style.display = 'block';
      if (emptyState) emptyState.classList.remove('visible');
    }

    const labels = monthlyData.map(m => m.monthLabel);
    const deposits = monthlyData.map(m => parseFloat(m.deposits || 0));
    const withdrawals = monthlyData.map(m => parseFloat(m.withdrawals || 0));

    chartDepositsWithdrawals = new Chart(canvas, {
      type: 'bar',
      data: {
        labels: labels,
        datasets: [
          {
            label: 'Deposits (₹)',
            data: deposits,
            backgroundColor: theme.copper,
            hoverBackgroundColor: theme.copperHover,
            borderRadius: 4,
            barPercentage: 0.7,
            categoryPercentage: 0.6
          },
          {
            label: 'Withdrawals (₹)',
            data: withdrawals,
            backgroundColor: theme.slate,
            hoverBackgroundColor: theme.slateHover,
            borderRadius: 4,
            barPercentage: 0.7,
            categoryPercentage: 0.6
          }
        ]
      },
      options: {
        responsive: true,
        maintainAspectRatio: false,
        plugins: {
          legend: {
            position: 'top',
            labels: {
              color: theme.textPrimary,
              font: { family: 'inherit', size: 12, weight: '600' },
              boxWidth: 14
            }
          },
          tooltip: {
            backgroundColor: theme.tooltipBg,
            titleColor: theme.textPrimary,
            bodyColor: theme.textPrimary,
            borderColor: theme.tooltipBorder,
            borderWidth: 1,
            padding: 10,
            callbacks: {
              label: function (ctx) {
                return `${ctx.dataset.label}: ${formatINR(ctx.raw)}`;
              }
            }
          }
        },
        scales: {
          x: {
            grid: { color: theme.gridColor, drawBorder: false },
            ticks: { color: theme.textSecondary, font: { family: 'inherit', size: 11 } }
          },
          y: {
            grid: { color: theme.gridColor, drawBorder: false },
            ticks: {
              color: theme.textSecondary,
              font: { family: 'inherit', size: 11 },
              callback: function (val) { return '₹' + val.toLocaleString('en-IN'); }
            }
          }
        }
      }
    });
  }

  // Chart 2: Monthly Account Activity (Line Chart)
  function renderChart2MonthlyActivity(monthlyData, theme) {
    const canvas = document.getElementById('chart-monthly-activity');
    const emptyState = document.getElementById('empty-activity-chart');
    if (!canvas) return;

    if (chartMonthlyActivity) {
      chartMonthlyActivity.destroy();
      chartMonthlyActivity = null;
    }

    const hasData = monthlyData.some(m => m.transactionCount > 0);
    if (!hasData) {
      canvas.style.display = 'none';
      if (emptyState) emptyState.classList.add('visible');
      return;
    } else {
      canvas.style.display = 'block';
      if (emptyState) emptyState.classList.remove('visible');
    }

    const labels = monthlyData.map(m => m.monthLabel);
    const counts = monthlyData.map(m => m.transactionCount);

    chartMonthlyActivity = new Chart(canvas, {
      type: 'line',
      data: {
        labels: labels,
        datasets: [{
          label: 'Completed Transactions',
          data: counts,
          borderColor: theme.copper,
          backgroundColor: 'rgba(193, 139, 99, 0.15)',
          tension: 0.35,
          fill: true,
          pointBackgroundColor: theme.copper,
          pointBorderColor: theme.cardBg,
          pointBorderWidth: 2,
          pointRadius: 4,
          pointHoverRadius: 6
        }]
      },
      options: {
        responsive: true,
        maintainAspectRatio: false,
        plugins: {
          legend: {
            position: 'top',
            labels: {
              color: theme.textPrimary,
              font: { family: 'inherit', size: 12, weight: '600' },
              boxWidth: 14
            }
          },
          tooltip: {
            backgroundColor: theme.tooltipBg,
            titleColor: theme.textPrimary,
            bodyColor: theme.textPrimary,
            borderColor: theme.tooltipBorder,
            borderWidth: 1,
            padding: 10,
            callbacks: {
              label: function (ctx) {
                return `Completed: ${ctx.raw} transactions`;
              }
            }
          }
        },
        scales: {
          x: {
            grid: { color: theme.gridColor, drawBorder: false },
            ticks: { color: theme.textSecondary, font: { family: 'inherit', size: 11 } }
          },
          y: {
            beginAtZero: true,
            grid: { color: theme.gridColor, drawBorder: false },
            ticks: {
              stepSize: 1,
              color: theme.textSecondary,
              font: { family: 'inherit', size: 11 }
            }
          }
        }
      }
    });
  }

  // Chart 3: Transaction Breakdown (Doughnut Chart)
  function renderChart3Distribution(distData, theme) {
    const canvas = document.getElementById('chart-distribution');
    const emptyState = document.getElementById('empty-distribution-chart');
    if (!canvas) return;

    if (chartDistribution) {
      chartDistribution.destroy();
      chartDistribution = null;
    }

    const totalCount = distData.reduce((acc, cur) => acc + (cur.count || 0), 0);
    if (totalCount === 0) {
      canvas.style.display = 'none';
      if (emptyState) emptyState.classList.add('visible');
      return;
    } else {
      canvas.style.display = 'block';
      if (emptyState) emptyState.classList.remove('visible');
    }

    const labels = distData.map(d => d.categoryLabel);
    const counts = distData.map(d => d.count);
    const colors = [theme.green, theme.copper, theme.blue, theme.slate];

    chartDistribution = new Chart(canvas, {
      type: 'doughnut',
      data: {
        labels: labels,
        datasets: [{
          data: counts,
          backgroundColor: colors,
          borderColor: theme.cardBg,
          borderWidth: 2,
          hoverOffset: 6
        }]
      },
      options: {
        responsive: true,
        maintainAspectRatio: false,
        plugins: {
          legend: {
            position: 'right',
            labels: {
              color: theme.textPrimary,
              font: { family: 'inherit', size: 11, weight: '500' },
              padding: 12,
              boxWidth: 12
            }
          },
          tooltip: {
            backgroundColor: theme.tooltipBg,
            titleColor: theme.textPrimary,
            bodyColor: theme.textPrimary,
            borderColor: theme.tooltipBorder,
            borderWidth: 1,
            padding: 10,
            callbacks: {
              label: function (ctx) {
                const count = ctx.raw;
                const pct = totalCount > 0 ? ((count / totalCount) * 100).toFixed(1) : 0;
                const d = distData[ctx.dataIndex];
                return `${ctx.label}: ${count} (${pct}%) — ${formatINR(d.totalAmount)}`;
              }
            }
          }
        },
        cutout: '68%'
      }
    });
  }

  // Chart 4: Account Balance Trend (Area/Line Chart)
  function renderChart4BalanceTrend(trendPoints, theme) {
    const canvas = document.getElementById('chart-balance-trend');
    const emptyState = document.getElementById('empty-trend-chart');
    if (!canvas) return;

    if (chartBalanceTrend) {
      chartBalanceTrend.destroy();
      chartBalanceTrend = null;
    }

    if (!trendPoints || trendPoints.length === 0) {
      canvas.style.display = 'none';
      if (emptyState) emptyState.classList.add('visible');
      return;
    } else {
      canvas.style.display = 'block';
      if (emptyState) emptyState.classList.remove('visible');
    }

    const labels = trendPoints.map(p => p.dateLabel);
    const balances = trendPoints.map(p => parseFloat(p.balance || 0));

    chartBalanceTrend = new Chart(canvas, {
      type: 'line',
      data: {
        labels: labels,
        datasets: [{
          label: 'Ledger Balance (₹)',
          data: balances,
          borderColor: theme.copper,
          backgroundColor: 'rgba(193, 139, 99, 0.12)',
          fill: true,
          tension: 0.25,
          pointBackgroundColor: theme.copper,
          pointBorderColor: theme.cardBg,
          pointBorderWidth: 2,
          pointRadius: 4,
          pointHoverRadius: 6
        }]
      },
      options: {
        responsive: true,
        maintainAspectRatio: false,
        plugins: {
          legend: {
            position: 'top',
            labels: {
              color: theme.textPrimary,
              font: { family: 'inherit', size: 12, weight: '600' },
              boxWidth: 14
            }
          },
          tooltip: {
            backgroundColor: theme.tooltipBg,
            titleColor: theme.textPrimary,
            bodyColor: theme.textPrimary,
            borderColor: theme.tooltipBorder,
            borderWidth: 1,
            padding: 10,
            callbacks: {
              label: function (ctx) {
                const pt = trendPoints[ctx.dataIndex];
                let text = `Balance: ${formatINR(ctx.raw)}`;
                if (pt && pt.description && pt.description !== 'Current Balance') {
                  text += ` (${pt.description})`;
                }
                return text;
              }
            }
          }
        },
        scales: {
          x: {
            grid: { color: theme.gridColor, drawBorder: false },
            ticks: {
              color: theme.textSecondary,
              font: { family: 'inherit', size: 10 },
              maxTicksLimit: 8
            }
          },
          y: {
            grid: { color: theme.gridColor, drawBorder: false },
            ticks: {
              color: theme.textSecondary,
              font: { family: 'inherit', size: 11 },
              callback: function (val) { return '₹' + val.toLocaleString('en-IN'); }
            }
          }
        }
      }
    });
  }

  // Chart 5: Transaction Frequency (Daily/Weekly Activity Bar Chart)
  function renderChart5Frequency(freqPoints, theme) {
    const canvas = document.getElementById('chart-frequency');
    const emptyState = document.getElementById('empty-frequency-chart');
    if (!canvas) return;

    if (chartFrequency) {
      chartFrequency.destroy();
      chartFrequency = null;
    }

    if (!freqPoints || freqPoints.length === 0) {
      canvas.style.display = 'none';
      if (emptyState) emptyState.classList.add('visible');
      return;
    } else {
      canvas.style.display = 'block';
      if (emptyState) emptyState.classList.remove('visible');
    }

    const labels = freqPoints.map(f => f.dateLabel);
    const deposits = freqPoints.map(f => f.depositCount);
    const withdrawals = freqPoints.map(f => f.withdrawalCount);
    const transfers = freqPoints.map(f => f.transferCount);

    chartFrequency = new Chart(canvas, {
      type: 'bar',
      data: {
        labels: labels,
        datasets: [
          {
            label: 'Deposits',
            data: deposits,
            backgroundColor: theme.green,
            borderRadius: 3,
            stack: 'combined'
          },
          {
            label: 'Withdrawals',
            data: withdrawals,
            backgroundColor: theme.copper,
            borderRadius: 3,
            stack: 'combined'
          },
          {
            label: 'Transfers',
            data: transfers,
            backgroundColor: theme.blue,
            borderRadius: 3,
            stack: 'combined'
          }
        ]
      },
      options: {
        responsive: true,
        maintainAspectRatio: false,
        plugins: {
          legend: {
            position: 'top',
            labels: {
              color: theme.textPrimary,
              font: { family: 'inherit', size: 12, weight: '600' },
              boxWidth: 14
            }
          },
          tooltip: {
            backgroundColor: theme.tooltipBg,
            titleColor: theme.textPrimary,
            bodyColor: theme.textPrimary,
            borderColor: theme.tooltipBorder,
            borderWidth: 1,
            padding: 10,
            callbacks: {
              afterBody: function (items) {
                const idx = items[0].dataIndex;
                const f = freqPoints[idx];
                return f && f.volume ? `Total Volume: ${formatINR(f.volume)}` : '';
              }
            }
          }
        },
        scales: {
          x: {
            grid: { color: theme.gridColor, drawBorder: false },
            ticks: {
              color: theme.textSecondary,
              font: { family: 'inherit', size: 10 },
              maxTicksLimit: 14
            }
          },
          y: {
            beginAtZero: true,
            grid: { color: theme.gridColor, drawBorder: false },
            ticks: {
              stepSize: 1,
              color: theme.textSecondary,
              font: { family: 'inherit', size: 11 }
            }
          }
        }
      }
    });
  }

  // Render Recent Activity Table
  function renderRecentActivity(txList) {
    if (!recentTbody) return;

    if (!txList || txList.length === 0) {
      recentTbody.innerHTML = `
        <tr>
          <td colspan="6" style="text-align: center; color: var(--text-secondary); padding: 32px;">
            <svg width="32" height="32" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.5" style="margin-bottom: 8px; opacity: 0.6;"><circle cx="12" cy="12" r="10"></circle><line x1="12" y1="8" x2="12" y2="12"></line><line x1="12" y1="16" x2="12.01" y2="16"></line></svg>
            <div>No transactions recorded within this selected date range.</div>
          </td>
        </tr>
      `;
      return;
    }

    recentTbody.innerHTML = txList.map(tx => {
      let badgeClass = 'deposit';
      let typeLabel = tx.type;
      let amountPrefix = '+';
      let amountColor = '#287D5A';

      if (tx.type === 'DEPOSIT') {
        badgeClass = 'deposit';
        typeLabel = 'Deposit';
        amountPrefix = '+';
        amountColor = '#287D5A';
      } else if (tx.type === 'WITHDRAWAL') {
        badgeClass = 'withdrawal';
        typeLabel = 'Withdrawal';
        amountPrefix = '-';
        amountColor = 'var(--accent)';
      } else if (tx.type === 'TRANSFER_SENT') {
        badgeClass = 'transfer-sent';
        typeLabel = 'Transfer Sent';
        amountPrefix = '-';
        amountColor = '#5A7EAC';
      } else if (tx.type === 'TRANSFER_RECEIVED') {
        badgeClass = 'transfer-rec';
        typeLabel = 'Transfer Received';
        amountPrefix = '+';
        amountColor = '#287D5A';
      }

      return `
        <tr>
          <td style="color: var(--text-secondary); font-size: 0.84rem;">${tx.date}</td>
          <td><span class="type-badge ${badgeClass}">${typeLabel}</span></td>
          <td style="font-family: monospace; font-size: 0.82rem; color: var(--text-secondary);">${tx.reference}</td>
          <td style="font-weight: 700; color: ${amountColor};">${amountPrefix}${formatINR(tx.amount)}</td>
          <td style="color: var(--text-primary); font-variant-numeric: tabular-nums;">${formatINR(tx.balanceAfter)}</td>
          <td><span class="status-badge success">● ${tx.status}</span></td>
        </tr>
      `;
    }).join('');
  }

  // Reactive listener for currency selector changes
  window.addEventListener('vaultx:currency-changed', () => {
    if (cachedOverviewData) {
      renderOverview(cachedOverviewData);
    }
  });

  // Self-bootstrapping
  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', init);
  } else {
    init();
  }

})();

