/**
 * VaultX ATM Simulation System - Instant Theme Initializer (theme-init.js)
 * Course: Programming in Java (25CSE0202)
 *
 * Runs synchronously in <head> before DOM rendering to eliminate any
 * Flash of Unstyled/Wrong Theme (FOUC).
 */
(function () {
  "use strict";

  try {
    var STORAGE_KEY = "vaultx-theme";
    var storedTheme = localStorage.getItem(STORAGE_KEY);
    var activeTheme = "light";

    if (storedTheme === "dark" || storedTheme === "light") {
      activeTheme = storedTheme;
    } else if (window.matchMedia && window.matchMedia("(prefers-color-scheme: dark)").matches) {
      activeTheme = "dark";
    }

    document.documentElement.setAttribute("data-theme", activeTheme);
  } catch (e) {
    // Fallback safely to light theme if localStorage or matchMedia is restricted
    document.documentElement.setAttribute("data-theme", "light");
  }
})();

