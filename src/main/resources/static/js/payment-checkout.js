const cardForm = document.querySelector(".checkout-card-form");

if (cardForm) {
  const fields = cardForm.elements;
  cardForm.querySelectorAll("[data-demo-credential]").forEach((button) => {
    button.addEventListener("click", () => {
      if (fields.cardNumber) {
        fields.cardNumber.value = button.dataset.identifier.replace(/(.{4})(?!$)/g, "$1 ");
        fields.cardHolder.value = button.dataset.holder;
        fields.expiry.value = button.dataset.expiry;
        fields.cvv.value = button.dataset.secret;
      } else {
        fields.phone.value = button.dataset.identifier;
        fields.code.value = button.dataset.secret;
      }
      cardForm.querySelectorAll("[data-demo-credential]").forEach((choice) => {
        choice.setAttribute("aria-pressed", String(choice === button));
      });
      cardForm.querySelector("[data-demo-feedback]").textContent =
        button.dataset.outcome === "approved"
          ? "Datos de aprobación cargados. Confirma para activar tu membresía de prueba."
          : "Datos de rechazo cargados. Al confirmar, la membresía permanecerá sin activar.";
    });
    button.setAttribute("aria-pressed", "false");
  });

  fields.cardNumber?.addEventListener("input", () => {
    fields.cardNumber.value = fields.cardNumber.value
      .replace(/\D/g, "")
      .slice(0, 16)
      .replace(/(.{4})/g, "$1 ")
      .trim();
  });
  fields.expiry?.addEventListener("input", () => {
    const digits = fields.expiry.value.replace(/\D/g, "").slice(0, 4);
    fields.expiry.value = digits.length > 2 ? `${digits.slice(0, 2)}/${digits.slice(2)}` : digits;
  });
  cardForm.addEventListener("submit", () => {
    const submit = cardForm.querySelector("[type=submit]");
    submit.disabled = true;
    submit.textContent = "Procesando pago de prueba…";
    cardForm.setAttribute("aria-busy", "true");
  });
}

// Restore the submit button when returning with the browser's back button.
window.addEventListener("pageshow", () => {
  if (cardForm?.getAttribute("aria-busy") === "true") window.location.reload();
});
