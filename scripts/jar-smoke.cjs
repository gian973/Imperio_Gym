const { chromium } = require("../.tools/qa/node_modules/playwright");
const fs = require("fs");
const assert = require("node:assert/strict");
(async () => {
  const browser = await chromium.launch({ headless: true });
  const context = await browser.newContext({ locale: "es-PE" });
  const page = await context.newPage();
  const base = "http://127.0.0.1:8081";
  const health = await page.request.get(base + "/actuator/health");
  assert.equal(health.status(), 200);
  assert.equal((await health.json()).status, "UP");
  const missing = await page.goto(base + "/seleccionar/no-existe");
  assert.equal(missing.status(), 404);
  assert.match(await page.locator("body").innerText(), /No se pudo completar/i);
  const email = `jar.${Date.now()}@example.test`;
  await page.goto(base + "/registro");
  await page.getByLabel("Nombre completo").fill("Prueba JAR");
  await page.getByLabel("Correo electrónico").fill(email);
  await page.getByLabel("Contraseña", { exact: true }).fill("ClaveJarFinal2026");
  await page.getByLabel("Confirmar contraseña", { exact: true }).fill("ClaveJarFinal2026");
  await page.getByLabel("Acepto las condiciones").check();
  await page.getByRole("button", { name: "Crear cuenta", exact: true }).click();
  await page.waitForURL("**/login");
  await page.getByLabel("Correo electrónico").fill(email);
  await page.getByLabel("Contraseña", { exact: true }).fill("ClaveJarFinal2026");
  await page.getByRole("button", { name: "Ingresar", exact: true }).click();
  await page.waitForURL("**/cuenta");
  await page.goto(base + "/solicitudes");
  const csrf = await page.locator('form[action="/solicitudes"] input[name="_csrf"]').inputValue();
  const start = await page.locator('[name="start"]').getAttribute("min");
  const oversized = await context.request.post(base + "/solicitudes", {
    headers: { "X-CSRF-TOKEN": csrf },
    multipart: {
      _csrf: csrf,
      kind: "Salud",
      start,
      end: start,
      reason: "Archivo de prueba demasiado grande",
      document: {
        name: "sustento.pdf",
        mimeType: "application/pdf",
        buffer: Buffer.alloc(6 * 1024 * 1024, 65),
      },
    },
  });
  fs.writeFileSync(".tools/oversized-response.html", await oversized.text());
  assert.equal(oversized.status(), 413);
  assert.match(await oversized.text(), /supera 5 MB/);
  await page.goto(base + "/");
  assert.equal(
    await page
      .locator("img")
      .first()
      .evaluate((el) => el.naturalWidth > 0),
    true,
  );
  fs.writeFileSync(
    "docs/jar-smoke-results.json",
    JSON.stringify(
      {
        health: 200,
        missingPlan: 404,
        oversizedUpload: 413,
        registration: true,
        login: true,
        localAssets: true,
      },
      null,
      2,
    ),
  );
  console.log("JAR final: salud, 404, registro, login, recursos y rechazo 413 correctos.");
  await browser.close();
})().catch((e) => {
  console.error(e);
  process.exit(1);
});
