const { chromium } = require("../.tools/qa/node_modules/playwright");
const fs = require("fs");
const assert = require("node:assert/strict");
(async () => {
  const browser = await chromium.launch({ headless: true });
  const context = await browser.newContext({
    viewport: { width: 1440, height: 1000 },
    locale: "es-PE",
    timezoneId: "America/Lima",
  });
  const page = await context.newPage();
  const account = JSON.parse(fs.readFileSync(".tools/qa-account.json", "utf8"));
  const errors = [];
  page.on("pageerror", (e) => errors.push(String(e)));
  const results = [];
  async function capture(name) {
    await page.evaluate(() => document.fonts.ready);
    await page.screenshot({ path: `docs/screenshots/${name}.png`, fullPage: true });
    const size = await page.evaluate(() => ({
      viewport: innerWidth,
      width: document.documentElement.scrollWidth,
    }));
    assert.ok(size.width <= size.viewport + 1, `${name}: ${JSON.stringify(size)}`);
    results.push({ name, ...size });
  }
  await page.goto("http://127.0.0.1:8080/login");
  await page.getByLabel("Correo electrónico").fill(account.email);
  await page.getByLabel("Contraseña", { exact: true }).fill(account.password);
  await page.getByRole("button", { name: "Ingresar", exact: true }).click();
  await page.waitForURL("**/cuenta");
  await capture("active-account-desktop");
  const expiry = await page.locator(".expiry-block strong").innerText();
  await page.setViewportSize({ width: 390, height: 844 });
  await capture("active-account-mobile");
  await page.goto("http://127.0.0.1:8080/renovar");
  await capture("renewal-mobile");
  await page.setViewportSize({ width: 1440, height: 1000 });
  await capture("renewal-desktop");
  await page.locator(".plan-card").last().getByRole("button", { name: "Seleccionar plan" }).click();
  await page.getByRole("button", { name: "Registrar intención pendiente" }).click();
  await page.waitForURL("**/cuenta");
  assert.equal(await page.locator(".expiry-block strong").innerText(), expiry);
  await page.goto("http://127.0.0.1:8080/solicitudes");
  const start = await page.locator("[name=start]").getAttribute("min");
  await page.getByLabel("Fecha de inicio").fill(start);
  await page.getByLabel("Fecha final").fill(start);
  await page.getByLabel("Motivo", { exact: true }).fill("Viaje familiar de verificación visual.");
  await page.getByRole("button", { name: "Enviar solicitud para revisión" }).click();
  await page.waitForURL("**/solicitudes");
  assert.equal(await page.locator(".request-item").count(), 1);
  await capture("request-submitted-desktop");
  await page.setViewportSize({ width: 390, height: 844 });
  await capture("request-submitted-mobile");
  await page.getByLabel("Fecha de inicio").fill(start);
  await page.getByLabel("Fecha final").fill(start);
  await page.getByLabel("Motivo", { exact: true }).fill("Segundo intento del mismo periodo.");
  await page.getByRole("button", { name: "Enviar solicitud para revisión" }).click();
  await page.waitForLoadState("networkidle");
  assert.equal(await page.locator(".request-item").count(), 1);
  assert.match(await page.locator(".error-summary").innerText(), /Ya existe una solicitud/);
  await capture("freeze-error-mobile");
  await page.goto("http://127.0.0.1:8080/cuenta");
  assert.equal(await page.locator(".expiry-block strong").innerText(), expiry);
  assert.deepEqual(errors, []);
  fs.writeFileSync(
    "docs/active-visual-results.json",
    JSON.stringify(
      {
        results,
        errors,
        checks: [
          "Cuenta con membresía activa",
          "Renovación pendiente sin prórroga",
          "Congelamiento enviado y persistido",
          "Solapamiento rechazado sin duplicado",
          "Sin desbordamiento horizontal",
        ],
      },
      null,
      2,
    ),
  );
  console.log(JSON.stringify({ screenshots: results.length, errors, passed: true }));
  await browser.close();
})().catch((error) => {
  console.error(error);
  process.exit(1);
});
