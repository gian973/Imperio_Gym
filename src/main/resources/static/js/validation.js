// Independent module shared by registration, security and staff forms.
const encoder = new TextEncoder();

function passwordRules(value) {
  return {
    length: value.length >= 8,
    upper: /[A-Z]/.test(value),
    lower: /[a-z]/.test(value),
    extra: /[0-9]|[^A-Za-z0-9\s]/.test(value),
    limit: value.length <= 64 && encoder.encode(value).length <= 72,
  };
}

document.querySelectorAll("[data-toggle-password]").forEach((button) => {
  const input = document.getElementById(button.dataset.togglePassword);
  if (!input) return;
  button.hidden = false;
  button.addEventListener("click", () => {
    const visible = input.type === "password";
    input.type = visible ? "text" : "password";
    button.setAttribute("aria-pressed", String(visible));
    button.setAttribute("aria-label", visible ? "Ocultar contraseña" : "Mostrar contraseña");
  });
});

document.querySelectorAll("form[data-live-validation]").forEach((form) => {
  const fields = [...form.querySelectorAll("input:not([type=hidden]),select,textarea")];
  const touched = new Set();
  const password = form.querySelector("[data-strong-password]");
  const confirm = form.querySelector("[data-confirm-password]");
  const feedback = form.querySelector("[data-password-feedback]");
  const start = form.elements.namedItem("horaInicio");
  const end = form.elements.namedItem("horaFin");
  let submitted = false;

  function errorFor(input) {
    const value = input.value;
    if (input.validity.badInput)
      return input.name === "cupoMaximo"
        ? "El cupo debe ser un número entero mayor que 0."
        : "Escribe un valor válido.";
    if (input.required && (input.type === "checkbox" ? !input.checked : !value.trim())) {
      return input.type === "checkbox"
        ? "Debes aceptar las condiciones del portal."
        : "Completa este campo.";
    }
    if (
      input.type === "email" &&
      (input.validity.typeMismatch || !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(value))
    ) {
      return "Escribe un correo válido, por ejemplo: nombre@correo.com.";
    }
    if (input === password && !Object.values(passwordRules(value)).every(Boolean)) {
      return "La contraseña debe cumplir todos los requisitos indicados.";
    }
    if (input === confirm && value !== password.value) return "Las contraseñas no coinciden.";
    if (input === end && start?.value && value && value <= start.value) {
      return "La hora de fin debe ser posterior a la hora de inicio.";
    }
    if (
      input.name === "cupoMaximo" &&
      (!/^\d+$/.test(value) || Number(value) < 1 || Number(value) > 2147483647)
    ) {
      return "El cupo debe ser un número entero entre 1 y 2147483647.";
    }
    if (input.maxLength > 0 && value.length > input.maxLength)
      return `Usa hasta ${input.maxLength} caracteres.`;
    if (
      input.validity.typeMismatch ||
      input.validity.rangeOverflow ||
      input.validity.rangeUnderflow ||
      input.validity.stepMismatch
    ) {
      return "Revisa el valor de este campo.";
    }
    return "";
  }

  function render(input) {
    const message = errorFor(input);
    input.setCustomValidity(message);
    if (submitted || touched.has(input)) {
      input.setAttribute("aria-invalid", String(Boolean(message)));
      input.classList.toggle("field-valid", !message && Boolean(input.value));
      const error = document.getElementById(`${input.id}-error`);
      if (error) {
        const text =
          input === confirm && !message && input.value ? "Las contraseñas coinciden." : message;
        if (error.textContent !== text) error.textContent = text;
        error.classList.toggle("validation-success", !message && Boolean(input.value));
      }
    }
    return !message;
  }

  function strength() {
    if (!feedback) return;
    feedback.hidden = false;
    const rules = passwordRules(password.value);
    const score = ["length", "upper", "lower", "extra"].filter((key) => rules[key]).length;
    const valid = Object.values(rules).every(Boolean);
    const level = !password.value
      ? "Sin evaluar"
      : valid
        ? "Fuerte"
        : score >= 2
          ? "Media"
          : "Débil";
    const label = feedback.querySelector("[data-strength-label]");
    if (label.textContent !== level) label.textContent = level;
    feedback.querySelector("meter").value = valid ? 4 : Math.min(score, 3);
    feedback.querySelectorAll("[data-rule]").forEach((item) => {
      const met = Boolean(password.value) && rules[item.dataset.rule];
      item.classList.toggle("rule-met", met);
      item.setAttribute("aria-label", `${met ? "Cumplido" : "Pendiente"}: ${item.textContent}`);
    });
  }

  fields.forEach((input) => {
    input.addEventListener("input", () => {
      touched.add(input);
      render(input);
      if (input === password) {
        strength();
        if (confirm) render(confirm);
      }
      if (input === start && end) render(end);
      const status = form.querySelector("[data-form-status]");
      if (status) status.textContent = "";
    });
    input.addEventListener("blur", () => {
      touched.add(input);
      render(input);
    });
    input.addEventListener("change", () => {
      touched.add(input);
      render(input);
      if (input === start && end) render(end);
    });
  });
  form.addEventListener("submit", (event) => {
    submitted = true;
    const invalid = fields.filter((input) => !render(input));
    if (!invalid.length) return;
    event.preventDefault();
    const status = form.querySelector("[data-form-status]");
    if (status) status.textContent = "Revisa los campos señalados antes de continuar.";
    invalid[0].focus();
  });
  // Enable our accessible inline reporting only after handlers are installed.
  // Without JavaScript, native constraints and server validation remain active.
  form.noValidate = true;
  strength();
});
