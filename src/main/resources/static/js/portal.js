(() => {
  "use strict";
  const dialog = document.getElementById("access-dialog");
  const open = document.getElementById("access-open");
  const form = document.getElementById("access-form");
  const defaults = {
    textScale: "100",
    contrast: "off",
    colorVision: "normal",
    focusHighlight: false,
    readingGuide: false,
    readableFont: false,
    largeControls: false,
    visualAlerts: false,
    captions: false,
    signLanguage: false,
  };
  let settings = { ...defaults };
  try {
    const saved = JSON.parse(localStorage.getItem("imperio-accessibility") || "{}");
    for (const key in defaults) {
      if (typeof saved[key] === typeof defaults[key]) settings[key] = saved[key];
    }
  } catch (_) {}
  function apply() {
    const root = document.documentElement;
    const classes = [
      "text-125",
      "text-150",
      "access-dark",
      "access-light",
      "access-protanopia",
      "access-deuteranopia",
      "access-tritanopia",
      "access-monochrome",
      "access-focus",
      "access-readable",
      "access-large",
      "access-visual",
    ];
    root.classList.remove(...classes);
    if (["125", "150"].includes(settings.textScale))
      root.classList.add("text-" + settings.textScale);
    if (["dark", "light"].includes(settings.contrast))
      root.classList.add("access-" + settings.contrast);
    if (["protanopia", "deuteranopia", "tritanopia", "monochrome"].includes(settings.colorVision))
      root.classList.add("access-" + settings.colorVision);
    for (const [key, cls] of Object.entries({
      focusHighlight: "access-focus",
      readableFont: "access-readable",
      largeControls: "access-large",
      visualAlerts: "access-visual",
    }))
      if (settings[key]) root.classList.add(cls);
    document.getElementById("reading-guide").hidden = !settings.readingGuide;
    for (const key in defaults) {
      const el = form.elements.namedItem(key);
      if (el.type === "checkbox") el.checked = settings[key];
      else el.value = settings[key];
    }
    try {
      localStorage.setItem("imperio-accessibility", JSON.stringify(settings));
    } catch (_) {}
  }
  open.addEventListener("click", () => {
    dialog.showModal();
    open.setAttribute("aria-expanded", "true");
  });
  document.getElementById("access-close").addEventListener("click", () => dialog.close());
  dialog.addEventListener("keydown", (event) => {
    if (event.key !== "Tab") return;
    const controls = [...dialog.querySelectorAll("button,input,select,a[href]")].filter(
      (el) => !el.disabled,
    );
    const first = controls[0],
      last = controls[controls.length - 1];
    if (event.shiftKey && document.activeElement === first) {
      event.preventDefault();
      last.focus();
    } else if (!event.shiftKey && document.activeElement === last) {
      event.preventDefault();
      first.focus();
    }
  });
  dialog.addEventListener("close", () => {
    open.setAttribute("aria-expanded", "false");
    open.focus();
  });
  form.addEventListener("change", () => {
    for (const key in defaults) {
      const el = form.elements.namedItem(key);
      settings[key] = el.type === "checkbox" ? el.checked : el.value;
    }
    apply();
  });
  form.addEventListener("reset", (event) => {
    event.preventDefault();
    settings = { ...defaults };
    apply();
  });
  document.addEventListener("pointermove", (event) => {
    if (settings.readingGuide)
      document.getElementById("reading-guide").style.top = event.clientY - 18 + "px";
  });
  // Positioning is set via CSSOM; no inline script or unsafe-inline is required.
  const start = document.getElementById("start");
  const end = document.getElementById("end");
  if (start && end)
    start.addEventListener("change", () => {
      end.min = start.value;
    });
  const error = document.querySelector(".error-summary[tabindex]");
  const documentInput = document.getElementById("document");
  if (documentInput)
    documentInput.addEventListener("change", () => {
      document.getElementById("selected-file").textContent =
        documentInput.files[0]?.name || "Ningún archivo seleccionado";
    });
  if (error) error.focus();
  apply();
})();
