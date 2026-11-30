const printBtn = document.querySelector("[data-print-receipt]");
if (printBtn) {
  printBtn.addEventListener("click", () => window.print());
}

const panel = document.querySelector("[data-payment-state]");
if (panel && ["CREADA", "PENDIENTE"].includes(panel.dataset.status)) {
  let attempts = 0;
  const timer = setInterval(async () => {
    if (++attempts > 24) {
      clearInterval(timer);
      panel.querySelector("[data-payment-message]").textContent =
        "Puedes usar “Consultar estado del pago” para volver a comprobarlo.";
      return;
    }
    try {
      const response = await fetch(panel.dataset.stateUrl, {
        headers: { Accept: "application/json" },
      });
      if (!response.ok || response.redirected) {
        clearInterval(timer);
        return;
      }
      const result = await response.json();
      if (result.status !== panel.dataset.status) window.location.reload();
    } catch (_) {
      /* Keep the manual status check available. */
    }
  }, 5000);
}
