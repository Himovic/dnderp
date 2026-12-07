import { Browser, Page, expect, test } from '@playwright/test';
import { login, shot } from './helpers';

async function as(browser: Browser, username: string): Promise<Page> {
  const context = await browser.newContext({ locale: 'fr-FR', acceptDownloads: true });
  const page = await context.newPage();
  await login(page, username);
  return page;
}

/** SCF initialisation and cost centre ADM (idempotent; also done by the finance scenarios). */
async function ensureFinance(browser: Browser): Promise<void> {
  const ku = await as(browser, 'ku-finance');
  const accounts = ku.waitForResponse((r) => r.url().includes('/finance/accounts'));
  await ku.goto('/finance/setup');
  await accounts;
  if (await ku.getByTestId('fin-initialise').isVisible()) {
    await ku.getByTestId('init-year').fill(String(new Date().getFullYear()));
    await ku.getByTestId('fin-initialise').click();
    await expect(ku.getByTestId('fin-initialise')).toBeHidden();
  }
  await shot(ku);
  await ku.context().close();
  const cdg = await as(browser, 'cdg');
  const values = cdg.waitForResponse((r) => r.url().includes('/finance/analytic/values'));
  await cdg.goto('/finance/setup');
  await values;
  if (!((await cdg.getByTestId('cost-centers').textContent()) ?? '').includes('ADM')) {
    await cdg.getByTestId('cc-code').fill('ADM');
    await cdg.getByTestId('cc-label').fill('Administration');
    await cdg.getByTestId('cc-add').click();
    await expect(cdg.getByTestId('cost-centers')).toContainText('ADM');
  }
  await shot(cdg);
  await cdg.context().close();
}

function isoDate(days: number): string {
  const d = new Date();
  d.setDate(d.getDate() + days);
  return d.toISOString().substring(0, 10);
}

/** Opening stock taken over by the inventory key user (posted, idempotent). */
async function openingStock(browser: Browser, csv: string, name: string): Promise<void> {
  const ku = await as(browser, 'ku-stocks');
  await ku.goto('/admin/imports');
  await ku.getByTestId('import-type').click();
  await ku.getByRole('option', { name: 'inventory.opening-stock' }).click();
  await ku.getByTestId('import-simulation').click();
  await ku.getByTestId('import-file').setInputFiles({ name, mimeType: 'text/csv', buffer: Buffer.from(csv, 'utf-8') });
  await expect(ku.getByTestId('import-result')).toBeVisible();
  await expect(ku.getByTestId('import-rejection')).toHaveCount(0);
  await shot(ku);
  await ku.context().close();
}


