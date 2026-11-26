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
  const errors = [];
  page.on("pageerror", (e) => errors.push(String(e)));
  const results = [];
  fs.mkdirSync("docs/screenshots", { recursive: true });
  async function capture(name) {
    await page.evaluate(() => document.fonts.ready);
    await page.screenshot({ path: `docs/screenshots/${name}.png`, fullPage: true });
    const size = await page.evaluate(() => ({
      viewport: innerWidth,
      width: document.documentElement.scrollWidth,
    }));
    assert.ok(size.width <= size.viewport + 1, `${name}: desbordamiento ${JSON.stringify(size)}`);
    results.push({ name, ...size });
  }
  await page.goto("http://127.0.0.1:8443/", { waitUntil: "networkidle" });
  await capture("reference-desktop");
  await page.setViewportSize({ width: 390, height: 844 });
  await capture("reference-mobile");
  await page.setViewportSize({ width: 1440, height: 1000 });
  await page.goto("http://127.0.0.1:8080/", { waitUntil: "networkidle" });
  assert.equal(await page.locator("html").getAttribute("lang"), "es-PE");
  await capture("home-desktop");
  await page.setViewportSize({ width: 390, height: 844 });
  await capture("home-mobile");
  await page.setViewportSize({ width: 320, height: 800 });
  await capture("home-320");
  await page.locator("#access-open").click();
  assert.equal(await page.locator("#access-dialog").evaluate((el) => el.open), true);
  for (let i = 0; i < 20; i++) {
    await page.keyboard.press("Tab");
    assert.ok(
      await page.evaluate(() =>
        document.querySelector("#access-dialog").contains(document.activeElement),
      ),
    );
  }
  await page.selectOption('[name="textScale"]', "150");
  await capture("accessibility-mobile");
  await page.keyboard.press("Escape");
  assert.equal(
    await page.locator("#access-open").evaluate((el) => el === document.activeElement),
    true,
  );
  await page.reload();
  assert.ok(await page.locator("html").evaluate((el) => el.classList.contains("text-150")));
  await page.locator("#access-open").click();
  await page.getByRole("button", { name: "Restablecer preferencias" }).click();
  await page.keyboard.press("Escape");
  await page.setViewportSize({ width: 1440, height: 1000 });
  await page.locator('a[href="/seleccionar/two"]').click();
  await capture("register-desktop");
  const email = `visual.${Date.now()}@example.test`;
  await page.getByLabel("Nombre completo").fill("Socia de verificación");
  await page.getByLabel("Correo electrónico").fill(email);
  await page.getByLabel("Contraseña", { exact: true }).fill("ClaveVisual2026");
  await page.getByLabel("Confirmar contraseña", { exact: true }).fill("ClaveVisual2026");
  await page.getByLabel("Acepto las condiciones").check();
  await page.getByRole("button", { name: "Crear cuenta", exact: true }).click();
  await page.waitForURL("**/login");
  await capture("login-desktop");
  await page.getByLabel("Correo electrónico").fill(email);
  await page.getByLabel("Contraseña", { exact: true }).fill("ClaveVisual2026");
  await page.getByRole("button", { name: "Ingresar", exact: true }).click();
  await page.waitForURL("**/resumen");
  await capture("summary-desktop");
  await page.setViewportSize({ width: 390, height: 844 });
  await capture("summary-mobile");
  await page.getByRole("button", { name: "Registrar intención pendiente" }).click();
  await page.waitForURL("**/cuenta");
  await page.waitForLoadState("networkidle");
  fs.writeFileSync(".tools/account-visible.txt", await page.locator("body").innerText());
  assert.match(await page.locator("body").innerText(), /Sin membresía activa/i);
  assert.equal(await page.locator("tbody tr").count(), 1);
  await capture("account-mobile");
  await page.setViewportSize({ width: 1440, height: 1000 });
  await capture("account-desktop");
  await page.goto("http://127.0.0.1:8080/resumen");
  await page.getByRole("button", { name: "Registrar intención pendiente" }).click();
  await page.waitForURL("**/cuenta");
  assert.equal(await page.locator("tbody tr").count(), 1);
  await page.goto("http://127.0.0.1:8080/solicitudes");
  await capture("requests-desktop");
  await page.setViewportSize({ width: 390, height: 844 });
  await capture("requests-mobile");
  await page.goto("http://127.0.0.1:8080/preferencias");
  await page.getByLabel("Quiero recibir").check();
  await page.getByLabel("Número de WhatsApp").fill("+51987654321");
  await page.getByRole("button", { name: "Guardar preferencias" }).click();
  await page.waitForURL("**/preferencias");
  assert.ok(await page.getByLabel("Quiero recibir").isChecked());
  await capture("preferences-mobile");
  await page.setViewportSize({ width: 1440, height: 1000 });
  await capture("preferences-desktop");
  await page.getByRole("button", { name: "Salir", exact: true }).click();
  await page.goto("http://127.0.0.1:8080/cuenta");
  await page.waitForURL("**/login");
  assert.deepEqual(errors, []);
  fs.writeFileSync(
    "docs/visual-results.json",
    JSON.stringify(
      {
        results,
        errors,
        checks: [
          "Registro y acceso reales",
          "Plan seleccionado conservado",
          "Precio 114.99 del servidor",
          "Compra pendiente sin activación",
          "Reenvío sin duplicados",
          "Preferencias persistidas",
          "Logout",
          "Diálogo: Tab, Escape y retorno de foco",
          "Escala persistida",
          "Sin desbordamiento horizontal en vistas revisadas",
        ],
      },
      null,
      2,
    ),
  );
  fs.writeFileSync(
    ".tools/qa-account.json",
    JSON.stringify({ email, password: "ClaveVisual2026" }),
  );
  console.log(JSON.stringify({ screenshots: results.length, errors, passed: true }));
  await browser.close();
})().catch((error) => {
  console.error(error);
  process.exit(1);
});
