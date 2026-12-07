import { expect, test } from '@playwright/test';
import { login, shot, totp } from './helpers';

test.describe('Phase 0 — SSO login and multilingual shell', () => {
  test('[~EXT-0416] anonymous visitor is redirected to Keycloak and signs in', async ({ page }) => {
    await login(page, 'comptable');
    await expect(page.getByTestId('user-name')).toHaveText('Amina Comptable');
    // The ERP API accepted the SSO token and returned the Annexe G role.
    await expect(page.getByTestId('me-username')).toContainText('comptable');
    await expect(page.getByTestId('me-role')).toHaveText('Comptable');
    await expect(page.locator('html')).toHaveAttribute('dir', 'ltr');
    await expect(page.locator('html')).toHaveAttribute('lang', 'fr');
    await shot(page, 'accueil');
  });

  test('[~DSI-163] Arabic switches the whole interface to right-to-left', async ({ page }) => {
    await login(page, 'auditeur');
    await page.getByTestId('language-menu').click();
    await page.getByTestId('lang-ar').click();
    await expect(page.locator('html')).toHaveAttribute('dir', 'rtl');
    await expect(page.locator('html')).toHaveAttribute('lang', 'ar');
    await expect(page.getByTestId('nav-finance')).toContainText('المحاسبة');
    await expect(page.getByTestId('me-role')).toHaveText('مدقق (قراءة فقط)');
    await shot(page, 'arabe');
    // Navigation drawer is on the right-hand side in RTL.
    const nav = await page.locator('mat-sidenav').boundingBox();
    const viewport = page.viewportSize();
    expect(nav && viewport && nav.x > viewport.width / 2).toBeTruthy();
    // ...and the page content is not hidden underneath it.
    const content = await page.locator('mat-sidenav-content').boundingBox();
    expect(content && nav && content.x + content.width <= nav.x + 1).toBeTruthy();
    await page.getByTestId('language-menu').click();
    await page.getByTestId('lang-en').click();
    await expect(page.locator('html')).toHaveAttribute('dir', 'ltr');
    await expect(page.getByTestId('nav-finance')).toContainText('Accounting');
    await shot(page, 'anglais');
  });

  test('every business domain has a lazily loaded area', async ({ page }) => {
    await login(page, 'admin');
    // HR has its own screens (phase 9): its area opens on the overview
    await page.getByTestId('nav-hr').click();
    await expect(page).toHaveURL(/\/hr\/overview$/);
    await expect(page.getByRole('heading', { level: 1 })).toContainText('Vue d’ensemble');
    // the document register (GED) lists the attachments of the current company
    await page.getByTestId('nav-dms').click();
    await expect(page).toHaveURL(/\/dms$/);
    await expect(page.getByRole('heading', { level: 1 })).toContainText('GED');
    await expect(page.getByTestId('dms-table')).toBeVisible();
  });

  test('wrong password is refused by Keycloak', async ({ page }) => {
    await page.goto('/');
    await page.waitForURL(/openid-connect\/auth/);
    await shot(page, 'keycloak-connexion');
    await page.locator('#username').fill('comptable');
    await page.locator('#password').fill('not-the-password');
    await page.locator('#kc-login').click();
    await expect(page.locator('#input-error, .kc-feedback-text, [id*="error"]').first()).toBeVisible();
    await expect(page).toHaveURL(/realms\/dd-erp/);
    await shot(page, 'mot-de-passe-refuse');
  });

  test('[~EXT-0409] [~EXT-0410] a role flagged MFA is asked for a one-time code after the password', async ({ page }) => {
    await page.goto('/');
    await page.waitForURL(/openid-connect\/auth/);
    await page.locator('#username').fill('chef-comptable');
    await page.locator('#password').fill('DemoErp2026!');
    await page.locator('#kc-login').click();
    await expect(page.locator('#otp')).toBeVisible();
    await shot(page, 'code-otp');
    await page.locator('#otp').fill('000000');
    await page.locator('#kc-login').click();
    // the wrong code is refused: Keycloak marks the field invalid and stays on the one-time code step
    await expect(page.locator('#otp')).toHaveAttribute('aria-invalid', 'true');
    await shot(page, 'code-otp-refuse');
    await page.waitForTimeout(1200);
    await page.locator('#otp').fill(totp());
    await page.locator('#kc-login').click();
    await expect(page.getByTestId('user-name')).toBeVisible();
  });

  test('sign out ends the SSO session', async ({ page }) => {
    await login(page, 'direction');
    await page.getByTestId('user-menu').click();
    await shot(page, 'menu-utilisateur');
    await page.getByTestId('logout').click();
    await page.waitForURL(/realms\/dd-erp\/protocol\/openid-connect\/(logout|auth)/);
  });
});
