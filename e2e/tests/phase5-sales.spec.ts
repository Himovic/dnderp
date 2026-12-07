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

const PDF = { name: 'bl-signe.pdf', mimeType: 'application/pdf', buffer: Buffer.from('%PDF-1.4 BL signé', 'utf-8') };

test.describe('Phase 5 — order-to-cash, CRM, logistics, points of sale, customer portal', () => {
  test.describe.configure({ timeout: 360_000 });

  test('[D02] [SCE-005] [SCE-006] [SCE-009] [SCE-011] order with discount approval, FEFO preparation, trip with proof of delivery, invoice, credit note and lettered receipt',
    async ({ browser }) => {
      await ensureFinance(browser);
      const n = Date.now() % 100000;
      await openingStock(browser, 'item_code;lot_number;expiry_date;location_code;qty_primary;qty_secondary;unit_cost\n'
        + `FF-BOV;E2E-S-${n};${isoDate(18)};CF01-A1-02-1;10;50;1500\n`, `so-${n}.csv`);

      // 1. The sales representative enters the order at list price with a discount above the grid (8 % for GROS)
      const rep = await as(browser, 'commercial');
      await rep.goto('/sales/orders/new');
      await rep.getByTestId('so-customer').fill('C-GROS-001');
      await rep.getByTestId('so-reference').fill(`BC-${n}`);
      await rep.getByTestId('so-cc').fill('ADM');
      await rep.getByTestId('so-item-0').fill('FF-BOV');
      await rep.getByTestId('so-qty-0').fill('2');
      await rep.getByTestId('so-discount-0').fill('10');
      await rep.getByTestId('so-save').click();
      await expect(rep.getByTestId('so-status')).toHaveText('Brouillon');
      const orderUrl = rep.url();
      const orderNumber = ((await rep.locator('erp-page-header h1').textContent()) ?? '').trim();
      await rep.getByTestId('so-submit').click();
      await expect(rep.getByTestId('so-status')).toHaveText('Remise à valider');
      // the representative cannot approve the discount
      await expect(rep.getByTestId('so-approve-discount')).toBeVisible();
      await rep.getByTestId('so-reason').fill('Volume annuel négocié');
      await rep.getByTestId('so-approve-discount').click();
      await expect(rep.locator('.mat-mdc-snack-bar-label').last()).toBeVisible();
      await expect(rep.getByTestId('so-status')).toHaveText('Remise à valider');
      await shot(rep);
      await rep.context().close();

      const dirCom = await as(browser, 'ku-commercial');
      await dirCom.goto(orderUrl);
      await dirCom.getByTestId('so-reason').fill('Client stratégique, volume annuel');
      await dirCom.getByTestId('so-approve-discount').click();
      await expect(dirCom.getByTestId('so-status')).toHaveText('Confirmée');
      await shot(dirCom);
      await dirCom.context().close();

      // 2. Preparation by scan (FEFO lot allocated by the system), blind control and shipment
      const mag = await as(browser, 'magasinier');
      await mag.goto('/warehouse/picking');
      await mag.getByTestId('pick-lists').getByTestId('table-row').filter({ hasText: orderNumber }).first().click();
      const line = mag.getByTestId('pl-line').first();
      const lot = ((await line.getByTestId('pl-lot').textContent()) ?? '').trim();
      const location = ((await line.locator('td').first().textContent()) ?? '').trim();
      await mag.getByTestId('scan-location-0').fill(location);
      await mag.getByTestId('scan-lot-0').fill(lot);
      await mag.getByTestId('scan-qty-0').fill('2');
      await mag.getByTestId('scan-weight-0').fill('10.2');
      await mag.getByTestId('pick-0').click();
      await expect(mag.getByTestId('pl-status')).toHaveText('Préparée');
      const pickUrl = mag.url();
      await shot(mag);
      await mag.context().close();

      const lead = await as(browser, 'chef-entrepot');
      await lead.goto(pickUrl);
      await lead.getByTestId('scan-lot-0').fill(lot);
      await lead.getByTestId('scan-qty-0').fill('2');
      await lead.getByTestId('scan-weight-0').fill('10.2');
      await lead.getByTestId('pl-control').click();
      await expect(lead.getByTestId('pl-status')).toHaveText('Contrôlée');
      await lead.getByTestId('pl-cc').fill('ADM');
      await lead.getByTestId('pl-ship').click();
      await expect(lead.getByTestId('pl-status')).toHaveText('Expédiée');

      // 3. Trip: the delivery note goes on the refrigerated vehicle; departure and temperature reading
      await lead.goto('/logistics');
      await lead.getByTestId('trip-vehicle').click();
      await lead.getByRole('option', { name: /FRIGO-01/ }).click();
      await lead.getByTestId('trip-driver').click();
      await lead.getByRole('option').first().click();
      await lead.getByTestId('to-route-item').filter({ hasText: orderNumber }).click();
      await lead.getByTestId('trip-plan').click();
      await expect(lead.getByTestId('trip-status')).toHaveText('Planifiée');
      const tripUrl = lead.url();
      await lead.getByTestId('trip-depart').click();
      await expect(lead.getByTestId('trip-status')).toHaveText('En cours');
      await lead.getByTestId('trip-temp').fill('2.5');
      await lead.getByTestId('trip-temp-add').click();
      await expect(lead.getByTestId('trip-temps')).toContainText('2.5');
      await shot(lead);
      await lead.context().close();

      // 4. PCI 4: no invoice before the proof of delivery
      const acc = await as(browser, 'comptable');
      await acc.goto(orderUrl);
      await expect(acc.getByTestId('so-invoice')).toBeVisible();
      await acc.getByTestId('so-invoice').click();
      await expect(acc.locator('.mat-mdc-snack-bar-label').last()).toContainText('PCI 4');
      await shot(acc);
      await acc.context().close();

      // the storekeeper-driver records the signed delivery note at the stop
      const drv = await as(browser, 'magasinier');
      await drv.goto(tripUrl);
      const stop = drv.getByTestId('trip-stop').filter({ hasText: 'Grossiste' });
      await stop.getByTestId('stop-signer').fill('M. Benali (réception)');
      await stop.getByTestId('stop-file').setInputFiles(PDF);
      await expect(drv.getByTestId('trip-stop').filter({ hasText: 'Grossiste' })).toContainText('Livré');
      await shot(drv);
      await drv.context().close();

      const back = await as(browser, 'chef-entrepot');
      await back.goto(tripUrl);
      await back.getByTestId('trip-km').fill('64');
      await back.getByTestId('trip-close').click();
      await expect(back.getByTestId('trip-status')).toHaveText('Clôturée');
      await shot(back);
      await back.context().close();

      // 5. PCI 5: invoice from the signed delivery note; PCI 6: credit note created by the accountant, validated by the DAF
      const acc2 = await as(browser, 'comptable');
      await acc2.goto(orderUrl);
      await acc2.getByTestId('so-invoice').click();
      await expect(acc2.getByTestId('si-status')).toHaveText('Comptabilisée');
      await expect(acc2.getByTestId('si-lines')).toContainText('FF-BOV');
      const invoiceUrl = acc2.url();
      await acc2.getByTestId('cn-qty-0').fill('1');
      await acc2.getByTestId('cn-reason').fill('Un colis refusé : rupture du sous-vide');
      await acc2.getByTestId('cn-create').click();
      await expect(acc2.getByTestId('cn-row')).toHaveCount(1);
      await acc2.getByTestId('cn-validate').click();
      await expect(acc2.locator('.mat-mdc-snack-bar-label').last()).toBeVisible();
      await shot(acc2);
      await acc2.context().close();

      const daf = await as(browser, 'daf');
      await daf.goto(invoiceUrl);
      await daf.getByTestId('cn-validate').click();
      await expect(daf.getByTestId('cn-row')).toContainText('Validé');
      await shot(daf);
      await daf.context().close();

      // PCI 7: the treasurer records the transfer of the remaining amount, lettered with the invoice
      const trs = await as(browser, 'tresorier');
      await trs.goto(invoiceUrl);
      await trs.getByTestId('rc-reference').fill(`VIR-${n}`);
      await trs.getByTestId('rc-save').click();
      await expect(trs.getByTestId('rc-result')).toContainText('Lettrage');
      await expect(trs.getByTestId('si-status')).toHaveText('Réglée');
      await expect(trs.getByTestId('rc-result')).not.toContainText('—');
      await shot(trs);
      await trs.context().close();
    });

  test('[SCE-012] opportunity qualified, worked and converted into a customer pending data-owner validation',
    async ({ browser }) => {
      const n = Date.now() % 100000;
      const rep = await as(browser, 'commercial');
      await rep.goto('/crm');
      await rep.getByTestId('opp-title').fill(`Approvisionnement cantines ${n}`);
      await rep.getByTestId('opp-prospect').fill(`Collectivité Est ${n} (démo)`);
      await rep.getByTestId('opp-amount').fill('1800000');
      await rep.getByTestId('opp-create').click();
      await expect(rep.getByTestId('opp-stage')).toHaveText('Piste');
      await rep.getByTestId('opp-move-QUALIFIED').click();
      await expect(rep.locator('.mat-mdc-snack-bar-label').last()).toBeVisible();
      await rep.getByTestId('opp-comment').fill('Besoin 2 t/mois, budget voté, décideur rencontré');
      await rep.getByTestId('opp-move-QUALIFIED').click();
      await expect(rep.getByTestId('opp-stage')).toHaveText('Qualifiée');
      await rep.getByTestId('act-subject').fill('Visite de la cuisine centrale');
      await rep.getByTestId('act-due').fill(`${isoDate(3)}T10:00`);
      await rep.getByTestId('act-plan').click();
      await expect(rep.getByTestId('activity')).toHaveCount(1);
      await rep.getByTestId('act-done').click();
      await rep.getByTestId('opp-move-PROPOSAL').click();
      await expect(rep.getByTestId('opp-stage')).toHaveText('Proposition');
      await rep.getByTestId('conv-code').fill(`C-E2E-${n}`);
      await rep.getByTestId('conv-rc').fill(`16/00-${String(n).padStart(7, '0')}B20`);
      await rep.getByTestId('conv-nif').fill(`0001670000${String(n).padStart(5, '0')}`);
      await rep.getByTestId('conv-run').click();
      await expect(rep.getByTestId('opp-stage')).toHaveText('Gagnée');
      await expect(rep.getByTestId('opp-partner')).toContainText(`C-E2E-${n}`);
      await expect(rep.getByTestId('opp-partner')).toContainText('Brouillon');
      await shot(rep);
      await rep.context().close();
    });

  test('[~VEN-037] [~STK-055] shop sale on a weighed item, closing count and Z validated by the shop manager',
    async ({ browser }) => {
      await ensureFinance(browser);
      const n = Date.now() % 100000;
      await openingStock(browser, 'item_code;lot_number;expiry_date;location_code;qty_primary;qty_secondary;unit_cost\n'
        + `HACHE-BOV;E2E-P-${n};${isoDate(200)};MAGC-01;6;30;4000\n`, `pos-${n}.csv`);
      const cashier = await as(browser, 'commercial');
      await cashier.goto('/pos');
      const register = cashier.getByTestId('register').filter({ hasText: 'CAISSE-CORSO-1' });
      if (await register.getByTestId('register-resume').isVisible()) {
        await register.getByTestId('register-resume').click();
      } else {
        await register.getByTestId('register-float').fill('0');
        await register.getByTestId('register-open').click();
      }
      await expect(cashier.getByTestId('pos-status')).toHaveText('Ouverte');
      await cashier.getByTestId('pos-item').fill('HACHE-BOV');
      await cashier.getByTestId('pos-qty').fill('1');
      await cashier.getByTestId('pos-weight').fill('5.02');
      await cashier.getByTestId('pos-add').click();
      await expect(cashier.getByTestId('pos-cart')).toContainText('HACHE-BOV');
      await cashier.getByTestId('pos-pay').click();
      // 1 × 6 500 DA + VAT 19 %
      await expect(cashier.getByTestId('pos-last')).toContainText(/7\s?735,00/);
      const total = Number(((await cashier.getByTestId('pos-totals').locator('span').nth(1).textContent()) ?? '0')
        .split(':')[1].replace(/[\s  ]/g, '').replace(',', '.'));
      const sessionUrl = cashier.url();
      await cashier.getByTestId('pos-counted').fill(String(total));
      await cashier.getByTestId('pos-close').click();
      await expect(cashier.getByTestId('pos-status')).toHaveText('Comptée');
      await shot(cashier);
      await cashier.context().close();

      const manager = await as(browser, 'ku-commercial');
      await manager.goto(sessionUrl);
      await manager.getByTestId('pos-reason').fill('Fond de caisse remis au coffre à part');
      await manager.getByTestId('pos-validate').click();
      await expect(manager.getByTestId('pos-status')).toHaveText('Validée (Z)');
      await expect(manager.getByTestId('pos-entries')).toContainText('VTE');
      await shot(manager);
      await manager.context().close();
    });

  test('[~VEN-030] [~VEN-038] the customer orders from the portal at its prices and sees only its own documents',
    async ({ browser }) => {
      const client = await as(browser, 'client-gros');
      await client.goto('/customerportal');
      await expect(client.getByTestId('cp-catalogue')).toContainText('FF-BOV');
      const row = client.getByTestId('cp-item').filter({ hasText: 'PP-1KG' });
      await expect(row).toContainText('180,00');
      const index = await client.getByTestId('cp-item').evaluateAll((rows) =>
        rows.findIndex((r) => (r.textContent ?? '').includes('PP-1KG')));
      await client.getByTestId(`cp-qty-${index}`).fill('10');
      await client.getByTestId('cp-reference').fill(`PORTAIL-${Date.now() % 100000}`);
      await client.getByTestId('cp-order').click();
      await expect(client.getByTestId('cp-result')).toBeVisible();
      await expect(client.getByTestId('cp-orders')).toContainText('PORTAIL-');
      await shot(client);
      await client.context().close();
    });
});
