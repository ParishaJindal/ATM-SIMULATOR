/**
 * VaultX ATM Simulation System - Theme Controller (theme.js)
 * Course: Programming in Java (25CSE0202)
 *
 * Manages user theme toggling, localStorage persistence, outline SVG icon
 * state updates, and dynamic OS preference listening.
 */
(function () {
  "use strict";

  var STORAGE_KEY = "vaultx-theme";

  // Banking-grade outline SVG icons (no emojis, clean 2px strokes)
  // Sun icon: displayed when in dark mode (click to switch to light mode)
  var SUN_ICON = '<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true" focusable="false"><circle cx="12" cy="12" r="5"></circle><line x1="12" y1="1" x2="12" y2="3"></line><line x1="12" y1="21" x2="12" y2="23"></line><line x1="4.22" y1="4.22" x2="5.64" y2="5.64"></line><line x1="18.36" y1="18.36" x2="19.78" y2="19.78"></line><line x1="1" y1="12" x2="3" y2="12"></line><line x1="21" y1="12" x2="23" y2="12"></line><line x1="4.22" y1="19.78" x2="5.64" y2="18.36"></line><line x1="18.36" y1="5.64" x2="19.78" y2="4.22"></line></svg>';

  // Moon icon: displayed when in light mode (click to switch to dark mode)
  var MOON_ICON = '<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true" focusable="false"><path d="M21 12.79A9 9 0 1 1 11.21 3 7 7 0 0 0 21 12.79z"></path></svg>';

  function getCurrentTheme() {
    return document.documentElement.getAttribute("data-theme") || "light";
  }

  function applyTheme(theme, saveToStorage) {
    var validTheme = (theme === "dark") ? "dark" : "light";
    document.documentElement.setAttribute("data-theme", validTheme);

    if (saveToStorage) {
      try {
        localStorage.setItem(STORAGE_KEY, validTheme);
      } catch (err) {
        console.warn("VaultX Theme: Unable to persist preference to localStorage.", err);
      }
    }

    updateToggleButtons(validTheme);
  }

  function updateToggleButtons(theme) {
    var buttons = document.querySelectorAll(".theme-toggle-btn");
    buttons.forEach(function (btn) {
      if (theme === "dark") {
        btn.innerHTML = SUN_ICON + '<span class="sr-only">Switch to Light Mode</span>';
        btn.setAttribute("aria-label", "Switch to Light Mode");
        btn.setAttribute("title", "Switch to Light Mode");
      } else {
        btn.innerHTML = MOON_ICON + '<span class="sr-only">Switch to Dark Mode</span>';
        btn.setAttribute("aria-label", "Switch to Dark Mode");
        btn.setAttribute("title", "Switch to Dark Mode");
      }
    });
  }

  function toggleTheme() {
    var current = getCurrentTheme();
    var next = (current === "dark") ? "light" : "dark";
    applyTheme(next, true);
  }

  function setupSystemListener() {
    if (!window.matchMedia) return;
    var mediaQuery = window.matchMedia("(prefers-color-scheme: dark)");

    var handleChange = function (e) {
      var savedPref = null;
      try {
        savedPref = localStorage.getItem(STORAGE_KEY);
      } catch (err) {}

      // Only follow OS shifts when the user has not explicitly locked a manual preference
      if (!savedPref) {
        applyTheme(e.matches ? "dark" : "light", false);
      }
    };

    if (mediaQuery.addEventListener) {
      mediaQuery.addEventListener("change", handleChange);
    } else if (mediaQuery.addListener) {
      mediaQuery.addListener(handleChange);
    }
  }

  function init() {
    var current = getCurrentTheme();
    updateToggleButtons(current);

    // Event delegation so dynamic navigation bars work immediately
    document.addEventListener("click", function (e) {
      var btn = e.target.closest(".theme-toggle-btn");
      if (btn) {
        e.preventDefault();
        toggleTheme();
      }
    });

    setupSystemListener();
  }

  if (document.readyState === "loading") {
    document.addEventListener("DOMContentLoaded", init);
  } else {
    init();
  }

  // Programmatic API for testing or external scripts
  window.VaultXTheme = {
    get: getCurrentTheme,
    set: function (t) { applyTheme(t, true); },
    toggle: toggleTheme
  };
})();

