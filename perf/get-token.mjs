// Signs in through the Keycloak login page with Playwright and prints the environment of a k6 run:
//   eval "$(node perf/get-token.mjs)" && k6 run perf/erp-load.js
// Variables: ERP_WEB_URL (default http://localhost:8081), PERF_USER (default auditeur, read-only),
// PERF_PASSWORD (default: the demo password). Run from the repository root after `cd e2e && npm ci`.
import { createRequire } from 'node:module';

const require = createRequire(new URL('../e2e/package.json', import.meta.url));
const { chromium } = require('playwright');

const web = process.env.ERP_WEB_URL ?? 'http://localhost:8081';
const user = process.env.PERF_USER ?? 'auditeur';
const password = process.env.PERF_PASSWORD ?? process.env.E2E_DEMO_PASSWORD ?? 'DemoErp2026!';

const browser = await chromium.launch();
try {
  const page = await browser.newPage();
  await page.goto(web);
  await page.waitForURL(/\/protocol\/openid-connect\/auth/);
  await page.fill('#username', user);
  await page.fill('#password', password);
  await page.click('#kc-login');
  await page.getByTestId('user-name').waitFor();
  const out = await page.evaluate(() => ({
    token: sessionStorage.getItem('access_token'),
    refresh: sessionStorage.getItem('refresh_token'),
  }));
  const config = await (await fetch(`${web}/config.json`)).json();
  // first company of the user (PERF_COMPANY_CODE to choose another one)
  const companies = await (await fetch(`${config.apiUrl}/api/v1/platform/companies`,
    { headers: { Authorization: `Bearer ${out.token}` } })).json();
  const company = companies.find((c) => !process.env.PERF_COMPANY_CODE || c.code === process.env.PERF_COMPANY_CODE)
    ?? companies[0];
  out.company = company.id;
  console.log(`export ERP_API_URL='${config.apiUrl}'`);
  console.log(`export OIDC_TOKEN_URL='${config.oidcIssuer}/protocol/openid-connect/token'`);
  console.log(`export ERP_TOKEN='${out.token}'`);
  console.log(`export ERP_REFRESH_TOKEN='${out.refresh}'`);
  console.log(`export ERP_COMPANY_ID='${out.company}'`);
} finally {
  await browser.close();
}
