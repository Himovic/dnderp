import { Browser, Page, expect, test } from '@playwright/test';
import { login, shot } from './helpers';

async function as(browser: Browser, username: string): Promise<Page> {
  const context = await browser.newContext({ locale: 'fr-FR', acceptDownloads: true });
  const page = await context.newPage();
  await login(page, username);
  return page;
}

/** dd/MM/yyyy of today (bank statement format). */
function frDate(d = new Date()): string {
  return `${String(d.getDate()).padStart(2, '0')}/${String(d.getMonth() + 1).padStart(2, '0')}/${d.getFullYear()}`;
}

function formatted(n: number): string {
  return n.toLocaleString('fr-FR', { minimumFractionDigits: 2, maximumFractionDigits: 2 });
}

test.describe('Phase 2 — finance and treasury (D07)', () => {
  test.describe.configure({ timeout: 240_000 });

  test('[D07] [SCE-008] [~TRS-018] invoice, double-signed payment, statement import, reconciliation and reporting',
    async ({ browser }) => {
      const year = new Date().getFullYear();
      // Unique amounts per run so that automatic reconciliation stays unambiguous.
      const n = Date.now() % 900 + 1;
      const net = 100000 + n * 100;
      const vat = 19000 + n * 19;
      const gross = net + vat;
      const ref = `FA-E2E-${n}`;

      // 1. Finance key user: SCF initialisation of the demo company (idempotent).
      const ku = await as(browser, 'ku-finance');
      const accountsLoaded = ku.waitForResponse((r) => r.url().includes('/finance/accounts'));
      await ku.goto('/finance/setup');
      await accountsLoaded;
      if (await ku.getByTestId('fin-initialise').isVisible()) {
        await ku.getByTestId('init-year').fill(String(year));
        await ku.getByTestId('fin-initialise').click();
        await expect(ku.getByTestId('fin-initialise')).toBeHidden();
      }
      await shot(ku);
      await ku.context().close();

      // Management controller (owner of the analytic axes): cost centre ADM (idempotent).
      const cdg = await as(browser, 'cdg');
      const ccLoaded = cdg.waitForResponse((r) => r.url().includes('/finance/analytic/values'));
      await cdg.goto('/finance/setup');
      await ccLoaded;
      if (!((await cdg.getByTestId('cost-centers').textContent()) ?? '').includes('ADM')) {
        await cdg.getByTestId('cc-code').fill('ADM');
        await cdg.getByTestId('cc-label').fill('Administration');
        await cdg.getByTestId('cc-add').click();
        await expect(cdg.getByTestId('cost-centers')).toContainText('ADM');
      }
      await shot(cdg);
      await cdg.context().close();

      // 2. Accountant enters the supplier invoice; another accountant validates it (SoD).
      const acc = await as(browser, 'comptable');
      const journals = acc.waitForResponse((r) => r.url().includes('/finance/journals'));
      await acc.goto('/finance/entries/new');
      await journals;
      await acc.getByTestId('entry-journal').click();
      await acc.getByRole('option', { name: /^ACH/ }).click();
      await acc.getByTestId('entry-reference').fill(ref);
      await acc.getByTestId('entry-description').fill('Facture Emballages Sahel — films sous vide');
      await acc.getByTestId('line-add').click();
      await acc.getByTestId('line-account-0').fill('613');
      await acc.getByTestId('line-debit-0').fill(String(net));
      await acc.getByTestId('line-cc-0').fill('ADM');
      await acc.getByTestId('line-account-1').fill('4456');
      await acc.getByTestId('line-debit-1').fill(String(vat));
      await acc.getByTestId('line-account-2').fill('401');
      await acc.getByTestId('line-partner-2').fill('F-EMB-001');
      await acc.getByTestId('line-credit-2').fill(String(gross));
      await expect(acc.getByTestId('total-debit')).toHaveText(formatted(gross));
      await acc.getByTestId('entry-save').click();
      await expect(acc.getByTestId('entry-status')).toHaveText('Brouillon');
      const entryUrl = acc.url();
      await acc.getByTestId('entry-validate').click();
      await expect(acc.locator('.mat-mdc-snack-bar-label').last()).toBeVisible();
      await expect(acc.getByTestId('entry-status')).toHaveText('Brouillon');
      await shot(acc);
      await acc.context().close();

      const chief = await as(browser, 'chef-comptable');
      await chief.goto(entryUrl);
      await chief.getByTestId('entry-validate').click();
      await expect(chief.getByTestId('entry-status')).toHaveText('Validée');
      await shot(chief);
      await chief.context().close();

      // 3. Treasurer proposes the payment (verified RIB only); signatories sign; treasurer executes.
      const trs = await as(browser, 'tresorier');
      await trs.goto('/treasury/payments');
      await expect(trs.getByTestId('proposal-bank')).toContainText('BNA-CORSO');
      await trs.getByTestId('proposal-run').click();
      await expect(trs.getByTestId('order-status')).toHaveText('À signer');
      await expect(trs.getByTestId('order-lines')).toContainText('Emballages Sahel');
      await expect(trs.getByTestId('order-lines')).toContainText(ref);
      // The order pays every due invoice of the supplier (earlier runs may have left some on a reused database).
      const orderTotal = Number(((await trs.getByTestId('order-total').textContent()) ?? '0')
        .replace(/[\s\u202f\u00a0]/g, '').replace(',', '.'));
      expect(orderTotal).toBeGreaterThanOrEqual(gross);
      const orderUrl = trs.url();
      const orderNumber = (await trs.getByTestId('order-number').textContent())?.trim() ?? '';
      // The preparer cannot sign (no signing permission).
      await trs.getByTestId('order-sign').click();
      await expect(trs.locator('.mat-mdc-snack-bar-label').last()).toBeVisible();
      await expect(trs.getByTestId('order-status')).toHaveText('À signer');

      const dg = await as(browser, 'direction');
      await dg.goto(orderUrl);
      await dg.getByTestId('order-sign').click();
      await expect(dg.getByTestId('order-status')).toHaveText('1re signature');
      await dg.getByTestId('order-sign').click();
      await expect(dg.locator('.mat-mdc-snack-bar-label').last()).toContainText('Double signature refusée');
      await shot(dg);
      await dg.context().close();

      const daf = await as(browser, 'daf');
      await daf.goto(orderUrl);
      await daf.getByTestId('order-sign').click();
      await expect(daf.getByTestId('order-status')).toHaveText('Approuvé');
      await shot(daf);
      await daf.context().close();

      await trs.goto(orderUrl);
      const download = trs.waitForEvent('download');
      await trs.getByTestId('order-execute').click();
      expect((await download).suggestedFilename()).toContain(orderNumber);
      await expect(trs.getByTestId('order-status')).toHaveText('Exécuté');

      // 4. Bank statement: the transfer is matched automatically, the bank fees are an exception.
      await trs.goto('/treasury/reconciliation');
      await expect(trs.getByTestId('rec-bank')).toContainText('BNA-CORSO');
      const csv = 'Date;Libellé;Référence;Montant\n'
        + `${frDate()};VIR EMIS ${orderNumber};${ref};-${orderTotal.toFixed(2).replace('.', ',')}\n`
        + `${frDate()};COMMISSION TENUE DE COMPTE;FR-${n};-1500,00\n`;
      await trs.getByTestId('statement-file').setInputFiles({
        name: `releve-${n}.csv`, mimeType: 'text/csv', buffer: Buffer.from(csv, 'utf-8'),
      });
      await expect(trs.getByTestId('import-result')).toContainText('2 opérations importées, 1 rapprochées');
      const feeLine = trs.getByTestId('unmatched-bank-line').filter({ hasText: `FR-${n}` });
      await feeLine.getByTestId('fees-cc').fill('ADM');
      await feeLine.getByTestId('book-fees').click();
      await expect(trs.getByTestId('unmatched-bank-line').filter({ hasText: `FR-${n}` })).toHaveCount(0);
      await expect(trs.getByTestId('reconciled')).toHaveText('Rapproché');
      await shot(trs);
      await trs.context().close();

      // 5. Reporting: trial balance with the expense (cost centre) and the bank fees.
      const rep = await as(browser, 'chef-comptable');
      await rep.goto('/finance/reports');
      await rep.getByTestId('report-trial').click();
      await rep.getByTestId('report-run').click();
      const table = rep.getByTestId('report-table');
      await expect(table.getByTestId('simple-row').filter({ hasText: /^613/ })).toHaveCount(1);
      await expect(table.getByTestId('simple-row').filter({ hasText: /^627/ })).toHaveCount(1);
      await expect(table.getByTestId('simple-row').filter({ hasText: /^512/ })).toHaveCount(1);
      await shot(rep);
      await rep.context().close();
    });
});
