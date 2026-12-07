import { readFileSync } from 'node:fs';
import { Browser, Page, expect, test } from '@playwright/test';
import { login, shot } from './helpers';

async function as(browser: Browser, username: string): Promise<Page> {
  const context = await browser.newContext({ locale: 'fr-FR', acceptDownloads: true });
  const page = await context.newPage();
  await login(page, username);
  return page;
}

/** Number of a formatted amount ("1 234,5 DZD"). */
function amountOf(text: string): number {
  return Number(text.replace(/[^0-9,-]/g, '').replace(',', '.'));
}

/** Opens a dashboard and waits for its cards (computed on the fly when the month has no snapshot yet). */
async function dashboard(page: Page, code: string): Promise<void> {
  const loaded = page.waitForResponse((r) => r.url().includes(`/dashboards/${code}`) && r.request().method() === 'GET');
  await page.goto(`/bi/dashboards/${code}`);
  await loaded;
  await expect(page.getByTestId('bi-cards')).toBeVisible();
}

/** Every KPI card of the list shows a formatted value and its threshold level. */
async function expectCards(page: Page, codes: string[]): Promise<void> {
  for (const code of codes) {
    await expect(page.getByTestId(`bi-card-${code}`)).toBeVisible();
    await expect(page.getByTestId(`bi-value-${code}`)).not.toBeEmpty();
    await expect(page.getByTestId(`bi-level-${code}`)).not.toBeEmpty();
  }
}

/** Drill-down from a card: value, breakdown on its default dimension, history, source documents. */
async function drill(page: Page, code: string): Promise<void> {
  const drilled = page.waitForResponse((r) => r.url().includes(`/kpis/${code}?`) && r.status() === 200);
  await page.getByTestId(`bi-card-${code}`).click();
  await drilled;
  await expect(page).toHaveURL(new RegExp(`/bi/kpi/${code}`));
  await expect(page.getByTestId('bi-drill-value')).not.toBeEmpty();
  await expect(page.getByTestId('bi-details')).toBeVisible();
}

