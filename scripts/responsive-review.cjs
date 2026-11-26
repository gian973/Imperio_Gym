const { chromium } = require("../.tools/qa/node_modules/playwright");
const fs = require("fs");
const assert = require("node:assert/strict");
(async () => {
  const browser = await chromium.launch({ headless: true });
  const context = await browser.newContext({
    viewport: { width: 390, height: 844 },
    locale: "es-PE",
    timezoneId: "America/Lima",
  });
  const page = await context.newPage();
  const failures = [];
  const results = [];
  page.on("pageerror", (e) => failures.push(String(e)));
  page.on("console", (m) => {
    if (m.type() === "error") failures.push(m.text());
  });
  async function check(name, width, capture = true) {
    await page.setViewportSize({ width, height: 900 });
    await page.evaluate(() => document.fonts.ready);
    const size = await page.evaluate(() => ({
      viewport: innerWidth,
      width: document.documentElement.scrollWidth,
    }));
    assert.ok(size.width <= size.viewport + 1, `${name}/${width}: desbordamiento`);
    if (capture)
      await page.screenshot({ path: `docs/screenshots/${name}-${width}.png`, fullPage: true });
    results.push({ name, ...size });
  }
  for (const [url, name] of [
    ["/", "home-final"],
    ["/login", "login-final"],
    ["/registro", "register-final"],
  ]) {
    await page.goto("http://127.0.0.1:8080" + url);
    for (const width of [320, 390, 768, 1440])
      await check(name, width, [390, 1440].includes(width));
  }
  const account = JSON.parse(fs.readFileSync(".tools/qa-account.json", "utf8"));
  await page.goto("http://127.0.0.1:8080/login");
  await page.getByLabel("Correo electrónico").fill(account.email);
  await page.getByLabel("Contraseña", { exact: true }).fill(account.password);
  await page.getByRole("button", { name: "Ingresar", exact: true }).click();
  await page.waitForURL("**/cuenta");
  for (const [url, name] of [
    ["/cuenta", "active-account-final"],
    ["/renovar", "renewal-final"],
    ["/solicitudes", "requests-final"],
    ["/preferencias", "preferences-final"],
    ["/seleccionar/two", "summary-final"],
  ]) {
    await page.goto("http://127.0.0.1:8080" + url);
    for (const width of [320, 390, 768, 1440])
      await check(name, width, [390, 1440].includes(width));
  }
  await page.locator("#access-open").click();
  for (const mode of ["dark", "light"]) {
    await page.selectOption("[name=contrast]", mode);
    await check("contrast-" + mode, 390);
  }
  await page.getByRole("button", { name: "Restablecer preferencias" }).click();
  await page.keyboard.press("Escape");
  assert.deepEqual(failures, []);
  fs.writeFileSync("docs/responsive-results.json", JSON.stringify({ results, failures }, null, 2));
  console.log(JSON.stringify({ checks: results.length, failures, passed: true }));
  await browser.close();
})().catch((e) => {
  console.error(e);
  process.exit(1);
});
