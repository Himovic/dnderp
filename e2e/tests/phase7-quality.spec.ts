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


async function openLot(page: Page, lot: string): Promise<void> {
  await page.goto('/inventory/lots');
  await page.getByTestId('lot-search').fill(lot);
  await page.getByTestId('lots-table').getByTestId('table-row').filter({ hasText: lot }).first().click();
  await expect(page.getByTestId('lot-status')).toBeVisible();
}

test.describe('Phase 7 — quality, HACCP, cold chain', () => {
  test.describe.configure({ timeout: 420_000 });

  test('[D05] [SCE-028] [~SCE-027] lot blocked, controlled, NC with rework and CAPA, recontrolled and released by double validation',
    async ({ browser }) => {
      await ensureFinance(browser);
      const n = Date.now() % 100000;
      const lot = `E2E-Q-${n}`;
      await openingStock(browser, 'item_code;lot_number;expiry_date;location_code;qty_primary;qty_secondary;unit_cost\n'
        + `FF-BOV;${lot};${isoDate(10)};CF01-A1-05-1;10;50;1800\n`, `q-${n}.csv`);

      // the quality key user blocks the lot
      const ku = await as(browser, 'ku-qualite');
      await openLot(ku, lot);
      await ku.getByTestId('lot-reason').fill('Suspicion de rupture de froid au déchargement');
      await ku.getByTestId('lot-block').click();
      await expect(ku.getByTestId('lot-status')).toHaveText('Bloqué');
      await shot(ku);
      await ku.context().close();

      // PCI 0/1: the technician samples and measures with calibrated instruments; out of tolerance
      const tech = await as(browser, 'technicien-cq');
      await tech.goto('/quality/inspections');
      await tech.getByTestId('insp-lot').fill(lot);
      await tech.getByTestId('insp-create').click();
      await expect(tech.getByTestId('insp-status')).toHaveText('Ouverte');
      const inspectionUrl = tech.url();
      await tech.getByTestId('insp-sample').click();
      await expect(tech.getByTestId('insp-status')).toHaveText('Prélevée');
      await tech.getByTestId('res-value-0').fill('6.5');
      await tech.getByTestId('res-instrument-0').selectOption({ label: 'SONDE-01' });
      await tech.getByTestId('res-value-1').fill('5.8');
      await tech.getByTestId('res-instrument-1').selectOption({ label: 'PH-01' });
      await tech.getByTestId('res-reagent-1').fill('TAMPON-24-118');
      await tech.getByTestId('res-ok-2').selectOption('true');
      await tech.getByTestId('insp-record').click();
      await expect(tech.getByTestId('insp-status')).toHaveText('Mesurée');
      await expect(tech.getByTestId('insp-conform')).toHaveText('Non');
      // the analyst cannot grant a derogation; he declares the non-conformity (lot isolated)
      await tech.getByTestId('insp-comment').fill('Température à cœur 6,5 °C au contrôle libératoire');
      await tech.getByTestId('insp-derogate').click();
      await expect(tech.locator('.mat-mdc-snack-bar-label').last()).toBeVisible();
      await tech.getByTestId('insp-nc').click();
      await expect(tech.getByTestId('nc-status')).toHaveText('Ouverte');
      await expect(tech.getByTestId('nc-lot-status')).toHaveText('NC');
      const ncUrl = tech.url();
      await shot(tech);
      await tech.context().close();

      // PCI 3: the fate is decided by quality management (another user); rework puts the lot back in quarantine
      const rq = await as(browser, 'resp-qualite');
      await rq.goto(ncUrl);
      await rq.getByTestId('nc-disp-select').selectOption('REWORK');
      await rq.getByTestId('nc-reason').fill('Re-refroidissement 24 h en chambre froide puis recontrôle');
      await rq.getByTestId('nc-decide').click();
      await expect(rq.getByTestId('nc-status')).toHaveText('Décidée');
      await expect(rq.getByTestId('nc-lot-status')).toHaveText('QUARANTINE');
      await rq.getByTestId('nc-capa-title').fill('Maîtrise du froid au déchargement');
      await rq.getByTestId('nc-capa-owner').fill('technicien-cq');
      await rq.getByTestId('nc-capa-create').click();
      await expect(rq.getByTestId('capa-status')).toHaveText('Brouillon');
      const capaUrl = rq.url();
      await shot(rq);
      await rq.context().close();

      // PCI 5: structured analysis by the owner, who cannot validate his own plan
      const owner = await as(browser, 'technicien-cq');
      await owner.goto(capaUrl);
      await owner.getByTestId('capa-method').selectOption('FIVE_WHY');
      await owner.getByTestId('capa-root').fill('Porte du quai restée ouverte pendant un déchargement prolongé');
      await owner.getByTestId('capa-actions').fill(`Installer un rideau à lanières au quai | technicien-cq | ${isoDate(7)}`);
      await owner.getByTestId('capa-analyse').click();
      await expect(owner.getByTestId('capa-root-view')).toContainText('Porte du quai');
      await owner.getByTestId('capa-validate').click();
      await expect(owner.locator('.mat-mdc-snack-bar-label').last()).toBeVisible();
      await expect(owner.getByTestId('capa-status')).toHaveText('Brouillon');
      await shot(owner);
      await owner.context().close();
      const rq2 = await as(browser, 'resp-qualite');
      await rq2.goto(capaUrl);
      await rq2.getByTestId('capa-validate').click();
      await expect(rq2.getByTestId('capa-status')).toHaveText('Plan validé');
      await shot(rq2);
      await rq2.context().close();
      const doer = await as(browser, 'technicien-cq');
      await doer.goto(capaUrl);
      await doer.getByTestId('capa-evidence-0').fill('Rideau posé, photo jointe au dossier');
      await doer.getByTestId('capa-done-0').click();
      await expect(doer.getByTestId('capa-status')).toHaveText('Réalisée');
      // recontrol after rework: conforming
      await doer.goto(inspectionUrl);
      await doer.getByTestId('res-value-0').fill('3.1');
      await doer.getByTestId('insp-record').click();
      await expect(doer.getByTestId('insp-conform')).toHaveText('Oui');
      await shot(doer);
      await doer.context().close();

      // PCI 2: usage decision, then release by two distinct quality validators
      const rq3 = await as(browser, 'resp-qualite');
      await rq3.goto(inspectionUrl);
      await rq3.getByTestId('insp-comment').fill('Recontrôle conforme après re-refroidissement');
      await rq3.getByTestId('insp-accept').click();
      await expect(rq3.getByTestId('insp-status')).toHaveText('Acceptée');
      await openLot(rq3, lot);
      await rq3.getByTestId('lot-reason').fill('Dossier de lot complet, recontrôle conforme');
      await rq3.getByTestId('lot-release').click();
      await expect(rq3.getByTestId('release-pending')).toContainText('resp-qualite');
      await shot(rq3);
      await rq3.context().close();
      const ku2 = await as(browser, 'ku-qualite');
      await openLot(ku2, lot);
      await ku2.getByTestId('lot-reason').fill('Contre-visa de libération');
      await ku2.getByTestId('lot-release').click();
      await expect(ku2.getByTestId('lot-status')).toHaveText('Disponible');
      await shot(ku2);
      await ku2.context().close();
      const rq4 = await as(browser, 'resp-qualite');
      await rq4.goto(ncUrl);
      await rq4.getByTestId('nc-close').click();
      await expect(rq4.getByTestId('nc-status')).toHaveText('Clôturée');
      await rq4.goto('/quality/dashboard');
      await expect(rq4.getByTestId('qua-kpis')).toBeVisible();
      await shot(rq4);
      await rq4.context().close();
    });

  test('[~SCE-029] audit with a major finding, its corrective action and evidence, closed by quality', async ({ browser }) => {
    const rq = await as(browser, 'resp-qualite');
    await rq.goto('/quality/audits');
    await rq.getByTestId('audit-kind').selectOption('HACCP');
    await rq.getByTestId('audit-scope').fill('Chambres froides et quai d’expédition');
    await rq.getByTestId('audit-plan').click();
    await expect(rq.getByTestId('audit-status')).toHaveText('Planifié');
    const auditUrl = rq.url();
    await rq.getByTestId('finding-severity').selectOption('MAJOR');
    await rq.getByTestId('finding-description').fill('Relevés de température non signés sur trois jours');
    await rq.getByTestId('finding-owner').fill('technicien-cq');
    await rq.getByTestId('finding-add').click();
    await expect(rq.getByTestId('audit-finding')).toHaveCount(1);
    await rq.getByTestId('audit-report').fill('Audit HACCP du site : un écart majeur, plan d’actions en cours.');
    await rq.getByTestId('audit-report-save').click();
    await expect(rq.getByTestId('audit-status')).toHaveText('Rapport émis');
    await rq.getByTestId('evidence-title').fill('Feuille de présence');
    await rq.getByTestId('evidence-file').setInputFiles({ name: 'presence.pdf', mimeType: 'application/pdf',
      buffer: Buffer.from('%PDF-1.4 audit evidence') });
    await expect(rq.getByTestId('audit-evidence')).toContainText('Feuille de présence');
    await rq.getByTestId('audit-close').click();
    await expect(rq.locator('.mat-mdc-snack-bar-label').last()).toBeVisible();
    const capaUrl = await rq.getByTestId('audit-capa-link').getAttribute('href');
    await shot(rq);
    await rq.context().close();
    const owner = await as(browser, 'technicien-cq');
    await owner.goto(capaUrl ?? '/');
    await owner.getByTestId('capa-method').selectOption('ISHIKAWA');
    await owner.getByTestId('capa-root').fill('Le formulaire papier n’exige pas de signature du relevé');
    await owner.getByTestId('capa-actions').fill('Saisie des relevés dans l’ERP avec signature');
    await owner.getByTestId('capa-analyse').click();
    await expect(owner.getByTestId('capa-root-view')).toContainText('formulaire');
    await shot(owner);
    await owner.context().close();
    const rq2 = await as(browser, 'resp-qualite');
    await rq2.goto(capaUrl ?? '/');
    await rq2.getByTestId('capa-validate').click();
    await expect(rq2.getByTestId('capa-status')).toHaveText('Plan validé');
    await rq2.goto(auditUrl);
    await rq2.getByTestId('audit-close').click();
    await expect(rq2.getByTestId('audit-status')).toHaveText('Clôturée');
    await shot(rq2);
    await rq2.context().close();
  });

  test('[~QUA-108] HACCP deviation recorded with its corrective action opens an NC; cold room reading shown live',
    async ({ browser }) => {
      const lead = await as(browser, 'chef-atelier');
      await lead.goto('/quality/haccp');
      await lead.getByTestId('ccp-value-0').fill('14');
      await lead.getByTestId('ccp-record-0').click();
      await expect(lead.locator('.mat-mdc-snack-bar-label').last()).toContainText('action corrective');
      await lead.getByTestId('ccp-comment-0').fill('Découpe arrêtée, pièces remises en chambre, climatisation relancée');
      await lead.getByTestId('ccp-record-0').click();
      await expect(lead.locator('.mat-mdc-snack-bar-label').last()).toContainText('non-conformité');
      await shot(lead);
      await lead.context().close();
      const rq = await as(browser, 'resp-qualite');
      await rq.goto('/quality/nonconformities');
      await expect(rq.getByTestId('nc-table').getByTestId('table-row').first()).toContainText('Écart CCP');
      await rq.goto('/coldchain/sensors');
      await rq.getByTestId('sensor-input-0').fill('2.8');
      await rq.getByTestId('sensor-read-0').click();
      await expect(rq.getByTestId('sensor-value-0')).toContainText('2.8');
      await expect(rq.getByTestId('sensor-state-0')).toHaveText('Normal');
      await shot(rq);
      await rq.context().close();
    });
});
