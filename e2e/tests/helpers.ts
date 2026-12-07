import { Page, expect } from '@playwright/test';
import { createHmac } from 'node:crypto';

export const DEMO_PASSWORD = process.env.E2E_DEMO_PASSWORD ?? 'DemoErp2026!';
/** Demo-only TOTP secret of the demo users holding an MFA role (scripts/generate_keycloak_realm.py). */
export const DEMO_OTP_SECRET = process.env.E2E_DEMO_OTP_SECRET ?? 'DemoErpOtpSecret2026';

/** RFC 6238 one-time code (HMAC-SHA1, 6 digits, 30 s), as an authenticator app computes it. */
export function totp(secret = DEMO_OTP_SECRET, at = Date.now()): string {
  const counter = Buffer.alloc(8);
  counter.writeBigUInt64BE(BigInt(Math.floor(at / 1000 / 30)));
  const hash = createHmac('sha1', Buffer.from(secret, 'utf8')).update(counter).digest();
  const offset = hash[hash.length - 1] & 0x0f;
  const code = (hash.readUInt32BE(offset) & 0x7fffffff) % 1_000_000;
  return code.toString().padStart(6, '0');
}

/** Signs in through the Keycloak login page (SSO) and waits for the ERP shell. */
export async function login(page: Page, username: string, password = DEMO_PASSWORD): Promise<void> {
  await page.goto('/');
  await page.waitForURL(/\/realms\/dd-erp\/protocol\/openid-connect\/auth/);
  for (let attempt = 1; ; attempt++) {
    await page.locator('#username').fill(username);
    await page.locator('#password').fill(password);
    await expect(page.locator('#password')).toHaveValue(password);
    await page.locator('#kc-login').click();
    // roles flagged MFA: Keycloak asks for the one-time code after the password
    const otp = page.locator('#otp');
    const shell = page.getByTestId('user-name');
    const refused = page.locator('#username[aria-invalid="true"]');
    await expect(otp.or(shell).or(refused)).toBeVisible();
    if (await refused.isVisible()) {
      // Keycloak occasionally receives the form before the password field is settled: sign in again once.
      if (attempt >= 2) {
        throw new Error(`Keycloak refused the credentials of ${username}`);
      }
      continue;
    }
    if (await otp.isVisible()) {
      // Keycloak refuses a code already used in the same 30 s window (another sign-in of the same user):
      // wait for the next window and enter the new code
      for (let code = 1; ; code++) {
        await otp.fill(totp());
        // the form post loads a new page: either the ERP or the one-time code step again
        await Promise.all([page.waitForEvent('framenavigated'), page.locator('#kc-login').click()]);
        const rejected = page.locator('#otp[aria-invalid="true"]');
        await expect(rejected.or(shell)).toBeVisible();
        if (!(await rejected.isVisible()) || code >= 3) {
          break;
        }
        await page.waitForTimeout(30_500 - (Date.now() % 30_000));
      }
    }
    try {
      await expect(shell).toBeVisible();
      return;
    } catch (e) {
      // Keycloak occasionally receives the form before the password field is settled: sign in again once.
      if (attempt >= 2 || !(await page.locator('#kc-login').isVisible())) {
        throw e;
      }
    }
  }
}
