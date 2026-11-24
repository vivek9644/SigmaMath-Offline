(function () {
  var STORAGE_KEY = "sigmamath_portal_lang";

  function resolveInitialLang() {
    try {
      var params = new URLSearchParams(window.location.search);
      var qLang = params.get("lang");
      if (qLang === "hi" || qLang === "en") return qLang;
      var saved = localStorage.getItem(STORAGE_KEY);
      if (saved === "hi" || saved === "en") return saved;
    } catch (_) {}
    return "en";
  }

  function applyLang(lang) {
    var root = document.documentElement;
    if (lang === "hi") {
      root.classList.add("lang-hi");
      root.setAttribute("lang", "hi");
    } else {
      root.classList.remove("lang-hi");
      root.setAttribute("lang", "en");
    }
    var btn = document.getElementById("lang-toggle-btn");
    if (btn) {
      btn.textContent = lang === "hi" ? "English" : "हिन्दी";
    }
  }

  window.toggleSigmaLang = function () {
    var next = document.documentElement.classList.contains("lang-hi") ? "en" : "hi";
    try {
      localStorage.setItem(STORAGE_KEY, next);
    } catch (_) {}
    applyLang(next);
  };

  function bindToggleButton() {
    var btn = document.getElementById("lang-toggle-btn");
    if (btn && !btn.dataset.sigmaBound) {
      btn.addEventListener("click", window.toggleSigmaLang);
      btn.dataset.sigmaBound = "true";
    }
  }

  document.addEventListener("DOMContentLoaded", function () {
    applyLang(resolveInitialLang());
    bindToggleButton();
  });

  applyLang(resolveInitialLang());
})();