test.describe('Phase 10 — BI, KPI, alerts, exports', () => {
  test.describe.configure({ timeout: 300_000 });

  test('[D08] [SCE-036] executive dashboard: KPI cards, filters, drill-down to the documents and controlled export',
    async ({ browser }) => {
      const dg = await as(browser, 'direction');
      await dashboard(dg, 'DG');
      await expect(dg.getByTestId('bi-dashboard-list')).toContainText('Direction');
      await expectCards(dg, ['SAL_REVENUE', 'SAL_MARGIN_PCT', 'INV_STOCK_VALUE', 'FIN_CASH', 'PRD_YIELD', 'HR_HEADCOUNT']);
      // business dashboard from the same screen
      await dg.getByTestId('bi-dash-SALES').click();
      await expect(dg.getByTestId('bi-card-SAL_LEAD_TIME')).toBeVisible();
      await drill(dg, 'SAL_REVENUE');
      // filters: period and dimension
      const year = `${new Date().getFullYear()}-01-01`;
      const refreshed = dg.waitForResponse((r) => r.url().includes('/kpis/SAL_REVENUE?') && r.url().includes(`from=${year}`));
      await dg.getByTestId('bi-from').fill(year);
      await dg.getByTestId('bi-from').dispatchEvent('change');
      await refreshed;
      const byChannel = dg.waitForResponse((r) => r.url().includes('/kpis/SAL_REVENUE?') && r.url().includes('dimension=CHANNEL'));
      await dg.getByTestId('bi-dimension').selectOption('CHANNEL');
      await byChannel;
      const byCustomer = dg.waitForResponse((r) => r.url().includes('/kpis/SAL_REVENUE?') && r.url().includes('dimension=CUSTOMER'));
      await dg.getByTestId('bi-dimension').selectOption('CUSTOMER');
      await byCustomer;
      await expect(dg.getByTestId('bi-dimension')).toHaveValue('CUSTOMER');
      const bars = dg.getByTestId('bi-bar');
      if (await bars.count()) {
        // the breakdown adds up to the value (credit notes included)
        const amounts = await bars.locator('.bv').allTextContents();
        const total = amounts.map(amountOf).reduce((a, b) => a + b, 0);
        expect(Math.abs(total - amountOf((await dg.getByTestId('bi-drill-value').textContent()) ?? ''))).toBeLessThan(1);
        // drill on the first customer: the value and the documents are filtered
        const filtered = dg.waitForResponse((r) => r.url().includes('/details') && r.url().includes('filterDimension=CUSTOMER'));
        await bars.first().click();
        await filtered;
        await expect(dg.getByTestId('bi-filter')).toBeVisible();
        const rows = dg.getByTestId('bi-detail-row');
        if (await rows.count()) {
          await rows.first().click();
          await expect(dg).toHaveURL(/\/sales\/invoices\//);
          await dg.goBack();
        }
      }
      // controlled export: watermark (user, date, fingerprint) then logged
      await expect(dg.getByTestId('bi-export')).toBeVisible();
      const download = dg.waitForEvent('download');
      await dg.getByTestId('bi-export').click();
      const csv = readFileSync((await (await download).path()) as string, 'utf-8');
      expect(csv).toContain('# D&D ERP');
      expect(csv).toContain('direction');
      await dg.goto('/bi/exports');
      await expect(dg.getByTestId('bi-exports').getByTestId('table-row').first()).toContainText('SAL_REVENUE');
      await shot(dg);
      await dg.context().close();
    });

  test('[SCE-037] stock KPIs: value, coverage (turnover), near expiry and count variances', async ({ browser }) => {
    const cdg = await as(browser, 'cdg');
    await dashboard(cdg, 'WMS');
    await expectCards(cdg, ['INV_STOCK_VALUE', 'INV_COVERAGE_DAYS', 'INV_NEAR_EXPIRY', 'INV_COUNT_ACCURACY',
      'INV_COUNT_VARIANCE', 'WMS_LINES_PER_HOUR', 'WMS_ON_TIME_PICK']);
    await drill(cdg, 'INV_STOCK_VALUE');
    await expect(cdg.getByTestId('bi-dimension')).toHaveValue('ITEM');
    await cdg.goBack();
    await drill(cdg, 'INV_NEAR_EXPIRY');
    await shot(cdg);
    await cdg.context().close();
  });

  test('[SCE-038] production KPIs: yield, volumes, scrap and downtime', async ({ browser }) => {
    const cdg = await as(browser, 'cdg');
    await dashboard(cdg, 'PRODUCTION');
    await expectCards(cdg, ['PRD_VOLUME', 'PRD_YIELD', 'PRD_YIELD_GAP', 'PRD_SCRAP_RATE', 'PRD_SCRAP_VALUE', 'PRD_DOWNTIME']);
    await drill(cdg, 'PRD_YIELD');
    await cdg.goBack();
    await drill(cdg, 'PRD_DOWNTIME');
    await expect(cdg.getByTestId('bi-dimension')).toHaveValue('REASON');
    await shot(cdg);
    await cdg.context().close();
  });

  test('[SCE-039] maintenance KPIs: preventive on time, MTBF, MTTR and costs', async ({ browser }) => {
    const cdg = await as(browser, 'cdg');
    await dashboard(cdg, 'MAINTENANCE');
    await expectCards(cdg, ['MNT_PREVENTIVE_ON_TIME', 'MNT_MTTR', 'MNT_MTBF', 'MNT_AVAILABILITY', 'MNT_COST']);
    await drill(cdg, 'MNT_COST');
    await expect(cdg.getByTestId('bi-dimension')).toHaveValue('EQUIPMENT');
    await shot(cdg);
    await cdg.context().close();
  });

  test('[~BI-146] KPI thresholds changed by management control apply only once validated by another user',
    async ({ browser }) => {
      const cdg = await as(browser, 'cdg');
      await cdg.goto('/bi/settings');
      await expect(cdg.getByTestId('bi-kpi-MNT_MTTR')).toBeVisible();
      await cdg.getByTestId('bi-edit-MNT_MTTR').click();
      const warn = String(4 + Math.floor(Math.random() * 90) / 10);
      await cdg.getByTestId('bi-warn').fill(warn);
      await cdg.getByTestId('bi-reason').fill('Objectif de fiabilité E2E');
      await cdg.getByTestId('bi-request').click();
      const pending = (p: Page) => p.getByTestId('bi-changes').getByTestId('table-row')
        .filter({ hasText: `"warnThreshold":${warn}` }).filter({ hasText: 'En attente' });
      await expect(pending(cdg)).toHaveCount(1);
      // violation: the requester cannot validate their own request
      await pending(cdg).click();
      await cdg.getByTestId('bi-approve').click();
      await expect(cdg.locator('.snack-error')).toBeVisible();
      await shot(cdg);
      await cdg.context().close();
      const daf = await as(browser, 'daf');
      await daf.goto('/bi/settings');
      await pending(daf).click();
      await daf.getByTestId('bi-decision-comment').fill('Validé');
      await daf.getByTestId('bi-approve').click();
      await expect(daf.getByTestId('bi-kpi-MNT_MTTR')).toContainText(warn.replace('.', ','));
      await shot(daf);
      await daf.context().close();
    });
});
