(function () {
  var previewData = {
    windows: {
      src: "assets/windows-agent-ui.png",
      alt: "Mobile Mouse Windows Desktop Agent Dashboard",
      title: "Windows Desktop Agent",
      desc: "A clean desktop dashboard displaying connection status, connected phone identity, live Wi-Fi latency, local endpoint details, and a scannable QR code.",
      bullets: [
        "Displays local IPv4 address, UDP port 5354, and real-time latency",
        "Generates an ISO-18004 QR code encoding the local endpoint",
        "Includes Pair Devices activity diagnostics, listener settings, and one-click disconnect"
      ]
    },
    mouse: {
      src: "assets/mobile-mouse-mode.png",
      alt: "Mobile Mouse Android Mouse Mode Interface",
      title: "Mouse Mode (Portrait)",
      desc: "Full-area capacitive touchpad paired with tactile Left Click, Right Click, and a central 3D knurled Scroll Wheel for natural desktop navigation.",
      bullets: [
        "High-frequency relative cursor tracking via UDP MOVE packets",
        "Single-tap touchpad click plus press-and-hold Left and Right buttons",
        "Vertical drag scroll wheel with smooth rotational feedback"
      ]
    },
    type: {
      src: "assets/mobile-type-mode.png",
      alt: "Mobile Mouse Android Type Mode Interface",
      title: "Type Mode (Portrait)",
      desc: "Combines a top pointer touchpad with an integrated dark QWERTY keyboard, quick word suggestions, symbol toggle, and system IME fallback.",
      bullets: [
        "Point and click directly into text fields from the upper touchpad",
        "Streams Unicode characters directly to Windows via SendInput",
        "Includes ?123 symbol layer, Shift/Caps lock, repeatable Backspace, and Enter"
      ]
    },
    keyboard: {
      src: "assets/mobile-keyboard-mode.png",
      alt: "Mobile Mouse Android Landscape Full Keyboard Interface",
      title: "Keyboard Mode (Landscape)",
      desc: "Automatically rotates to landscape for a complete 104-key desktop keyboard including function keys, navigation cluster, arrow keys, and numeric keypad.",
      bullets: [
        "Full F1-F12 row, Esc, PrtSc, Scroll Lock, Pause, and navigation block",
        "Dedicated 10-key numeric keypad with tall + and Enter keys",
        "Supports sticky and multi-touch modifiers for Ctrl, Shift, Alt, and Win shortcuts"
      ]
    }
  };

  var tabs = document.querySelectorAll(".preview-tab");
  var galleryItems = document.querySelectorAll(".gallery-item");
  var imgEl = document.getElementById("preview-image");
  var titleEl = document.getElementById("preview-title");
  var descEl = document.getElementById("preview-desc");
  var listEl = document.getElementById("preview-list");

  function selectPreview(key) {
    var item = previewData[key];
    if (!item || !imgEl) return;

    tabs.forEach(function (btn) {
      btn.classList.toggle("active", btn.getAttribute("data-preview") === key);
    });

    imgEl.src = item.src;
    imgEl.alt = item.alt;
    titleEl.textContent = item.title;
    descEl.textContent = item.desc;

    listEl.innerHTML = "";
    item.bullets.forEach(function (text) {
      var li = document.createElement("li");
      li.innerHTML =
        '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><polyline points="20 6 9 17 4 12"></polyline></svg>' +
        "<span>" + text + "</span>";
      listEl.appendChild(li);
    });
  }

  tabs.forEach(function (btn) {
    btn.addEventListener("click", function () {
      selectPreview(btn.getAttribute("data-preview"));
    });
  });

  galleryItems.forEach(function (card) {
    card.addEventListener("click", function () {
      var key = card.getAttribute("data-preview");
      selectPreview(key);
      var stage = document.getElementById("ui-preview");
      if (stage) stage.scrollIntoView({ behavior: "smooth", block: "start" });
    });
  });

  var menuBtn = document.getElementById("menu-toggle");
  var navLinks = document.getElementById("nav-links");
  if (menuBtn && navLinks) {
    menuBtn.addEventListener("click", function () {
      navLinks.classList.toggle("open");
    });
    navLinks.querySelectorAll("a").forEach(function (link) {
      link.addEventListener("click", function () {
        navLinks.classList.remove("open");
      });
    });
  }

  document.querySelectorAll(".btn-copy").forEach(function (btn) {
    btn.addEventListener("click", function () {
      var targetId = btn.getAttribute("data-copy-target");
      var target = targetId ? document.getElementById(targetId) : null;
      var text = target ? target.textContent.trim() : btn.getAttribute("data-copy-text");
      if (!text) return;

      if (navigator.clipboard && navigator.clipboard.writeText) {
        navigator.clipboard.writeText(text).then(function () {
          var original = btn.textContent;
          btn.textContent = "Copied";
          setTimeout(function () {
            btn.textContent = original;
          }, 1500);
        });
      }
    });
  });

  selectPreview("windows");
})();
