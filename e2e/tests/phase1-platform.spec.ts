import { Browser, Page, expect, test } from '@playwright/test';
import { login, shot } from './helpers';

async function as(browser: Browser, username: string): Promise<Page> {
  const context = await browser.newContext({ locale: 'fr-FR' });
  const page = await context.newPage();
  await login(page, username);
  return page;
}

test.describe('Phase 1 — platform and master data', () => {
  test('[~D09] [~EXT-0404] a blocking SoD conflict is shown and assignment is disabled', async ({ browser }) => {
    // The buyer logs in once so that the account exists (just-in-time provisioning).
    const buyer = await as(browser, 'acheteur');
    await shot(buyer);
    await buyer.context().close();

    const sec = await as(browser, 'secadmin');
    await sec.goto('/admin/users/acheteur');
    await expect(sec.getByTestId('assignment').first()).toContainText('BUYER');
    await sec.getByTestId('assign-role').click();
    await sec.getByRole('option', { name: /STOREKEEPER/ }).click();
    await expect(sec.getByTestId('sod-conflict').filter({ hasText: 'SOD_P2P_2' })).toContainText('BLOCK');
    await expect(sec.getByTestId('assign-submit')).toBeDisabled();
  });

  test('[~EXT-0136] [~EXT-0137] [~EXT-0139] item created by a buyer is validated by its data owner', async ({ browser }) => {
    const code = `E2E-${Date.now()}`;
    const buyer = await as(browser, 'acheteur');
    await expect(buyer.getByTestId('company-select')).toContainText('INALCA-DZ');
    await buyer.goto('/masterdata/items/new');
    await buyer.getByTestId('item-code').fill(code);
    // Duplicate detection runs when the name field loses focus: the name of an existing item is flagged first
    // (whatever the items created by earlier runs on a reused database).
    await buyer.getByTestId('item-name').fill('Faux-filet de bœuf sous vide');
    await buyer.getByTestId('item-nominal').fill('5');
    await expect(buyer.getByTestId('item-similar').first()).toContainText('FF-BOV');
    await buyer.getByTestId('item-name').fill('Faux-filet E2E sous vide');
    await buyer.getByTestId('item-tolerance').fill('10');
    await buyer.getByTestId('item-shelf-life').fill('21');
    await buyer.getByTestId('item-save').click();
    await expect(buyer.getByTestId('item-status')).toHaveText('Brouillon');
    await buyer.getByTestId('item-submit').click();
    await expect(buyer.getByTestId('item-status')).toHaveText('En attente de validation');
    const itemUrl = buyer.url();
    await shot(buyer);
    await buyer.context().close();

    const owner = await as(browser, 'ku-stocks');
    await owner.goto(itemUrl);
    await owner.getByTestId('item-validate').click();
    await expect(owner.getByTestId('item-status')).toHaveText('Actif');
    // Dual unit: 10 parcels of 5 kg nominal ± 10 %
    await owner.getByTestId('dual-primary').fill('10');
    await owner.getByTestId('dual-secondary').fill('56');
    await owner.getByTestId('dual-check').click();
    await expect(owner.locator('.mat-mdc-snack-bar-label').last()).toContainText('hors tolérance');
    await owner.getByTestId('dual-secondary').fill('52');
    await owner.getByTestId('dual-check').click();
    await expect(owner.getByTestId('dual-result')).toContainText('52');
  });

  test('[~SCE-040] [~EXT-0414] the audit log is searchable and its hash chain verifies', async ({ browser }) => {
    const sec = await as(browser, 'secadmin');
    await sec.goto('/admin/audit');
    await sec.getByTestId('audit-entity').fill('Item');
    await sec.getByTestId('audit-search').click();
    await expect(sec.getByTestId('table-row').first()).toBeVisible();
    await sec.getByTestId('audit-verify').click();
    await expect(sec.getByTestId('audit-verification')).toContainText('✓');
  });

  test('seeded master data is browsable per company', async ({ browser }) => {
    const page = await as(browser, 'auditeur');
    await page.goto('/masterdata/items');
    await page.getByTestId('items-search').fill('FF-BOV');
    await expect(page.getByTestId('table-row').first()).toContainText('Faux-filet');
    await page.goto('/masterdata/partners');
    await expect(page.getByTestId('table-row').first()).toBeVisible();
  });
});
