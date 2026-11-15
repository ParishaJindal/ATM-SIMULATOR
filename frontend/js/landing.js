/**
 * VaultX ATM Simulation System - Premium Landing Page Controller (landing.js)
 * Pure vanilla JavaScript managing navigation, mobile drawer,
 * scroll styling, and interaction.
 */
(function () {
  "use strict";

  function initLandingPage() {
    var header = document.querySelector(".landing-header");
    var mobileToggle = document.getElementById("mobileNavToggle");
    var mobileDrawer = document.getElementById("mobileNavDrawer");
    var navLinks = document.querySelectorAll(".landing-nav-link");

    // 1. Header scroll shadow
    function handleScroll() {
      if (!header) return;
      if (window.scrollY > 20) {
        header.classList.add("scrolled");
      } else {
        header.classList.remove("scrolled");
      }
    }

    window.addEventListener("scroll", handleScroll, { passive: true });
    handleScroll();

    // 2. Mobile Nav Toggle
    if (mobileToggle && mobileDrawer) {
      mobileToggle.addEventListener("click", function (e) {
        e.stopPropagation();
        var isOpen = mobileDrawer.classList.contains("open");
        if (isOpen) {
          mobileDrawer.classList.remove("open");
          mobileToggle.classList.remove("open");
          mobileToggle.setAttribute("aria-expanded", "false");
        } else {
          mobileDrawer.classList.add("open");
          mobileToggle.classList.add("open");
          mobileToggle.setAttribute("aria-expanded", "true");
        }
      });

      // Close mobile drawer when clicking outside
      document.addEventListener("click", function (e) {
        if (!mobileDrawer.contains(e.target) && !mobileToggle.contains(e.target)) {
          mobileDrawer.classList.remove("open");
          mobileToggle.classList.remove("open");
          mobileToggle.setAttribute("aria-expanded", "false");
        }
      });
    }

    // 3. Smooth scrolling for internal anchors & close mobile menu on click
    navLinks.forEach(function (link) {
      link.addEventListener("click", function (e) {
        var href = link.getAttribute("href");
        if (href && href.startsWith("#") && href.length > 1) {
          var targetElem = document.querySelector(href);
          if (targetElem) {
            e.preventDefault();
            var headerHeight = header ? header.offsetHeight : 72;
            var targetPosition = targetElem.getBoundingClientRect().top + window.pageYOffset - headerHeight - 16;
            window.scrollTo({
              top: targetPosition,
              behavior: "smooth"
            });
          }
        }

        // Close mobile drawer if open
        if (mobileDrawer && mobileDrawer.classList.contains("open")) {
          mobileDrawer.classList.remove("open");
          if (mobileToggle) {
            mobileToggle.classList.remove("open");
            mobileToggle.setAttribute("aria-expanded", "false");
          }
        }
      });
    });

    // 4. ScrollSpy for active nav link
    var sections = [
      { id: "hero", linkHref: "#hero" },
      { id: "features", linkHref: "#features" },
      { id: "how-it-works", linkHref: "#how-it-works" },
      { id: "about", linkHref: "#about" }
    ];

    function updateActiveNav() {
      var scrollPos = window.scrollY + 140;
      var activeId = "hero";

      sections.forEach(function (sec) {
        var el = document.getElementById(sec.id);
        if (el) {
          var top = el.offsetTop;
          var height = el.offsetHeight;
          if (scrollPos >= top && scrollPos < top + height) {
            activeId = sec.id;
          }
        }
      });

      navLinks.forEach(function (link) {
        var href = link.getAttribute("href");
        if (href === "#" + activeId || (activeId === "hero" && (href === "#" || href === "index.html" || href === "#hero"))) {
          link.classList.add("active");
        } else if (href && href.startsWith("#")) {
          link.classList.remove("active");
        }
      });
    }

    window.addEventListener("scroll", updateActiveNav, { passive: true });
    updateActiveNav();
  }

  if (document.readyState === "loading") {
    document.addEventListener("DOMContentLoaded", initLandingPage);
  } else {
    initLandingPage();
  }
})();

