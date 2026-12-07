import { readFileSync } from 'node:fs';
import { Browser, Page, expect, request, test } from '@playwright/test';
import { login, shot } from './helpers';
import { textPdf } from './pdf';

const API_URL = process.env.E2E_API_URL ?? 'http://localhost:8080';

interface Session {
  page: Page;
  companyId: string;
}

/** Signs in and keeps the id of the current company (first of the list unless chosen). */
async function as(browser: Browser, username: string): Promise<Session> {
  const context = await browser.newContext({ locale: 'fr-FR', acceptDownloads: true });
  const page = await context.newPage();
  const companies = page.waitForResponse((r) => r.url().endsWith('/api/v1/platform/companies') && r.status() === 200);
  await login(page, username);
  const list = (await (await companies).json()) as { id: string }[];
  const stored = await page.evaluate(() => localStorage.getItem('dd-erp.company'));
  return { page, companyId: stored && list.some((c) => c.id === stored) ? stored : list[0].id };
}

function lastSnack(page: Page) {
  return page.locator('.mat-mdc-snack-bar-label').last();
}

/** Row of a server-side table containing a text. */
function row(page: Page, table: string, text: string) {
  return page.getByTestId(table).getByTestId('table-row').filter({ hasText: text }).first();
}

test.describe('Phase 11 — interfaces, replay console, API clients, AI assistant', () => {
  test.describe.configure({ timeout: 300_000 });

  test('[SCE-042] [~DSI-164] [~DSI-165] [~DSI-167] [~EXT-0415] [~EXT-0420] inbound flow from an API client: rejected message detected, journalised, alerted, corrected and replayed by another user',
    async ({ browser }) => {
      const n = Date.now().toString(36).toUpperCase();
      const code = `E2E_ART_${n}`;
      const clientId = `e2e-wms-${n.toLowerCase()}`;
      const itemCode = `E2E-INT-${n}`;

      // 1. the IT administrator declares the interface (Annexe B sheet); he cannot validate it himself
      const admin = await as(browser, 'admin');
      const a = admin.page;
      await a.goto('/integration/interfaces');
      await a.getByTestId('int-new-interface').click();
      await a.getByTestId('int-f-code').fill(code);
      await a.getByTestId('int-f-name').fill('Articles du WMS partenaire');
      await a.getByTestId('int-f-source').fill('WMS partenaire');
      await expect(a.getByTestId('int-f-handler').locator('option[value="import:masterdata.item"]')).toHaveCount(1);
      await a.getByTestId('int-f-handler').selectOption('import:masterdata.item');
      await a.getByTestId('int-f-owner').fill('KEY_USER_INVENTORY');
      await a.getByTestId('int-f-data').fill('Fiches articles (code, désignation, type, unité, famille)');
      await a.getByTestId('int-save').click();
      await expect(a.getByTestId('int-sheet-status')).toContainText('À valider');
      await a.getByTestId('int-validate').click();
      await expect(lastSnack(a)).toContainText('Séparation des tâches');
      await shot(a, 'fiche-interface-sod');

      // 2. the security administrator validates it
      const sec = (await as(browser, 'secadmin')).page;
      await sec.goto('/integration/interfaces');
      await sec.getByTestId('int-filter-status').selectOption('PENDING');
      await row(sec, 'int-interfaces', code).click();
      await sec.getByTestId('int-validate').click();
      await expect(sec.getByTestId('int-sheet-status')).toContainText('Active');
      await expect(sec.getByTestId('int-sheet-status')).toContainText('secadmin');
      await shot(sec, 'interface-validee');

      // 3. API client of the partner: technical role, key shown once, activated by another user
      await a.goto('/integration/api-clients');
      await a.getByTestId('int-new-client').click();
      await a.getByTestId('int-c-id').fill(clientId);
      await a.getByTestId('int-c-name').fill('WMS partenaire');
      await a.getByTestId('int-c-role').fill('BUYER');
      await a.getByTestId('int-c-company').selectOption('yes');
      await a.getByTestId('int-c-validity').fill('30');
      await a.getByTestId('int-c-save').click();
      const apiKey = (await a.getByTestId('int-api-key').textContent())?.trim() ?? '';
      expect(apiKey).toMatch(/^dderp_/);
      await shot(a, 'cle-api-affichee');
      await a.getByTestId('int-c-approve').click();
      await expect(lastSnack(a)).toContainText('Séparation des tâches');
      await sec.goto('/integration/api-clients');
      await row(sec, 'int-clients', clientId).click();
      await sec.getByTestId('int-c-approve').click();
      await expect(sec.getByTestId('int-client-panel')).toContainText('Actif');
      await shot(sec, 'client-api-actif');

      // 4. the partner sends an item with an unknown family: refused (422), kept in the journal; the same message
      //    sent again is recognised by its idempotency key
      const api = await request.newContext({ baseURL: API_URL });
      const bad = { rows: [{ code: itemCode, name_fr: 'Article reçu par interface', type: 'CUT', stock_uom: 'PCE', family_code: 'FAM-INCONNUE' }] };
      const send = (key: string | null, body: unknown) => api.post(`/api/v1/integration/inbound/${code}?companyId=${admin.companyId}`, {
        headers: { ...(key ? { 'X-Api-Key': key } : {}), 'Idempotency-Key': `${code}-1`, 'Content-Type': 'application/json' },
        data: JSON.stringify(body),
      });
      expect((await send(null, bad)).status()).toBe(401);
      const first = await send(apiKey, bad);
      expect(first.status()).toBe(422);
      const failed = await first.json();
      expect(failed.status).toBe('FAILED');
      expect(failed.last_error).toContain('Famille inconnue');
      const again = await send(apiKey, bad);
      expect((await again.json()).duplicate).toBe(true);

      // 5. supervision: the interface shows the incident
      await sec.goto('/integration/monitoring');
      await expect(sec.getByTestId(`int-health-${code}`)).toContainText('Incident');
      await expect(sec.getByTestId('int-open-incidents')).not.toHaveText('0');
      await shot(sec, 'supervision-incident');

      // 6. the administrator corrects the content (motivated) but cannot replay his own correction
      await a.goto(`/integration/messages?interface=${code}`);
      await row(a, 'int-messages', code).click();
      await expect(a.getByTestId('int-msg-status-chip')).toContainText('En échec');
      await expect(a.getByTestId('int-msg-error')).toContainText('Famille inconnue');
      await shot(a, 'message-en-echec');
      const fixed = { rows: [{ code: itemCode, name_fr: 'Article reçu par interface', type: 'CUT', stock_uom: 'PCE' }] };
      await a.getByTestId('int-payload').fill(JSON.stringify(fixed, null, 2));
      await a.getByTestId('int-reason').fill('Famille inexistante chez nous : article importé sans famille');
      await a.getByTestId('int-fix').click();
      await expect(lastSnack(a)).toContainText('autre utilisateur');
      await a.getByTestId('int-replay').click();
      await expect(lastSnack(a)).toContainText('Séparation des tâches');

      // 7. the stock key user (owner of the flow) replays it: processed, incident resolved, history complete
      const ku = (await as(browser, 'ku-stocks')).page;
      await ku.goto(`/integration/incidents`);
      await expect(row(ku, 'int-incidents', code)).toContainText('Message en échec');
      await row(ku, 'int-incidents', code).click();
      await expect(ku.getByTestId('int-msg-status-chip')).toContainText('En échec');
      await ku.getByTestId('int-replay').click();
      await expect(ku.getByTestId('int-msg-status-chip')).toContainText('Traité');
      await expect(ku.getByTestId('int-msg-reference')).toContainText('masterdata.item');
      const history = ku.getByTestId('int-msg-events');
      for (const step of ['Réception', 'Échec', 'Correction', 'Rejeu', 'Traitement']) {
        await expect(history).toContainText(step);
      }
      await expect(ku.getByTestId('int-msg-incidents')).toContainText('Résolu');
      await shot(ku, 'message-rejoue');

      // 8. calls of the client are logged; once revoked its key is refused
      await a.goto('/integration/api-clients');
      await row(a, 'int-clients', clientId).click();
      await expect(a.getByTestId('int-calls').getByTestId('table-row').first()).toContainText('/api/v1/integration/inbound/');
      await a.getByTestId('int-c-reason').fill('Fin du contrat de prestation WMS');
      await a.getByTestId('int-c-revoke').click();
      await expect(a.getByTestId('int-client-panel')).toContainText('Révoqué');
      await shot(a, 'client-revoque');
      expect((await send(apiKey, fixed)).status()).toBe(401);
      await api.dispose();
    });

  test('[~DSI-166] administration exports are downloaded as CSV and logged', async ({ browser }) => {
    const a = (await as(browser, 'admin')).page;
    await a.goto('/admin/console');
    await expect(a.getByTestId('admin-export-users')).toBeVisible();
    const download = a.waitForEvent('download');
    await a.getByTestId('admin-export-assignments').click();
    const file = await download;
    expect(file.suggestedFilename()).toBe('admin-assignments.csv');
    const csv = readFileSync((await file.path()) as string, 'utf-8');
    expect(csv).toContain('username');
    expect(csv).toContain('secadmin');
    await shot(a, 'console-admin');
  });

  test('[~DSI-165] AI assistant: KPI forecast accepted as a target change, anomalies rejected, invoice fields read from a PDF',
    async ({ browser }) => {
      // monthly history of the KPIs (three months computed by management control)
      const cdg = (await as(browser, 'cdg')).page;
      await cdg.goto('/bi/dashboards/WMS');
      await expect(cdg.getByTestId('bi-cards')).toBeVisible();
      const now = new Date();
      for (let back = 2; back >= 0; back--) {
        const d = new Date(now.getFullYear(), now.getMonth() - back, 1);
        const month = `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}`;
        await cdg.getByTestId('bi-month').fill(month);
        const computed = cdg.waitForResponse((r) => r.url().includes('/snapshots?') && r.request().method() === 'POST');
        await cdg.getByTestId('bi-compute').click();
        expect((await computed).status()).toBe(200);
      }

      await cdg.goto('/ai/assistant');
      await expect(cdg.getByTestId('ai-status')).toContainText('disponible');
      await cdg.getByTestId('ai-kpi').selectOption('INV_STOCK_VALUE');
      await cdg.getByTestId('ai-horizon').fill('3');
      await cdg.getByTestId('ai-forecast').click();
      await expect(cdg).toHaveURL(/\/ai\/suggestions\//);
      await expect(cdg.getByTestId('ai-suggestion-status')).toContainText('Proposée');
      await expect(cdg.getByTestId('ai-chart')).toBeVisible();
      await expect(cdg.getByTestId('ai-forecast-table').getByTestId('simple-row')).toHaveCount(3);
      await cdg.getByTestId('ai-comment').fill('Objectif aligné sur la tendance du stock');
      await cdg.getByTestId('ai-accept').click();
      await expect(cdg.getByTestId('ai-suggestion-status')).toContainText('Acceptée');
      await expect(cdg.getByTestId('ai-applied')).toContainText('BI-CHANGE:');
      await shot(cdg, 'prevision-acceptee');
      // the accepted forecast is only a request: the KPI change waits for another user
      await cdg.goto('/bi/settings');
      await expect(cdg.getByText(/Prévision de l.assistant acceptée/).first()).toBeVisible();
      await shot(cdg, 'demande-changement-kpi');

      // anomalies: a decision is always motivated
      await cdg.goto('/ai/assistant');
      await cdg.getByTestId('ai-kpi').selectOption('INV_STOCK_VALUE');
      await cdg.getByTestId('ai-anomalies').click();
      await expect(cdg).toHaveURL(/\/ai\/suggestions\//);
      await expect(cdg.getByTestId('ai-anomaly-table')).toBeVisible();
      await cdg.getByTestId('ai-comment').fill('Historique trop court pour conclure');
      await cdg.getByTestId('ai-reject').click();
      await expect(cdg.getByTestId('ai-suggestion-status')).toContainText('Rejetée');
      await shot(cdg, 'anomalies-rejetees');

      // invoice reading for the accountant: proposed fields, consistent amounts
      const acc = (await as(browser, 'comptable')).page;
      await acc.goto('/ai/assistant');
      await acc.getByTestId('ai-invoice-file').setInputFiles({
        name: 'facture-FA-2026-0042.pdf', mimeType: 'application/pdf',
        buffer: textPdf(['SARL EMBALLAGES DU SAHEL', 'NIF : 000216001234567', 'Facture No FA-2026-0042', 'Date : 03/11/2026',
          'Total HT : 100.000,00', 'TVA 19 % : 19.000,00', 'Total TTC : 119.000,00']),
      });
      await acc.getByTestId('ai-extract').click();
      await expect(acc).toHaveURL(/\/ai\/suggestions\//);
      const fields = acc.getByTestId('ai-fields');
      await expect(fields).toContainText('FA-2026-0042');
      await expect(fields).toContainText('2026-11-03');
      await expect(fields).toContainText('000216001234567');
      await expect(fields).toContainText('119');
      await expect(acc.getByText('confiance 100 %')).toBeVisible();
      await shot(acc, 'lecture-facture');
      await acc.getByTestId('ai-comment').fill('Champs repris dans la saisie de la facture');
      await acc.getByTestId('ai-accept').click();
      await expect(acc.getByTestId('ai-suggestion-status')).toContainText('Acceptée');
      await acc.goto('/ai/suggestions');
      await expect(acc.getByTestId('ai-suggestions').getByTestId('table-row').first()).toContainText('facture-FA-2026-0042.pdf');
    });
});
