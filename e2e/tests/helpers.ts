import { Page, expect } from '@playwright/test';

export const DEMO_PASSWORD = process.env.E2E_DEMO_PASSWORD ?? 'DemoErp2026!';

/** Signs in through the Keycloak login page (SSO) and waits for the ERP shell. */
export async function login(page: Page, username: string, password = DEMO_PASSWORD): Promise<void> {
  await page.goto('/');
  await page.waitForURL(/\/realms\/dd-erp\/protocol\/openid-connect\/auth/);
  for (let attempt = 1; ; attempt++) {
    await page.locator('#username').fill(username);
    await page.locator('#password').fill(password);
    await expect(page.locator('#password')).toHaveValue(password);
    await page.locator('#kc-login').click();
    try {
      await expect(page.getByTestId('user-name')).toBeVisible();
      return;
    } catch (e) {
      // Keycloak occasionally receives the form before the password field is settled: sign in again once.
      if (attempt >= 2 || !(await page.locator('#kc-login').isVisible())) {
        throw e;
      }
    }
  }
}