test.describe('Phase 6 — production, planning, livestock', () => {
  test.describe.configure({ timeout: 360_000 });

  test('[D04] [SCE-023] [SCE-024] [SCE-026] cutting order launched, consumed by lot, declared with scrap, in quarantine and closed with its yield',
    async ({ browser }) => {
      await ensureFinance(browser);
      const n = Date.now() % 100000;
      const lot = `E2E-CARC-${n}`;
      await openingStock(browser, 'item_code;lot_number;expiry_date;location_code;qty_primary;qty_secondary;unit_cost\n'
        + `CARC-BOV;${lot};${isoDate(2)};CF01-A1-03-1;2;560;500\n`, `of-${n}.csv`);

      // SCE-023: the planner creates the order from the validated cutting BOM; launching is another user's job
      const planner = await as(browser, 'planificateur');
      await planner.goto('/production/orders');
      await planner.getByTestId('of-bom').click();
      await planner.getByRole('option', { name: /DEC-CARC-BOV/ }).click();
      await planner.getByTestId('of-qty').fill('2');
      await planner.getByTestId('of-cc').fill('ADM');
      await planner.getByTestId('of-create').click();
      await expect(planner.getByTestId('of-status')).toHaveText('Créé');
      const orderUrl = planner.url();
      const number = ((await planner.locator('erp-page-header h1').textContent()) ?? '').trim();
      await planner.getByTestId('of-release').click();
      await expect(planner.locator('.mat-mdc-snack-bar-label').last()).toContainText('ne peut pas le lancer');
      await shot(planner);
      await planner.context().close();

      const lead = await as(browser, 'chef-atelier');
      await lead.goto(orderUrl);
      await lead.getByTestId('of-release').click();
      await expect(lead.getByTestId('of-status')).toHaveText('Lancé');
      await shot(lead);
      await lead.context().close();

      // PCI 3: the storekeeper issues the reserved carcasses, weighed
      const mag = await as(browser, 'magasinier');
      await mag.goto(orderUrl);
      await mag.getByTestId('consume-lot').fill(lot);
      await mag.getByTestId('consume-location').fill('CF01-A1-03-1');
      await mag.getByTestId('consume-qty').fill('2');
      await mag.getByTestId('consume-weight').fill('560');
      await mag.getByTestId('consume-run').click();
      await expect(mag.getByTestId('of-status')).toHaveText('En cours');
      await expect(mag.getByTestId('of-input')).toContainText('560');
      await shot(mag);
      await mag.context().close();

      // SCE-024: declarations; the undeclared loss blocks completion until the scrap is declared
      const lead2 = await as(browser, 'chef-atelier');
      await lead2.goto(orderUrl);
      await lead2.getByTestId('declare-item').selectOption({ label: 'FF-BOV' });
      await lead2.getByTestId('declare-qty').fill('78');
      await lead2.getByTestId('declare-weight').fill('390');
      await lead2.getByTestId('declare-run').click();
      await expect(lead2.getByTestId('of-declarations')).toContainText('FF-BOV');
      await lead2.getByTestId('declare-item').selectOption({ label: 'OS-BOV' });
      await lead2.getByTestId('declare-qty').fill('110');
      await lead2.getByTestId('declare-run').click();
      await expect(lead2.getByTestId('of-declarations')).toContainText('OS-BOV');
      await lead2.getByTestId('of-complete').click();
      await expect(lead2.locator('.mat-mdc-snack-bar-label').last()).toContainText('PCI 4');
      await lead2.getByTestId('declare-kind').selectOption('SCRAP');
      await lead2.getByTestId('declare-weight').fill('55');
      await lead2.getByTestId('declare-reason').fill('Gras et parures non valorisables');
      await lead2.getByTestId('declare-run').click();
      await lead2.getByTestId('of-complete').click();
      await expect(lead2.getByTestId('of-status')).toHaveText('Terminé');
      await shot(lead2);
      await lead2.context().close();

      // PCI 5: the cuts are in quarantine until quality releases them
      const qa = await as(browser, 'resp-qualite');
      await qa.goto('/inventory/lots');
      await qa.getByTestId('lot-search').fill(number);
      await expect(qa.getByTestId('lots-table').getByTestId('table-row').first()).toContainText('Quarantaine');
      await shot(qa);
      await qa.context().close();

      // PCI 6 / SCE-026: financial closing by management control, yield against standard
      const cdg = await as(browser, 'cdg');
      await cdg.goto(orderUrl);
      await cdg.getByTestId('of-close').click();
      await expect(cdg.getByTestId('of-status')).toHaveText('Clôturé');
      await expect(cdg.getByTestId('of-yield')).toContainText('89,286 %');
      await cdg.goto('/production/yields');
      await expect(cdg.getByTestId('yields')).toContainText(number);
      await shot(cdg);
      await cdg.context().close();
    });

  test('[~PRO-087] forecast by sales, MRP run and validation by the planner',
    async ({ browser }) => {
      const rep = await as(browser, 'commercial');
      await rep.goto('/planning');
      await rep.getByTestId('fc-item').fill('HACHE-BOV');
      await rep.getByTestId('fc-qty').fill('12');
      await rep.getByTestId('fc-save').click();
      await expect(rep.getByTestId('forecasts')).toContainText('HACHE-BOV');
      await shot(rep);
      await rep.context().close();
      const planner = await as(browser, 'planificateur');
      await planner.goto('/planning');
      await planner.getByTestId('mrp-run').click();
      await expect(planner.getByTestId('mrp-status')).toHaveText('Proposé');
      await planner.getByTestId('mrp-reason').fill('Heures supplémentaires validées par la direction');
      await planner.getByTestId('mrp-validate').click();
      await expect(planner.getByTestId('mrp-status')).toHaveText('Validé');
      await shot(planner);
      await planner.context().close();
    });

  test('[~PRO-093] [~SCE-025] tagged animals bought, inspected fit and slaughtered into a traceable carcass lot',
    async ({ browser }) => {
      const n = Date.now() % 100000;
      const buyer = await as(browser, 'acheteur');
      await buyer.goto('/livestock');
      await buyer.getByTestId('liv-supplier').fill('F-EMB-001');
      await buyer.getByTestId('liv-certificate').fill(`CS-${n}`);
      await buyer.getByTestId('liv-price').fill('600');
      await buyer.getByTestId('liv-tags').fill(`DZ${n}A:470, DZ${n}B:505`);
      await buyer.getByTestId('liv-purchase').click();
      await expect(buyer.getByTestId('liv-animal').filter({ hasText: `DZ${n}A` })).toBeVisible();
      await shot(buyer);
      await buyer.context().close();

      const vet = await as(browser, 'resp-qualite');
      await vet.goto('/livestock');
      for (const tag of [`DZ${n}A`, `DZ${n}B`]) {
        const row = vet.getByTestId('liv-animal').filter({ hasText: tag });
        await row.getByRole('button', { name: 'Apte', exact: true }).click();
        await expect(vet.getByTestId('liv-animal').filter({ hasText: tag })).toContainText('FIT');
      }
      await shot(vet);
      await vet.context().close();

      const lead = await as(browser, 'chef-atelier');
      await lead.goto('/livestock');
      for (const [tag, weight] of [[`DZ${n}A`, '262'], [`DZ${n}B`, '281']]) {
        const row = lead.getByTestId('liv-animal').filter({ hasText: tag });
        await row.locator('input[type=checkbox]').check();
        await row.locator('input[type=number]').fill(weight);
      }
      await lead.getByTestId('liv-carcass-item').fill('CARC-BOV');
      await lead.getByTestId('liv-slaughter').click();
      await expect(lead.getByTestId('liv-slaughters').getByTestId('simple-row').first()).toContainText('55,692 %');
      await shot(lead);
      await lead.context().close();
    });
});
