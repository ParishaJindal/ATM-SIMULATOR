/**
 * ========================================================
 * VAULTX ATM SIMULATION SYSTEM - CURRENCY MANAGER (currency.js)
 * Course: Programming in Java (25CSE0202)
 *
 * Core currency management, conversion, and UI selector module.
 * - Base Currency: INR (₹)
 * - Supported Display Currencies: INR (₹), USD ($), EUR (€), GBP (£)
 * - Persists preference locally in localStorage and remotely in user profile.
 * - Dispatches 'vaultx:currency-changed' custom event when switched.
 * ========================================================
 */

const Currency = {
  BASE_CURRENCY: "INR",

  SUPPORTED: {
    INR: {
      code: "INR",
      symbol: "₹",
      name: "Indian Rupee",
      flag: "🇮🇳",
      locale: "en-IN"
    },
    USD: {
      code: "USD",
      symbol: "$",
      name: "US Dollar",
      flag: "🇺🇸",
      locale: "en-US"
    },
    EUR: {
      code: "EUR",
      symbol: "€",
      name: "Euro",
      flag: "🇪🇺",
      locale: "de-DE"
    },
    GBP: {
      code: "GBP",
      symbol: "£",
      name: "British Pound",
      flag: "🇬🇧",
      locale: "en-GB"
    }
  },

  STORAGE_KEY: "vaultx_preferred_currency",

  // Cached rates (1 INR = X target currency)
  rates: {
    INR: 1.0,
    USD: 0.010655,
    EUR: 0.009600,
    GBP: 0.008025
  },

  lastUpdated: null,
  rateSource: "benchmark",

  /**
   * Retrieves current preferred display currency (defaults to INR).
   */
  getPreferredCurrency() {
    const saved = localStorage.getItem(this.STORAGE_KEY);
    if (saved && this.SUPPORTED[saved.toUpperCase()]) {
      return saved.toUpperCase();
    }
    return this.BASE_CURRENCY;
  },

  /**
   * Returns metadata for given currency code.
   */
  getCurrencyInfo(code) {
    const key = (code || this.getPreferredCurrency()).toUpperCase();
    return this.SUPPORTED[key] || this.SUPPORTED.INR;
  },

  /**
   * Sets preferred display currency, stores it, updates UI and notifies listeners.
   */
  async setPreferredCurrency(code, saveToServer = true) {
    if (!code || !this.SUPPORTED[code.toUpperCase()]) {
      console.warn("Unsupported currency requested:", code);
      return;
    }
    const cleanCode = code.toUpperCase();
    localStorage.setItem(this.STORAGE_KEY, cleanCode);

    // Update dropdown UI if present
    this.updateDropdownUI(cleanCode);

    // Dispatch custom event for all page views/charts to re-render
    const event = new CustomEvent("vaultx:currency-changed", {
      detail: {
        currency: cleanCode,
        info: this.SUPPORTED[cleanCode],
        rate: this.rates[cleanCode] || 1.0,
        isBase: cleanCode === this.BASE_CURRENCY
      }
    });
    window.dispatchEvent(event);

    // Persist to user profile on backend if authenticated
    if (saveToServer && typeof API !== "undefined" && API.currency && API.currency.setPreference) {
      try {
        await API.currency.setPreference(cleanCode);
      } catch (err) {
        // Silently tolerate if not logged in or network error
        console.debug("Could not persist currency preference to backend:", err.message);
      }
    }
  },

  /**
   * Converts an amount from base currency (INR) to the target currency.
   */
  convert(amountInInr, targetCurrency = null) {
    const num = parseFloat(amountInInr);
    if (isNaN(num)) return 0;

    const target = (targetCurrency || this.getPreferredCurrency()).toUpperCase();
    if (target === this.BASE_CURRENCY) {
      return num;
    }

    const rate = this.rates[target] || 1.0;
    return num * rate;
  },

  /**
   * Formats an amount (in base INR) into formatted currency string.
   * If targetCurrency is omitted, formats in user's preferred display currency.
   */
  format(amountInInr, targetCurrency = null, options = {}) {
    const num = parseFloat(amountInInr);
    if (isNaN(num)) {
      const info = this.getCurrencyInfo(targetCurrency);
      return `${info.symbol}0.00`;
    }

    const target = (targetCurrency || this.getPreferredCurrency()).toUpperCase();
    const info = this.getCurrencyInfo(target);
    const converted = this.convert(num, target);

    try {
      if (target === "INR") {
        // Enforce Indian numbering system (Lakhs / Crores: 1,25,000.00)
        return new Intl.NumberFormat("en-IN", {
          style: "currency",
          currency: "INR",
          minimumFractionDigits: options.minimumFractionDigits ?? 2,
          maximumFractionDigits: options.maximumFractionDigits ?? 2
        }).format(converted);
      } else {
        return new Intl.NumberFormat(info.locale, {
          style: "currency",
          currency: target,
          minimumFractionDigits: options.minimumFractionDigits ?? 2,
          maximumFractionDigits: options.maximumFractionDigits ?? 2
        }).format(converted);
      }
    } catch (e) {
      return `${info.symbol}${converted.toFixed(2)}`;
    }
  },

  /**
   * Always formats amount strictly in base currency INR (₹1,25,000.00).
   */
  formatBase(amountInInr, options = {}) {
    return this.format(amountInInr, "INR", options);
  },

  /**
   * Returns a display string indicating conversion rate, e.g. "1 INR ≈ $0.010655".
   */
  getRateText(targetCurrency = null) {
    const target = (targetCurrency || this.getPreferredCurrency()).toUpperCase();
    if (target === "INR") return "1 INR = ₹1.00";
    const rate = this.rates[target] || 1.0;
    const info = this.getCurrencyInfo(target);
    return `1 INR ≈ ${info.symbol}${rate.toFixed(6)} ${target}`;
  },

  /**
   * Fetches latest exchange rates from backend.
   */
  async fetchRates() {
    if (typeof API === "undefined" || !API.currency || !API.currency.getRates) {
      return;
    }
    try {
      const res = await API.currency.getRates();
      if (res && res.success && res.data && res.data.rates) {
        this.rates = { ...this.rates, ...res.data.rates };
        this.lastUpdated = res.data.lastUpdated;
        this.rateSource = res.data.source || "live";
        this.updateDropdownFooter();
      }
    } catch (e) {
      console.debug("Using benchmark exchange rates:", e.message);
    }
  },

  /**
   * Fetches user's saved currency preference from backend.
   */
  async fetchUserPreference() {
    if (typeof API === "undefined" || !API.currency || !API.currency.getPreference) {
      return;
    }
    try {
      const res = await API.currency.getPreference();
      if (res && res.success && res.data && res.data.preferredCurrency) {
        const serverPref = res.data.preferredCurrency.toUpperCase();
        if (this.SUPPORTED[serverPref]) {
          localStorage.setItem(this.STORAGE_KEY, serverPref);
          this.updateDropdownUI(serverPref);
          // Dispatch change event silently to align views
          window.dispatchEvent(new CustomEvent("vaultx:currency-changed", {
            detail: {
              currency: serverPref,
              info: this.SUPPORTED[serverPref],
              rate: this.rates[serverPref] || 1.0,
              isBase: serverPref === this.BASE_CURRENCY
            }
          }));
        }
      }
    } catch (e) {
      // Ignored if unauthenticated
    }
  },

  /**
   * Mounts the Currency Selector dropdown component into the header.
   */
  mountDropdown(container = null) {
    let target = container;

    // Look for explicit container first
    if (!target) {
      target = document.getElementById("currency-selector-container");
    }

    // Fallback: place right before .theme-toggle-btn's parent <li>
    if (!target) {
      const themeBtn = document.querySelector(".theme-toggle-btn");
      if (themeBtn && themeBtn.parentElement && themeBtn.parentElement.parentElement) {
        const li = document.createElement("li");
        li.className = "currency-nav-item";
        themeBtn.parentElement.parentElement.insertBefore(li, themeBtn.parentElement);
        target = li;
      }
    }

    if (!target) return;

    const currentCode = this.getPreferredCurrency();
    const currentInfo = this.getCurrencyInfo(currentCode);

    target.innerHTML = `
      <div class="currency-selector-wrapper" id="currency-selector-root">
        <button type="button" 
                class="currency-selector-btn" 
                id="currency-selector-btn"
                aria-label="Select Currency. Current: ${currentCode}" 
                aria-haspopup="true" 
                aria-expanded="false" 
                title="Change display currency (Base is INR ₹)">
          <span class="currency-globe-icon">
            <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
              <circle cx="12" cy="12" r="10"></circle>
              <line x1="2" y1="12" x2="22" y2="12"></line>
              <path d="M12 2a15.3 15.3 0 0 1 4 10 15.3 15.3 0 0 1-4 10 15.3 15.3 0 0 1-4-10 15.3 15.3 0 0 1 4-10z"></path>
            </svg>
          </span>
          <span class="currency-selector-label">
            <span class="currency-prefix">Currency:</span>
            <span class="currency-selector-code" id="currency-btn-code">${currentCode} (${currentInfo.symbol})</span>
          </span>
          <svg class="currency-chevron-icon" width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.5" stroke-linecap="round" stroke-linejoin="round">
            <polyline points="6 9 12 15 18 9"></polyline>
          </svg>
        </button>

        <div class="currency-dropdown-menu" id="currency-dropdown-menu" role="menu" aria-labelledby="currency-selector-btn">
          <div class="currency-dropdown-header">
            <div class="currency-dropdown-title">Display Currency</div>
            <div class="currency-dropdown-subtitle">Base banking operations: INR (₹)</div>
          </div>
          <ul class="currency-options-list" role="none">
            ${Object.values(this.SUPPORTED).map(curr => `
              <li role="none">
                <button type="button" 
                        class="currency-option-item ${curr.code === currentCode ? 'active' : ''}" 
                        data-currency="${curr.code}" 
                        role="menuitem">
                  <div class="currency-opt-left">
                    <span class="currency-opt-flag">${curr.flag}</span>
                    <div class="currency-opt-info">
                      <div class="currency-opt-code-row">
                        <span class="currency-opt-code">${curr.code}</span>
                        <span class="currency-opt-symbol">(${curr.symbol})</span>
                      </div>
                      <span class="currency-opt-name">${curr.name}</span>
                    </div>
                  </div>
                  <span class="currency-opt-check" aria-hidden="${curr.code !== currentCode}">
                    <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.5" stroke-linecap="round" stroke-linejoin="round">
                      <polyline points="20 6 9 17 4 12"></polyline>
                    </svg>
                  </span>
                </button>
              </li>
            `).join('')}
          </ul>
          <div class="currency-dropdown-footer" id="currency-dropdown-footer">
            <span class="currency-rate-badge" id="currency-footer-rate">${this.getRateText(currentCode)}</span>
            <span class="currency-note-disclaimer">All transactions execute in INR. Display converted at live benchmark rates.</span>
          </div>
        </div>
      </div>
    `;

    this.bindDropdownEvents();
  },

  /**
   * Attaches event listeners for dropdown open, close, option select, keyboard navigation.
   */
  bindDropdownEvents() {
    const btn = document.getElementById("currency-selector-btn");
    const menu = document.getElementById("currency-dropdown-menu");
    if (!btn || !menu) return;

    const toggleMenu = (open) => {
      const isExpanded = btn.getAttribute("aria-expanded") === "true";
      const shouldOpen = open !== undefined ? open : !isExpanded;
      btn.setAttribute("aria-expanded", shouldOpen ? "true" : "false");
      if (shouldOpen) {
        menu.classList.add("show");
      } else {
        menu.classList.remove("show");
      }
    };

    btn.addEventListener("click", (e) => {
      e.stopPropagation();
      toggleMenu();
    });

    // Close on outside click
    document.addEventListener("click", (e) => {
      if (!e.target.closest("#currency-selector-root")) {
        toggleMenu(false);
      }
    });

    // Keyboard support: Escape to close
    document.addEventListener("keydown", (e) => {
      if (e.key === "Escape" && menu.classList.contains("show")) {
        toggleMenu(false);
        btn.focus();
      }
    });

    // Option items click
    menu.querySelectorAll(".currency-option-item").forEach(item => {
      item.addEventListener("click", (e) => {
        e.stopPropagation();
        const code = item.getAttribute("data-currency");
        if (code) {
          this.setPreferredCurrency(code, true);
          toggleMenu(false);
        }
      });
    });
  },

  /**
   * Updates dropdown checkmarks, button label, and footer note.
   */
  updateDropdownUI(currentCode) {
    const info = this.getCurrencyInfo(currentCode);
    const codeSpan = document.getElementById("currency-btn-code");
    if (codeSpan) {
      codeSpan.textContent = `${currentCode} (${info.symbol})`;
    }

    const btn = document.getElementById("currency-selector-btn");
    if (btn) {
      btn.setAttribute("aria-label", `Select Currency. Current: ${currentCode}`);
    }

    // Update active class on options
    document.querySelectorAll(".currency-option-item").forEach(item => {
      const itemCode = item.getAttribute("data-currency");
      if (itemCode === currentCode) {
        item.classList.add("active");
        const check = item.querySelector(".currency-opt-check");
        if (check) check.setAttribute("aria-hidden", "false");
      } else {
        item.classList.remove("active");
        const check = item.querySelector(".currency-opt-check");
        if (check) check.setAttribute("aria-hidden", "true");
      }
    });

    this.updateDropdownFooter();
  },

  /**
   * Updates rate badge in the dropdown footer.
   */
  updateDropdownFooter() {
    const rateBadge = document.getElementById("currency-footer-rate");
    if (rateBadge) {
      rateBadge.textContent = this.getRateText();
    }
  },

  /**
   * Initialize currency manager on page load.
   */
  async init() {
    this.mountDropdown();
    // Fetch rates and preference asynchronously without blocking
    this.fetchRates();
    this.fetchUserPreference();
  }
};

// Auto-initialize when DOM is ready
if (document.readyState === "loading") {
  document.addEventListener("DOMContentLoaded", () => Currency.init());
} else {
  Currency.init();
}

