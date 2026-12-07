import { expect, test } from '@playwright/test';
import { login, shot } from './helpers';

test.describe('Phase 12 — hardening', () => {
  test('security headers: the web application runs under its CSP without any violation', async ({ page }) => {
    const violations: string[] = [];
    page.on('console', (m) => {
      if (/Content[- ]Security[- ]Policy|Refused to (load|execute|apply|connect)/i.test(m.text())) {
        violations.push(m.text());
      }
    });
    const response = await page.goto('/');
    const headers = response?.headers() ?? {};
    expect(headers['content-security-policy']).toContain("script-src 'self'");
    expect(headers['content-security-policy']).toContain("frame-ancestors 'none'");
    expect(headers['content-security-policy']).toMatch(/connect-src 'self' \S+ \S+/);
    expect(headers['x-content-type-options']).toBe('nosniff');
    expect(headers['strict-transport-security']).toContain('max-age=');
    expect(headers['server'] ?? '').not.toMatch(/\d/);
    await login(page, 'cdg');
    await page.goto('/inventory/stock');
    await expect(page.getByTestId('inventory-tab-revaluations')).toBeVisible();
    expect(violations).toEqual([]);
  });

  test('[~EXT-0170] dated stock valuation reconciled with the stock accounts from the revaluations screen', async ({ page }) => {
    await login(page, 'cdg');
    await page.goto('/inventory/revaluations');
    const run = page.waitForResponse((r) => r.url().includes('/valuations') && r.request().method() === 'POST');
    await page.getByTestId('valuation-run').click();
    expect((await run).status()).toBe(200);
    await expect(page.getByTestId('valuation-selected')).toContainText('/');
    await expect(page.getByTestId('valuations-table').getByTestId('table-row').first()).toBeVisible();
    await shot(page, 'valorisation');
  });
});
