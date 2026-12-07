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


test.describe('Phase 8 — maintenance', () => {
  test.describe.configure({ timeout: 420_000 });

  test('[D06] [SCE-030] [SCE-032] counter-based preventive work order, part reserved and issued by the store, permit, acceptance, closing and costs',
    async ({ browser }) => {
      await ensureFinance(browser);
      const n = Date.now() % 100000;
      await openingStock(browser, 'item_code;lot_number;expiry_date;location_code;qty_primary;unit_cost\n'
        + `PDR-LAME;PDR-${n};;SEC-R6-18;5;4500\n`, `pdr-${n}.csv`);

      // SCE-030: the hour counter passes the 500 h threshold → preventive work order generated
      const tech = await as(browser, 'technicien');
      await tech.goto('/maintenance/equipment');
      await tech.getByTestId('eq-row').filter({ hasText: 'SCIE-01' }).first().click();
      const current = Number(((await tech.getByTestId('counter-value-0').textContent()) ?? '0').replace(/[^0-9.]/g, ''));
      await tech.getByTestId('counter-input-0').fill(String(Math.floor(current) + 600));
      await tech.getByTestId('counter-read-0').click();
      await expect(tech.getByTestId('counter-value-0')).toContainText(String(Math.floor(current) + 600));
      await shot(tech);
      await tech.context().close();

      // planning: spare part reserved, technician assigned, permit and lockout (critical equipment, PCI 2)
      const resp = await as(browser, 'resp-maintenance');
      await resp.goto('/maintenance/workorders');
      await resp.getByTestId('wo-table').getByTestId('table-row').filter({ hasText: 'Révision moteur' })
        .filter({ hasText: 'Créé' }).first().click();
      await expect(resp.getByTestId('wo-status')).toHaveText('Créé');
      const woUrl = resp.url();
      await resp.getByTestId('wo-part-item').fill('PDR-LAME');
      await resp.getByTestId('wo-part-qty').fill('1');
      await resp.getByTestId('wo-part-add').click();
      await expect(resp.getByTestId('wo-part')).toHaveCount(1);
      await resp.getByTestId('wo-tech').fill('technicien');
      await resp.getByTestId('wo-release').click();
      await expect(resp.getByTestId('wo-status')).toHaveText('Planifié');
      await resp.getByTestId('wo-permit-number').fill(`PT-${n}`);
      await resp.getByTestId('wo-permit-validate').click();
      await expect(resp.getByTestId('wo-permit')).toContainText(`PT-${n}`);
      await shot(resp);
      await resp.context().close();

      // PCI 3: no store self-service for technicians; the storekeeper issues against the work order
      const tech2 = await as(browser, 'technicien');
      await tech2.goto(woUrl);
      await tech2.getByTestId('wo-start').click();
      await expect(tech2.getByTestId('wo-status')).toHaveText('En cours');
      await tech2.getByTestId('part-qty-0').fill('1');
      await tech2.getByTestId('part-issue-0').click();
      await expect(tech2.locator('.mat-mdc-snack-bar-label').last()).toBeVisible();
      await shot(tech2);
      await tech2.context().close();
      const mag = await as(browser, 'magasinier');
      await mag.goto(woUrl);
      await mag.getByTestId('part-qty-0').fill('1');
      await mag.getByTestId('part-issue-0').click();
      await expect(mag.getByTestId('wo-part').first()).toContainText('500,00');
      await shot(mag);
      await mag.context().close();

      // PCI 4: hours and report, valuation frozen at submission
      const tech3 = await as(browser, 'technicien');
      await tech3.goto(woUrl);
      await tech3.getByTestId('wo-hours').fill('3.5');
      await tech3.getByTestId('wo-labour').click();
      await tech3.getByTestId('wo-report').fill('Roulements contrôlés, poulies réalignées, lame remplacée, essais conformes');
      await tech3.getByTestId('wo-submit').click();
      await expect(tech3.getByTestId('wo-status')).toHaveText('Soumis');
      await expect(tech3.getByTestId('wo-total')).toContainText('700,00');
      await shot(tech3);
      await tech3.context().close();

      // PCI 5: acceptance by production; PCI 6: closing by the GMAO administrator
      const lead = await as(browser, 'chef-atelier');
      await lead.goto(woUrl);
      await lead.getByTestId('acc-noload').check();
      await lead.getByTestId('acc-load').check();
      await lead.getByTestId('acc-comment').fill('Essais à vide puis en charge conformes, consignation levée');
      await lead.getByTestId('wo-accept').click();
      await expect(lead.getByTestId('wo-status')).toHaveText('Réceptionné');
      await shot(lead);
      await lead.context().close();
      const ku = await as(browser, 'ku-maintenance');
      await ku.goto(woUrl);
      await ku.getByTestId('wo-close').click();
      await expect(ku.getByTestId('wo-status')).toHaveText('Clôturé');
      await shot(ku);
      await ku.context().close();

      // PCI 7: cost analysis by management control
      const cdg = await as(browser, 'cdg');
      await cdg.goto('/maintenance/dashboard');
      await expect(cdg.getByTestId('mnt-costs')).toContainText('SCIE-01');
      await shot(cdg);
      await cdg.context().close();
    });

  test('[SCE-031] corrective request with the equipment down, converted by maintenance, diagnosed, repaired and accepted',
    async ({ browser }) => {
      const n = Date.now() % 100000;
      const lead = await as(browser, 'chef-atelier');
      await lead.goto('/maintenance/requests');
      await lead.getByTestId('di-equipment').selectOption({ label: 'COMP-CF02 — Compresseur chambre froide 2' });
      await lead.getByTestId('di-criticality').selectOption('STOP');
      await lead.getByTestId('di-description').fill(`Compresseur à l’arrêt, alarme haute pression (${n})`);
      await lead.getByTestId('di-create').click();
      await expect(lead.getByTestId('di-table').getByTestId('table-row').first()).toContainText(String(n));
      await shot(lead);
      await lead.context().close();

      const resp = await as(browser, 'resp-maintenance');
      await resp.goto('/maintenance/requests');
      await resp.getByTestId('di-table').getByTestId('table-row').filter({ hasText: String(n) }).first().click();
      await resp.getByTestId('di-convert').click();
      await expect(resp.getByTestId('wo-status')).toHaveText('Créé');
      const woUrl = resp.url();
      await resp.getByTestId('wo-diagnosis').fill('Pressostat haute pression défectueux, condenseur encrassé');
      await resp.getByTestId('wo-diagnose').click();
      await expect(resp.getByTestId('wo-diagnosis-view')).toContainText('Pressostat');
      await resp.getByTestId('wo-tech').fill('technicien');
      await resp.getByTestId('wo-release').click();
      await expect(resp.getByTestId('wo-status')).toHaveText('Planifié');
      await shot(resp);
      await resp.context().close();

      const tech = await as(browser, 'technicien');
      await tech.goto(woUrl);
      await tech.getByTestId('wo-start').click();
      await tech.getByTestId('wo-hours').fill('2');
      await tech.getByTestId('wo-labour').click();
      await tech.getByTestId('wo-report').fill('Pressostat remplacé, condenseur nettoyé, redémarrage et pressions nominales');
      await tech.getByTestId('wo-submit').click();
      await expect(tech.getByTestId('wo-status')).toHaveText('Soumis');
      await shot(tech);
      await tech.context().close();

      const lead2 = await as(browser, 'chef-atelier');
      await lead2.goto(woUrl);
      await lead2.getByTestId('acc-noload').check();
      await lead2.getByTestId('acc-load').check();
      await lead2.getByTestId('wo-accept').click();
      await expect(lead2.getByTestId('wo-status')).toHaveText('Réceptionné');
      await shot(lead2);
      await lead2.context().close();
      const resp2 = await as(browser, 'resp-maintenance');
      await resp2.goto('/maintenance/dashboard');
      await expect(resp2.getByTestId('mnt-kpis')).toBeVisible();
      await shot(resp2);
      await resp2.context().close();
    });
});
