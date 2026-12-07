import { Browser, Page, expect, test } from '@playwright/test';
import { login, shot } from './helpers';

async function as(browser: Browser, username: string): Promise<Page> {
  const context = await browser.newContext({ locale: 'fr-FR', acceptDownloads: true });
  const page = await context.newPage();
  await login(page, username);
  return page;
}

/** SCF initialisation and cost centre ADM (idempotent; also done by the D07 and D01 scenarios). */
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

async function openLot(page: Page, lot: string): Promise<void> {
  await page.goto('/inventory/lots');
  await page.getByTestId('lot-search').fill(lot);
  await page.getByTestId('lots-table').getByTestId('table-row').filter({ hasText: lot }).first().click();
  await expect(page.getByTestId('lot-status')).toBeVisible();
}

test.describe('Phase 4 — inventory and warehouse', () => {
  test.describe.configure({ timeout: 300_000 });

  test('[D03] [SCE-015] [SCE-016] [SCE-018] [SCE-019] [SCE-020] [~SCE-017] opening stock, blocked lot, expiry, FEFO picking by scan, blind control, shipment and lot trace',
    async ({ browser }) => {
      await ensureFinance(browser);
      const n = Date.now() % 100000;
      const near = `E2E-N-${n}`;
      const far = `E2E-F-${n}`;

      // 1. Go-live: the inventory key user takes over the opening stock (two lots of vacuum-packed sirloin)
      const ku = await as(browser, 'ku-stocks');
      await ku.goto('/admin/imports');
      await ku.getByTestId('import-type').click();
      await ku.getByRole('option', { name: 'inventory.opening-stock' }).click();
      await ku.getByTestId('import-simulation').click();
      const csv = 'item_code;lot_number;expiry_date;location_code;qty_primary;qty_secondary;unit_cost\n'
        + `FF-BOV;${near};${isoDate(2)};CF01-A1-01-1;10;50;1800\n`
        + `FF-BOV;${far};${isoDate(12)};CF01-A1-01-2;10;50.5;1800\n`;
      await ku.getByTestId('import-file').setInputFiles({ name: `stock-${n}.csv`, mimeType: 'text/csv',
        buffer: Buffer.from(csv, 'utf-8') });
      await expect(ku.getByTestId('import-result')).toContainText('2');
      await expect(ku.getByTestId('import-rejection')).toHaveCount(0);

      // SCE-016: the near lot is listed among the lots close to expiry
      await ku.goto('/inventory/expiry');
      await expect(ku.getByTestId('expiry-lot').filter({ hasText: near })).toBeVisible();
      await expect(ku.getByTestId('expiry-lot').filter({ hasText: far })).toHaveCount(0);
      await shot(ku);
      await ku.context().close();

      // 2. SCE-015: quality blocks the near lot; its isolator cannot release it, a release needs two validators
      const kq = await as(browser, 'ku-qualite');
      await openLot(kq, near);
      await kq.getByTestId('lot-reason').fill('Suspicion de rupture de la chaîne du froid en chambre 1');
      await kq.getByTestId('lot-block').click();
      await expect(kq.getByTestId('lot-status')).toHaveText('Bloqué');
      await kq.getByTestId('lot-release').click();
      await expect(kq.locator('.mat-mdc-snack-bar-label').last()).toContainText('isolé le lot');
      await shot(kq);
      await kq.context().close();
      const rq = await as(browser, 'resp-qualite');
      await openLot(rq, near);
      await rq.getByTestId('lot-reason').fill('Analyses microbiologiques conformes');
      await rq.getByTestId('lot-release').click();
      await expect(rq.getByTestId('release-pending')).toHaveText('resp-qualite');
      await rq.getByTestId('lot-release').click();
      await expect(rq.locator('.mat-mdc-snack-bar-label').last()).toContainText('deux valideurs');
      await expect(rq.getByTestId('lot-status')).toHaveText('Bloqué');
      await shot(rq);
      await rq.context().close();

      // 3. SCE-018/019: FEFO pick list; the blocked lot is never allocated; scanning it is refused
      const mag = await as(browser, 'magasinier');
      await mag.goto('/warehouse/picking');
      await mag.getByTestId('pl-customer').fill(`Grossiste Centre ${n}`);
      await mag.getByTestId('pl-item').fill('FF-BOV');
      await mag.getByTestId('pl-qty').fill('2');
      await mag.getByTestId('pl-create').click();
      await expect(mag.getByTestId('pl-status')).toHaveText('À préparer');
      const pickUrl = mag.url();
      const line = mag.getByTestId('pl-line').first();
      const lot = ((await line.getByTestId('pl-lot').textContent()) ?? '').trim();
      expect(lot).not.toBe(near);
      const location = ((await line.locator('td').first().textContent()) ?? '').trim();
      await mag.getByTestId('scan-location-0').fill(location);
      await mag.getByTestId('scan-lot-0').fill(near);
      await mag.getByTestId('scan-qty-0').fill('2');
      await mag.getByTestId('scan-weight-0').fill('10.1');
      await mag.getByTestId('pick-0').click();
      await expect(mag.locator('.mat-mdc-snack-bar-label').last()).toContainText('Mauvais lot');
      await mag.getByTestId('scan-lot-0').fill(lot);
      await mag.getByTestId('pick-0').click();
      await expect(mag.getByTestId('pl-status')).toHaveText('Préparée');
      await shot(mag);
      await mag.context().close();

      // 4. SCE-020: blind final control by the team lead; a difference blocks, the right count passes; shipment
      const lead = await as(browser, 'chef-entrepot');
      await lead.goto(pickUrl);
      await expect(lead.getByTestId('pl-picked-0')).toHaveText('•••');
      await lead.getByTestId('scan-lot-0').fill(lot);
      await lead.getByTestId('scan-qty-0').fill('1');
      await lead.getByTestId('scan-weight-0').fill('5');
      await lead.getByTestId('pl-control').click();
      await expect(lead.locator('.mat-mdc-snack-bar-label').last()).toContainText('Contrôle final');
      await lead.getByTestId('scan-qty-0').fill('2');
      await lead.getByTestId('scan-weight-0').fill('10.1');
      await lead.getByTestId('pl-control').click();
      await expect(lead.getByTestId('pl-status')).toHaveText('Contrôlée');
      await lead.getByTestId('pl-cc').fill('ADM');
      await lead.getByTestId('pl-ship').click();
      await expect(lead.getByTestId('pl-status')).toHaveText('Expédiée');
      await expect(lead.getByTestId('pl-value')).toContainText('DA');

      // label GS1-128 of the remaining stock of the far lot (SCE-017: labelling)
      await lead.goto('/warehouse/labels');
      await lead.getByTestId('label-lot').fill(far);
      await lead.getByTestId('label-qty').fill('10');
      await lead.getByTestId('label-weight').fill('50.5');
      await lead.getByTestId('label-create').click();
      await expect(lead.getByTestId('label-preview')).toContainText('(3103)050500');
      const zpl = lead.waitForEvent('download');
      await lead.getByTestId('label-zpl').click();
      expect((await zpl).suggestedFilename()).toMatch(/^SSCC-\d{18}\.zpl$/);
      await shot(lead);
      await lead.context().close();

      // 5. D03: from the shipped lot back to its origin, movements and downstream documents
      const qa = await as(browser, 'resp-qualite');
      await openLot(qa, lot);
      await expect(qa.getByTestId('lot-origin')).toContainText('OPENING');
      await expect(qa.getByTestId('lot-movements')).toContainText('RECEIPT');
      await expect(qa.getByTestId('lot-movements')).toContainText('ISSUE');
      await expect(qa.getByTestId('lot-downstream')).toContainText('PickList');
      await shot(qa);
      await qa.context().close();
    });

  test('[SCE-014] [~SCE-022] [~STK-059] blind cycle count validated by the controller with the difference posted',
    async ({ browser }) => {
      await ensureFinance(browser);
      const n = Date.now() % 100000;
      const lot = `E2E-C-${n}`;
      const ku = await as(browser, 'ku-stocks');
      await ku.goto('/admin/imports');
      await ku.getByTestId('import-type').click();
      await ku.getByRole('option', { name: 'inventory.opening-stock' }).click();
      await ku.getByTestId('import-simulation').click();
      await ku.getByTestId('import-file').setInputFiles({ name: `count-${n}.csv`, mimeType: 'text/csv',
        buffer: Buffer.from('item_code;lot_number;expiry_date;location_code;qty_primary;unit_cost\n'
          + `PP-1KG;${lot};${isoDate(400)};SEC-R6-20;100;150\n`, 'utf-8') });
      await expect(ku.getByTestId('import-result')).toContainText('1');
      await shot(ku);
      await ku.context().close();

      const mag = await as(browser, 'magasinier');
      await mag.goto('/inventory/counts');
      await mag.getByTestId('count-warehouse').click();
      await mag.getByRole('option', { name: /CORSO-SEC/ }).click();
      await mag.getByTestId('count-zone').fill('SEC');
      await mag.getByTestId('count-open').click();
      await expect(mag.getByTestId('count-status')).toHaveText('En cours');
      await expect(mag.getByTestId('count-blind-hint')).toBeVisible();
      const countUrl = mag.url();
      // only the counted line is adjusted (a cycle count may leave other lines uncounted)
      const rows = mag.getByTestId('count-line');
      const total = await rows.count();
      for (let i = 0; i < total; i++) {
        if (((await rows.nth(i).textContent()) ?? '').includes(lot)) {
          await mag.getByTestId(`count-qty-${i}`).fill('98');
        }
      }
      await mag.getByTestId('count-save').click();
      await mag.getByTestId('count-validate').click();
      await expect(mag.locator('.mat-mdc-snack-bar-label').last()).toBeVisible();
      await shot(mag);
      await mag.context().close();

      // the controller sees the book quantities and the difference, and validates (SoD: not a counter)
      const cdg = await as(browser, 'cdg');
      await cdg.goto(countUrl);
      const ours = cdg.getByTestId('count-line').filter({ hasText: lot });
      await expect(ours).toContainText('-2');
      await cdg.getByTestId('count-cc').fill('ADM');
      await cdg.getByTestId('count-validate').click();
      await expect(cdg.getByTestId('count-status')).toHaveText('Validé');
      await expect(cdg.getByTestId('count-result')).toContainText('-300,00');
      await shot(cdg);
      await cdg.context().close();
    });
});
